package de.baumann.browser.session;

import androidx.webkit.ProxyConfig;

import java.util.Optional;

/** WebView routing policy only. The caller must apply the override and enforce the decision. */
public final class ProxyRouter {
    public enum Decision { DIRECT, PROXY, BLOCK }
    public enum OverrideState { UNSUPPORTED, PENDING, FAILED, READY }

    private ProxyRouter() {}

    /** One rule for all schemes, without a direct fallback or implicit loopback bypass. */
    public static ProxyConfig buildConfig(ProxySettings settings) {
        String scheme = switch (settings.type()) {
            case HTTP -> "http";
            case SOCKS5 -> "socks5";
        };
        String host = settings.host();
        if (host.contains(":") && !host.startsWith("[")) host = "[" + host + "]";
        return new ProxyConfig.Builder()
                .addProxyRule(scheme + "://" + host + ":" + settings.port())
                .removeImplicitRules()
                .build();
    }

    /**
     * READY means the current set/clear operation has completed, not that egress was verified.
     * Mark the route PENDING before switching. An empty applied endpoint means no override;
     * a stale endpoint must never authorize navigation for a different request.
     */
    public static Decision decide(Optional<ProxySettings> requested, OverrideState state,
                                  Optional<ProxySettings> applied) {
        if (requested == null || !requested.equals(applied)) return Decision.BLOCK;
        if (requested.isEmpty()) {
            return state == OverrideState.READY || state == OverrideState.UNSUPPORTED
                    ? Decision.DIRECT : Decision.BLOCK;
        }
        return state == OverrideState.READY ? Decision.PROXY : Decision.BLOCK;
    }
}
