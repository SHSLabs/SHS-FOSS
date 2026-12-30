package de.baumann.browser.session;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static de.baumann.browser.session.PrivacySettings.INHERIT;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class SessionPrivacyTest {
    private final TestKeys keys = new TestKeys();
    @Rule public final TemporaryFolder files = new TemporaryFolder();

    @Test
    public void legacyAndNewProfilesInheritSiteRules() throws Exception {
        Path root = files.getRoot().toPath();
        Files.writeString(root.resolve("sessions.json"), """
                [{"id":"old","name":"Legacy","dataDirName":"session_old","createdAt":1}]
                """);
        SessionStore store = new SessionStore(root, root, keys);
        assertEquals(INHERIT, store.load().get(0).getPrivacySettings());
        assertEquals(INHERIT, store.create("New").getPrivacySettings());
        assertEquals(new PrivacySettings(true, true, true), INHERIT.withSiteRules(true, true));
        assertEquals(INHERIT, INHERIT.withSiteRules(false, false));
        assertTrue(INHERIT.allowThirdPartyCookies(true));
        assertFalse(INHERIT.allowThirdPartyCookies(false));
    }

    @Test
    public void trackerSnapshotsCountOnlyBlockedRequestsAcrossTabsOfOneProcess() {
        TrackerBlocker process = new TrackerBlocker();
        var first = process.newTab(new PrivacySettings(true, false, false));
        var second = process.newTab(INHERIT);
        String tracker = "https://sub.doubleclick.net/pixel";
        first.setTopLevelUrl("https://example.org/");
        second.setTopLevelUrl("https://doubleclick.net/");
        assertFalse(first.shouldBlock(tracker, true, false));
        assertFalse(second.shouldBlock(tracker, false, true));
        assertTrue(first.shouldBlock(tracker, false, false));
        var before = process.stats();
        second.setTopLevelUrl("https://example.com/");
        assertFalse(second.shouldBlock(tracker, false, false));
        assertTrue(second.shouldBlock(tracker, false, true));
        assertEquals(1, before.blocked());
        assertEquals(java.util.Map.of("doubleclick.net", 1L), before.blockedByDomain());
        assertEquals(2, process.stats().blocked());
        assertEquals(java.util.Map.of("doubleclick.net", 2L), process.stats().blockedByDomain());
        assertEquals(0, new TrackerBlocker().stats().blocked());
    }

    @Test
    public void independentRestrictionsNeverRelaxSiteRules() {
        PrivacySettings trackers = new PrivacySettings(true, false, false);
        PrivacySettings fingerprint = new PrivacySettings(false, true, false);
        PrivacySettings webRtc = new PrivacySettings(false, false, true);
        for (PrivacySettings rules : List.of(trackers, fingerprint, webRtc)) {
            assertEquals(rules, rules.withSiteRules(false, false));
            assertEquals(new PrivacySettings(true, true, true), rules.withSiteRules(true, true));
            assertFalse(rules.allowThirdPartyCookies(false));
        }
        assertFalse(trackers.allowThirdPartyCookies(true));
        assertTrue(fingerprint.allowThirdPartyCookies(true));
        assertTrue(webRtc.allowThirdPartyCookies(true));
        assertEquals(new PrivacySettings(true, false, true), webRtc.withSiteRules(true, false));
        assertEquals(new PrivacySettings(false, true, true), INHERIT.withSiteRules(false, true));
    }

    @Test
    public void restrictionsFollowSessionIdAndSurviveProxyAndNameEdits() throws Exception {
        Path root = files.getRoot().toPath();
        SessionStore store = new SessionStore(root, root, keys);
        SessionProfile first = store.create("Same");
        String a = first.getId();
        String b = store.create("Same").getId();
        PrivacySettings one = new PrivacySettings(true, false, true);
        PrivacySettings two = new PrivacySettings(false, true, false);
        ProxySettings proxy = new ProxySettings(ProxySettings.Type.HTTP, "proxy.example", 8080);
        store.setPrivacySettings(a, one);
        store.setProxySettings(a, proxy);
        store.setPrivacySettings(b, two);
        store.rename(a, "Renamed");
        assertEquals(INHERIT, first.getPrivacySettings()); // A bound snapshot must not change.
        SessionStore reopened = new SessionStore(root, root, keys);
        List<SessionProfile> profiles = reopened.load();
        assertEquals(one, profiles.get(0).getPrivacySettings());
        assertEquals(two, profiles.get(1).getPrivacySettings());
        reopened.setPrivacySettings(a, INHERIT);
        SessionProfile reset = store.load().get(0);
        assertEquals(INHERIT, reset.getPrivacySettings());
        assertEquals(Optional.of(proxy), reset.getProxySettings());
        store.delete(a);
        assertThrows(IllegalArgumentException.class, () -> store.setPrivacySettings(a, one));
        assertEquals(two, reopened.load().get(0).getPrivacySettings());
    }

    @Test
    public void malformedFlagsCannotSilentlyRemoveRestrictions() throws Exception {
        Path root = files.getRoot().toPath();
        Path file = root.resolve("sessions.json");
        SessionStore store = new SessionStore(root, root, keys);
        String id = "old";
        JSONArray profiles = new JSONArray().put(SessionJson.encode(
                new SessionProfile(id, "Session", "session_old", 1)
                        .withPrivacySettings(new PrivacySettings(true, true, true))));
        JSONObject entry = profiles.getJSONObject(0);
        String valid = entry.getJSONObject("privacy").toString();
        for (Object bad : List.of(JSONObject.NULL, "", new JSONObject(),
                new JSONObject(valid).put("blockTrackers", 1),
                new JSONObject(valid).put("reduceFingerprinting", "true"),
                new JSONObject(valid).put("restrictWebRtc", JSONObject.NULL),
                new JSONObject(valid).put("unknown", true))) {
            entry.put("privacy", bad);
            String original = profiles.toString();
            Files.writeString(file, original);
            assertThrows(IOException.class, () -> store.rename(id, "Other"));
            assertEquals(original, Files.readString(file));
        }
    }
}
