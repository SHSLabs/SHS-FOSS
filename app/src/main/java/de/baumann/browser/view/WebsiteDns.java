package de.baumann.browser.view;

import java.net.MalformedURLException;
import java.net.URL;
import java.util.Locale;

final class WebsiteDns {
    private WebsiteDns() {}

    static String lookupHost(String url, boolean allowsLegacyServices) throws MalformedURLException {
        // Android's resolver does not follow a WebView proxy override.
        if (!allowsLegacyServices) return null;
        String host = new URL(url).getHost().toLowerCase(Locale.ROOT);
        String name = host.replaceFirst("\\.+$", "");
        if (name.isEmpty() || name.equals("local") || name.endsWith(".local")
                || name.equals("onion") || name.endsWith(".onion")) return null;
        return host;
    }
}
