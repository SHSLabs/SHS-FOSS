package de.baumann.browser.session;

import androidx.webkit.ProxyConfig;
import androidx.webkit.ProxyController;

import org.junit.Test;

import java.util.Optional;
import java.util.concurrent.Executor;

import static de.baumann.browser.session.ProxyRouter.Decision.BLOCK;
import static de.baumann.browser.session.ProxyRouter.Decision.DIRECT;
import static de.baumann.browser.session.ProxyRouter.Decision.PROXY;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;

public class ProxyRouterTest {
    private static final Optional<ProxySettings> PROXIED = Optional.of(
            new ProxySettings(ProxySettings.Type.HTTP, "proxy.example", 8080));

    private static final class Controller extends ProxyController {
        ProxyConfig config;
        Runnable complete;

        @Override
        public void setProxyOverride(ProxyConfig config, Executor executor, Runnable listener) {
            this.config = config;
            complete = () -> executor.execute(listener);
        }

        @Override
        public void clearProxyOverride(Executor executor, Runnable listener) {
            config = null;
            complete = () -> executor.execute(listener);
        }
    }

    @Test
    public void switchingToProxyThenDirectWaitsForEachCallback() {
        Controller controller = new Controller();
        var proxy = ProxyRouter.apply(PROXIED, Runnable::run, () -> controller);
        assertFalse(proxy.isDone());
        assertEquals("http://proxy.example:8080", controller.config.getProxyRules().get(0).getUrl());
        controller.complete.run();
        assertEquals(PROXY, proxy.getNow(null));

        var direct = ProxyRouter.apply(Optional.empty(), Runnable::run, () -> controller);
        assertFalse(direct.isDone());
        assertNull(controller.config);
        controller.complete.run();
        assertEquals(DIRECT, direct.getNow(null));
    }

    @Test
    public void unsupportedWebViewAllowsOnlyUnconfiguredSessions() {
        assertEquals(BLOCK, ProxyRouter.apply(PROXIED, Runnable::run, () -> null).getNow(null));
        assertEquals(DIRECT, ProxyRouter.apply(Optional.empty(), Runnable::run, () -> null).getNow(null));
    }

    @Test
    public void providerFailureBlocksEvenWhenClearing() {
        assertEquals(BLOCK, ProxyRouter.apply(Optional.empty(), Runnable::run, () -> {
            throw new IllegalStateException();
        }).getNow(null));
    }
}
