package de.baumann.browser;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Build;
import android.os.Bundle;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import de.baumann.browser.database.Record;
import de.baumann.browser.database.RecordAction;
import de.baumann.browser.session.ProxyRouter;
import de.baumann.browser.session.ProxySettings;
import de.baumann.browser.session.SessionProfile;
import de.baumann.browser.session.SessionStore;
import de.baumann.browser.unit.DeleteUtils;

/** One invocation per cold start; the host keeps the fixture origin alive across switches. */
public final class IsolationRunner extends Instrumentation {
    private Bundle args;
    private WebView view;

    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        args = arguments;
        start();
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        int code = Activity.RESULT_CANCELED;
        try {
            waitForIdleSync();
            int step = Integer.parseInt(args.getString("step"));
            String run = args.getString("run");
            if (step < 0 || step > 10 || run == null || !run.matches("[a-f0-9]{16}")) {
                throw new IllegalArgumentException("Use the host isolation test driver");
            }
            BrowserApplication app = (BrowserApplication) getTargetContext().getApplicationContext();
            SessionStore store = new SessionStore(app);
            if (step == 0) {
                if (!app.usesLegacyDirectory() || !store.load().isEmpty()) {
                    throw new IllegalStateException("Requires a fresh disposable install");
                }
                app.createFirstSession(run + "-A");
                store.create(run + "-B");
            } else {
                int port = Integer.parseInt(args.getString("port"));
                ProxySettings proxy = new ProxySettings(ProxySettings.Type.HTTP, "127.0.0.1", port);
                var profiles = store.load();
                if (profiles.size() != (step >= 9 ? 1 : 2)) throw new IllegalStateException("Unexpected profile count");
                SessionProfile a = profiles.get(0), b = profiles.get(profiles.size() - 1);
                boolean inA = step == 1 || step == 3 || (step >= 5 && step <= 7);
                if ((step < 9 && !a.getName().equals(run + "-A")) || !b.getName().equals(run + "-B")
                        || !app.isCurrentSession(inA ? a.getId() : b.getId())
                        || app.isSessionLocked() || app.isRestartRequired()
                        || !app.boundProxySettings().equals(step == 10 ? Optional.of(proxy) : Optional.empty())) {
                    throw new IllegalStateException("Wrong process binding or unexpected settings");
                }
                awaitRoute(app, step == 10 ? ProxyRouter.Decision.PROXY : ProxyRouter.Decision.DIRECT);
                verifyRecords(app, inA ? "A" : "B", step);
                if (step == 6) {
                    CompletableFuture<Void> cleared = new CompletableFuture<>();
                    CompletableFuture.runAsync(() -> DeleteUtils.clearNamedBrowsingData(app,
                            () -> cleared.complete(null)), app.getMainExecutor()).get(15, TimeUnit.SECONDS);
                    cleared.get(45, TimeUnit.SECONDS);
                } else {
                    probe(app, port, step);
                }
                var provider = WebView.getCurrentWebViewPackage();
                result.putString("provider", Build.VERSION.SDK_INT + " " + provider.packageName + " " + provider.versionName);
                if (step <= 4 || step == 7) {
                    if (app.switchSession(inA ? b.getId() : a.getId()) != BrowserApplication.SwitchResult.RESTART_REQUIRED) {
                        throw new IllegalStateException("Switch did not require restart");
                    }
                } else if (step == 8) {
                    app.deleteInactiveSession(a.getId(), null);
                } else if (step == 9) {
                    store.editActiveProxy(b.getId(), Optional.of(proxy));
                }
            }
            result.putString("passed", run + "-" + step);
            code = Activity.RESULT_OK;
        } catch (Exception error) {
            result.putString("failure", error.toString());
        } finally {
            finish(code, result);
        }
    }

    private void awaitRoute(BrowserApplication app, ProxyRouter.Decision expected) throws Exception {
        CompletableFuture<ProxyRouter.Decision> route = new CompletableFuture<>();
        runOnMainSync(() -> app.sessionRoute().observeForever(route::complete));
        if (route.get(15, TimeUnit.SECONDS) != expected) {
            throw new IllegalStateException("Expected route " + expected);
        }
    }

    private void verifyRecords(BrowserApplication app, String account, int step) {
        String url = "https://records.invalid/" + account;
        RecordAction records = new RecordAction(app);
        records.open(true);
        try {
            if (step <= 2 || step == 7) {
                if (!records.listBookmark(app, false, 0).isEmpty() || !records.listHistory(app).isEmpty()) {
                    throw new IllegalStateException("Expected empty records");
                }
                if (step == 7) return;
                Record marker = new Record(account, url, 1, 0);
                records.addBookmark(marker);
                records.addHistory(marker);
            }
            for (List<Record> rows : List.of(records.listBookmark(app, false, 0), records.listHistory(app))) {
                if (rows.size() != 1 || !url.equals(rows.get(0).getUrl())) {
                    throw new IllegalStateException("Wrong bookmark or history marker");
                }
            }
        } finally {
            records.close();
        }
    }

    private void probe(BrowserApplication app, int port, int step) throws Exception {
        CompletableFuture<String> outcome = new CompletableFuture<>();
        try {
            runOnMainSync(() -> {
                view = new WebView(app);
                view.getSettings().setJavaScriptEnabled(true);
                view.getSettings().setDomStorageEnabled(true);
                view.setWebViewClient(new WebViewClient());
                view.setWebChromeClient(new WebChromeClient() {
                    @Override public void onReceivedTitle(WebView webView, String title) {
                        if (title != null && title.startsWith("SHS:")) outcome.complete(title);
                    }
                });
                view.loadUrl(step == 10 ? "http://page.invalid/probe"
                        : "http://127.0.0.1:" + port + "/probe?step=" + step);
            });
            String title = outcome.get(45, TimeUnit.SECONDS);
            if (!title.equals("SHS:pass-" + step)) throw new IllegalStateException(title);
            CookieManager.getInstance().flush();
        } finally {
            runOnMainSync(() -> { if (view != null) view.destroy(); });
        }
    }
}
