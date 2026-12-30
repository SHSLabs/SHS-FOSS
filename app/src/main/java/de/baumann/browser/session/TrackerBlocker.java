package de.baumann.browser.session;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** One instance per session. Only aggregate counts for built-in rules are retained. */
public final class TrackerBlocker {
    private static final Map<String, String> TRACKERS = trackerSites();

    // Each rule names its first-party site explicitly; never guess a site's public suffix.
    private static Map<String, String> trackerSites() {
        Map<String, String> sites = new HashMap<>();
        for (String domain : new String[]{
                "adnxs.com", "adsrvr.org", "amazon-adsystem.com", "clarity.ms",
                "criteo.com", "criteo.net", "demdex.net", "doubleclick.net",
                "google-analytics.com", "googleadservices.com", "googlesyndication.com",
                "googletagmanager.com", "hotjar.com", "hotjar.io", "mixpanel.com",
                "omtrdc.net", "outbrain.com", "quantserve.com", "scorecardresearch.com",
                "segment.io", "taboola.com"
        }) {
            sites.put(domain, domain);
        }
        sites.put("analytics.google.com", "google.com");
        sites.put("bat.bing.com", "bing.com");
        sites.put("connect.facebook.net", "facebook.net");
        sites.put("pixel.facebook.com", "facebook.com");
        return Collections.unmodifiableMap(sites);
    }

    private final Map<String, Long> blockedByDomain = new HashMap<>();
    private long blocked;

    public Tab newTab(PrivacySettings privacy) {
        return new Tab(privacy);
    }

    /** Only the counters are shared. Each WebView publishes its own page host to request threads. */
    public final class Tab {
        private final PrivacySettings privacy;
        private volatile String pageHost;

        private Tab(PrivacySettings privacy) {
            this.privacy = privacy;
        }

        public void setTopLevelUrl(String url) {
            pageHost = host(url);
        }

        public boolean shouldBlock(String requestUrl, boolean mainFrame, boolean siteAdBlock) {
            return !mainFrame && privacy.shouldBlockTrackers(siteAdBlock)
                    && shouldBlockForHost(requestUrl, pageHost);
        }
    }

    /**
     * Call once per subresource when blocking is enabled, never for a main-frame navigation.
     * Requires absolute HTTP(S) URLs. Unknown page origins cannot establish third-party status.
     */
    public boolean shouldBlock(String requestUrl, String topLevelUrl) {
        return shouldBlockForHost(requestUrl, host(topLevelUrl));
    }

    private boolean shouldBlockForHost(String requestUrl, String page) {
        if (page == null) return false;
        String domain = host(requestUrl);
        if (domain == null) return false;

        // Walk whole DNS labels so neither lookalikes nor URL paths match a rule.
        while (!TRACKERS.containsKey(domain)) {
            int dot = domain.indexOf('.');
            if (dot < 0) return false;
            domain = domain.substring(dot + 1);
        }
        String site = TRACKERS.get(domain);
        if (page.equals(site) || page.endsWith("." + site)) return false;

        synchronized (this) {
            blockedByDomain.merge(domain, 1L, Long::sum);
            blocked++;
        }
        return true;
    }

    private static String host(String url) {
        if (url == null) return null;
        try {
            URI uri = new URI(url);
            String scheme = uri.getScheme();
            if (!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme)) return null;
            String host = uri.getHost();
            if (host == null || host.isEmpty() || uri.getPort() > 65535) return null;
            if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
            return host.toLowerCase(Locale.ROOT);
        } catch (URISyntaxException e) {
            return null;
        }
    }

    /** Counts are grouped by matched rule, not by visited site or arbitrary subdomain. */
    public record Stats(long blocked, Map<String, Long> blockedByDomain) {
        public Stats {
            blockedByDomain = Collections.unmodifiableMap(new HashMap<>(blockedByDomain));
        }
    }

    public synchronized Stats stats() {
        return new Stats(blocked, blockedByDomain);
    }

    public synchronized void resetStats() {
        blocked = 0;
        blockedByDomain.clear();
    }
}
