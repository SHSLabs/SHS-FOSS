package de.baumann.browser;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Build;
import android.os.Bundle;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import de.baumann.browser.session.ProxyRouter;
import de.baumann.browser.session.SessionProfile;
import de.baumann.browser.session.SessionStore;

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
            if (step < 0 || step > 5 || run == null || !run.matches("[a-f0-9]{16}")) {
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
                var profiles = store.load();
                if (profiles.size() != 2) throw new IllegalStateException("Unexpected profile count");
                SessionProfile a = profiles.get(0), b = profiles.get(1);
                boolean inA = step % 2 == 1;
                if (!a.getName().equals(run + "-A") || !b.getName().equals(run + "-B")
                        || !app.isCurrentSession(inA ? a.getId() : b.getId())
                        || app.isSessionLocked() || app.boundProxySettings().isPresent()) {
                    throw new IllegalStateException("Wrong process binding or unexpected settings");
                }
                probe(app, Integer.parseInt(args.getString("port")), step);
                var provider = WebView.getCurrentWebViewPackage();
                result.putString("provider", Build.VERSION.SDK_INT + " " + provider.packageName + " " + provider.versionName);
                if (step < 5 && app.switchSession(inA ? b.getId() : a.getId())
                        != BrowserApplication.SwitchResult.RESTART_REQUIRED) {
                    throw new IllegalStateException("Switch did not require restart");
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

    private void probe(BrowserApplication app, int port, int step) throws Exception {
        CompletableFuture<ProxyRouter.Decision> route = new CompletableFuture<>();
        runOnMainSync(() -> app.sessionRoute().observeForever(route::complete));
        if (route.get(15, TimeUnit.SECONDS) != ProxyRouter.Decision.DIRECT) {
            throw new IllegalStateException("Expected unconfigured route");
        }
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
                view.loadUrl("http://127.0.0.1:" + port + "/probe?step=" + step);
            });
            String title = outcome.get(45, TimeUnit.SECONDS);
            if (!title.equals("SHS:pass-" + step)) throw new IllegalStateException(title);
            CookieManager.getInstance().flush();
        } finally {
            runOnMainSync(() -> { if (view != null) view.destroy(); });
        }
    }
}
