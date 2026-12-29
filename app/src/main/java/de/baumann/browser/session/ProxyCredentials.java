package de.baumann.browser.session;

import java.util.Objects;

/** Explicit access only: never included in SessionProfile, endpoint URLs or diagnostics. */
public record ProxyCredentials(String username, String password) {
    public ProxyCredentials {
        if (Objects.requireNonNull(username, "username").isEmpty()) {
            throw new IllegalArgumentException("Missing proxy username");
        }
        Objects.requireNonNull(password, "password");
    }

    @Override public String toString() {
        return "ProxyCredentials[redacted]";
    }
}
