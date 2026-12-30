package de.baumann.browser.view;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class WebsiteDnsTest {
    @Test
    public void namedOrRestartPendingSessionNeverSuppliesAResolverTarget() throws Exception {
        assertNull(WebsiteDns.lookupHost("https://example.org/page", false));
        assertNull(WebsiteDns.lookupHost("http://sub.example.org:80/", false));
    }

    @Test
    public void legacyLookupExcludesSpecialNamesEvenWithCaseAndRootDot() throws Exception {
        assertNull(WebsiteDns.lookupHost("http://site.ONION./", true));
        assertNull(WebsiteDns.lookupHost("http://device.Local/", true));
        assertEquals("example.org", WebsiteDns.lookupHost("https://example.org:443/path", true));
    }
}
