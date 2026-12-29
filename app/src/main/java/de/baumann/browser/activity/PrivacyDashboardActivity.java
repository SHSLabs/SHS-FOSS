package de.baumann.browser.activity;

import android.os.Bundle;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;

import de.baumann.browser.BrowserApplication;
import de.baumann.browser.R;
import de.baumann.browser.session.SessionManager;
import de.baumann.browser.session.SessionProfile;
import de.baumann.browser.unit.HelperUtils;

/** Read-only session preferences, not a test of network connectivity or anonymity. */
public final class PrivacyDashboardActivity extends AppCompatActivity {
    private TextView proxyStatus;
    private CompletableFuture<Void> refresh;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        HelperUtils.initTheme(this);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_settings);
        setSupportActionBar(findViewById(R.id.toolbar));
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        getLayoutInflater().inflate(R.layout.privacy_dashboard, findViewById(R.id.content_frame));
        proxyStatus = findViewById(R.id.dashboard_proxy_status);
    }

    @Override
    protected void onResume() {
        super.onResume();
        BrowserApplication app = (BrowserApplication) getApplication();
        proxyStatus.setText(R.string.dashboard_proxy_loading);
        refresh = CompletableFuture.supplyAsync(() -> readProxyStatus(app))
                .thenAcceptAsync(status -> {
                    // The selected profile can change while the registry is being read.
                    proxyStatus.setText(app.isRestartRequired()
                            ? R.string.dashboard_proxy_restart : status);
                }, getMainExecutor());
    }

    @Override
    protected void onPause() {
        // A late result must not overwrite a subsequent resume's fresh status.
        refresh.cancel(false);
        super.onPause();
    }

    @StringRes
    private static int readProxyStatus(BrowserApplication app) {
        if (app.isRestartRequired()) return R.string.dashboard_proxy_restart;
        if (app.usesLegacyDirectory()) return R.string.dashboard_proxy_legacy;
        try {
            // Read current settings, not a cached tab snapshot. Never display the endpoint.
            SessionProfile profile = new SessionManager(app).profileForStartup().orElseThrow(IOException::new);
            return profile.getProxySettings().map(proxy -> switch (proxy.type()) {
                case HTTP -> R.string.dashboard_proxy_http;
                case SOCKS5 -> R.string.dashboard_proxy_socks5;
            }).orElse(R.string.dashboard_proxy_none);
        } catch (IOException | SecurityException | IllegalStateException e) {
            return R.string.dashboard_proxy_unknown;
        }
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
