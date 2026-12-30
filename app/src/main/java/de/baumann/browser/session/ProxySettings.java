package de.baumann.browser.session;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Objects;

/** A requested endpoint only. Saving it does not route or block any traffic. */
public record ProxySettings(Type type, String host, int port) {
    public enum Type { SOCKS5, HTTP, HTTPS }

    public ProxySettings {
        Objects.requireNonNull(type, "type");
        if (!isHost(host)) throw new IllegalArgumentException("Expected a proxy host without credentials or port");
        if (port < 1 || port > 65535) throw new IllegalArgumentException("Invalid proxy port");
    }

    private static boolean isHost(String host) {
        if (host == null || host.isEmpty() || host.length() > 253 || host.contains("%")) return false;
        // Parse literals locally, without DNS. Require the entire input to be the host,
        // not a URL, user info, a host:port pair or a path.
        String authority = host.contains(":") && !host.startsWith("[") ? "[" + host + "]" : host;
        try {
            return authority.equals(new URI("//" + authority).getHost());
        } catch (URISyntaxException e) {
            return false;
        }
    }

    @Override
    public String toString() {
        return "ProxySettings[type=" + type + "]";
    }
}
