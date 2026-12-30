package de.baumann.browser.activity;

import android.content.Intent;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

import java.util.TreeMap;

import de.baumann.browser.BrowserApplication;
import de.baumann.browser.R;
import de.baumann.browser.session.ProxyRouter;
import de.baumann.browser.session.TorMode;
import de.baumann.browser.unit.HelperUtils;

public final class PrivacyDashboardActivity extends AppCompatActivity {
    private BrowserApplication app;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(null);
        app = (BrowserApplication) getApplication();
        if (app.isSessionLocked() || app.isRestartRequired()) {
            finish();
            return;
        }
        HelperUtils.initTheme(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_settings);
        setSupportActionBar(findViewById(R.id.toolbar));
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        getLayoutInflater().inflate(R.layout.privacy_dashboard, findViewById(R.id.content_frame));
        TextView proxy = findViewById(R.id.dashboard_proxy_status);
        var requested = app.boundProxySettings();
        proxy.setText(requested.map(endpoint -> switch (endpoint.type()) {
            case HTTP -> R.string.dashboard_proxy_http;
            case HTTPS -> R.string.dashboard_proxy_https;
            case SOCKS5 -> R.string.dashboard_proxy_socks5;
        }).orElse(app.usesLegacyDirectory() ? R.string.dashboard_proxy_legacy : R.string.dashboard_proxy_none));
        TextView route = findViewById(R.id.dashboard_route_status);
        TextView tor = findViewById(R.id.dashboard_tor_status);
        boolean orbot = requested.filter(TorMode.ORBOT::equals).isPresent();
        tor.setText(orbot ? R.string.dashboard_tor_pending : R.string.dashboard_tor_unknown);
        if (!app.usesLegacyDirectory()) {
            route.setText(R.string.session_route_pending);
            app.sessionRoute().observe(this, decision -> {
                route.setText(switch (decision) {
                    case DIRECT -> R.string.dashboard_route_direct;
                    case PROXY -> R.string.dashboard_route_proxy;
                    case BLOCK -> R.string.session_route_blocked;
                });
                if (orbot) tor.setText(decision == ProxyRouter.Decision.PROXY
                        ? R.string.dashboard_tor_reply : R.string.dashboard_tor_failed);
            });
        }
        var rules = app.boundPrivacySettings();
        TextView policy = findViewById(R.id.dashboard_policy);
        policy.setText(getString(R.string.dashboard_rules, setting(rules.blockTrackers()),
                setting(rules.reduceFingerprinting()), setting(rules.restrictWebRtc())));
        TextView edit = findViewById(R.id.dashboard_edit);
        edit.setText(app.usesLegacyDirectory() ? R.string.session_manager : R.string.session_privacy);
        edit.setOnClickListener(v -> startActivity(new Intent(this, SessionManagerActivity.class)
                .putExtra(SessionManagerActivity.EDIT_PRIVACY, !app.usesLegacyDirectory())));
    }

    private String setting(boolean requested) {
        return getString(requested ? R.string.dashboard_requested : R.string.dashboard_site);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (app.isSessionLocked() || app.isRestartRequired()) {
            finish();
            return;
        }
        var stats = app.trackerStats();
        StringBuilder counts = new StringBuilder(getString(R.string.dashboard_total, stats.blocked()));
        new TreeMap<>(stats.blockedByDomain()).forEach((domain, count) ->
                counts.append('\n').append(getString(R.string.dashboard_domain, domain, count)));
        TextView trackers = findViewById(R.id.dashboard_counts);
        trackers.setText(counts);
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
