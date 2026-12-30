package de.baumann.browser.session;

import androidx.webkit.ProxyConfig;
import androidx.webkit.ProxyController;
import androidx.webkit.WebViewFeature;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/** WebView routing for the session bound to this process. */
public final class ProxyRouter {
    public enum Decision { DIRECT, PROXY, BLOCK }
    public enum OverrideState { UNSUPPORTED, PENDING, FAILED, READY }

    private ProxyRouter() {}

    /** No navigation decision is published until the provider finishes applying this route. */
    public static CompletableFuture<Decision> apply(Optional<ProxySettings> requested, Executor executor) {
        return apply(requested, executor, () -> WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)
                ? ProxyController.getInstance() : null);
    }

    static CompletableFuture<Decision> apply(Optional<ProxySettings> requested, Executor executor,
                                             Supplier<ProxyController> provider) {
        CompletableFuture<Decision> route = new CompletableFuture<>();
        try {
            ProxyController controller = provider.get();
            if (controller == null) {
                route.complete(decide(requested, OverrideState.UNSUPPORTED, Optional.empty()));
            } else {
                Runnable ready = () -> route.complete(decide(requested, OverrideState.READY, requested));
                if (requested.isPresent()) {
                    controller.setProxyOverride(buildConfig(requested.get()), executor, ready);
                } else {
                    controller.clearProxyOverride(executor, ready);
                }
            }
        } catch (RuntimeException | LinkageError e) {
            route.complete(decide(requested, OverrideState.FAILED, Optional.empty()));
        }
        return route;
    }

    /** One rule for all schemes, without a direct fallback or implicit loopback bypass. */
    public static ProxyConfig buildConfig(ProxySettings settings) {
        String scheme = switch (settings.type()) {
            case HTTP -> "http";
            case HTTPS -> "https";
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
