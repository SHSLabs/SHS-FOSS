package de.baumann.browser.session;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.Socket;
import java.util.Optional;

/** Orbot's default SOCKS5 endpoint. A successful handshake does not verify Tor egress. */
public final class TorMode {
    public static final ProxySettings ORBOT = new ProxySettings(ProxySettings.Type.SOCKS5, "127.0.0.1", 9050);
    private static final int TIMEOUT_MS = 1000;

    private TorMode() {}

    public static ProxyRouter.Decision checkStartup(Optional<ProxySettings> requested, ProxyRouter.Decision route) {
        if (!requested.equals(Optional.of(ORBOT))) return route;
        if (route != ProxyRouter.Decision.PROXY) return ProxyRouter.Decision.BLOCK;
        return status(ProxyRouter.OverrideState.READY, requested).decision();
    }

    public enum Status {
        BLOCKED_ROUTE, BLOCKED_SOCKS, SOCKS_READY;

        public ProxyRouter.Decision decision() {
            return this == SOCKS_READY ? ProxyRouter.Decision.PROXY : ProxyRouter.Decision.BLOCK;
        }
    }

    /**
     * Check on a worker thread for the current session only. Keep navigation blocked while
     * checking and discard the result if the route changes. Never fall back to a direct route.
     */
    public static Status status(ProxyRouter.OverrideState state, Optional<ProxySettings> applied) {
        if (ProxyRouter.decide(Optional.of(ORBOT), state, applied) != ProxyRouter.Decision.PROXY) {
            return Status.BLOCKED_ROUTE;
        }

        // Contact loopback directly, regardless of the process proxy. Negotiate no-auth only;
        // never send a CONNECT request, destination name or application data.
        try (Socket socket = new Socket(Proxy.NO_PROXY)) {
            socket.connect(new InetSocketAddress(ORBOT.host(), ORBOT.port()), TIMEOUT_MS);
            socket.setSoTimeout(TIMEOUT_MS);
            socket.getOutputStream().write(new byte[]{0x05, 0x01, 0x00});
            InputStream reply = socket.getInputStream();
            return reply.read() == 0x05 && reply.read() == 0x00
                    ? Status.SOCKS_READY : Status.BLOCKED_SOCKS;
        } catch (IOException | SecurityException e) {
            return Status.BLOCKED_SOCKS;
        }
    }
}
