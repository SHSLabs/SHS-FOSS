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

import static de.baumann.browser.session.ProxySettings.Type.HTTP;
import static de.baumann.browser.session.ProxySettings.Type.SOCKS5;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;

public class SessionProxyTest {
    private final TestKeys keys = new TestKeys();
    @Rule public final TemporaryFolder files = new TemporaryFolder();

    private static final ProxySettings SOCKS = new ProxySettings(SOCKS5, "127.0.0.1", 1080);
    private static final ProxySettings WEB = new ProxySettings(HTTP, "proxy.example", 8080);

    @Test
    public void legacyProfileHasNoRequestedProxy() throws Exception {
        Path root = files.getRoot().toPath();
        Files.writeString(root.resolve("sessions.json"), """
                [{"id":"old","name":"Legacy","dataDirName":"session_old","createdAt":1}]
                """);
        SessionStore store = new SessionStore(root, root, keys);
        assertEquals(Optional.empty(), store.load().get(0).getProxySettings());
        store.setProxySettings("old", SOCKS);
        assertEquals(Optional.of(SOCKS), store.load().get(0).getProxySettings());
        assertEquals(Optional.empty(), store.create("New").getProxySettings());
    }

    @Test
    public void settingsFollowIdentityAcrossRenameReopenClearAndDelete() throws Exception {
        Path root = files.getRoot().toPath();
        SessionStore store = new SessionStore(root, root, keys);
        SessionProfile a = store.create("Same");
        SessionProfile b = store.create("Same");
        store.setProxySettings(a.getId(), SOCKS);
        store.setProxySettings(b.getId(), WEB);
        store.rename(a.getId(), "Renamed");

        SessionStore reopened = new SessionStore(root, root, keys);
        List<SessionProfile> profiles = reopened.load();
        SessionProfile renamed = profiles.get(0);
        assertEquals(a.getId(), renamed.getId());
        assertEquals(a.getDataDirName(), renamed.getDataDirName());
        assertEquals(a.getCreatedAt(), renamed.getCreatedAt());
        assertEquals("Renamed", renamed.getName());
        assertEquals(Optional.of(SOCKS), renamed.getProxySettings());
        assertEquals(Optional.of(WEB), profiles.get(1).getProxySettings());
        assertEquals(Optional.empty(), a.getProxySettings());

        reopened.clearProxySettings(a.getId());
        assertEquals(Optional.empty(), store.load().get(0).getProxySettings());
        assertFalse(Files.exists(root.resolve("sessions.json")));
        store.delete(a.getId());
        assertThrows(IllegalArgumentException.class, () -> store.setProxySettings(a.getId(), SOCKS));
        assertEquals(Optional.of(WEB), reopened.load().get(0).getProxySettings());
    }

    @Test
    public void httpsIsDistinctFromHttpAcrossReopen() throws Exception {
        Path root = files.getRoot().toPath();
        SessionStore store = new SessionStore(root, root, keys);
        SessionProfile a = store.create("A");
        SessionProfile b = store.create("B");
        var secure = new ProxySettings(ProxySettings.Type.HTTPS, WEB.host(), WEB.port());
        store.setProxySettings(a.getId(), secure);
        store.setProxySettings(b.getId(), WEB);
        var profiles = new SessionStore(root, root, keys).load();
        assertEquals(Optional.of(secure), profiles.get(0).getProxySettings());
        assertEquals(Optional.of(WEB), profiles.get(1).getProxySettings());
    }

    @Test
    public void validatesHostAndPortWithoutAcceptingUrlsOrCredentials() {
        new ProxySettings(HTTP, "localhost", 1);
        new ProxySettings(SOCKS5, "::1", 65535);
        new ProxySettings(HTTP, "[2001:db8::1]", 3128);
        for (String host : List.of("", " ", "bad host", "user:pass@proxy", "user@proxy", "http://proxy",
                "proxy:80", "proxy/path", "proxy#fragment", "proxy?query", "a\nb", "[::1]:80", "999.1.2.3")) {
            assertThrows(host, IllegalArgumentException.class, () -> new ProxySettings(HTTP, host, 80));
        }
        for (int port : new int[]{-1, 0, 65536}) {
            assertThrows(IllegalArgumentException.class, () -> new ProxySettings(HTTP, "localhost", port));
        }
        assertFalse(WEB.toString().contains(WEB.host()));
    }

    @Test
    public void malformedProxyStopsUpdatesWithoutClearingOrRewritingRegistry() throws Exception {
        Path root = files.getRoot().toPath();
        Path file = root.resolve("sessions.json");
        SessionStore store = new SessionStore(root, root, keys);
        String id = "old";
        JSONArray entries = new JSONArray().put(SessionJson.encode(
                new SessionProfile(id, "A", "session_old", 1, Optional.of(WEB))));
        JSONObject entry = entries.getJSONObject(0);
        String proxy = entry.getJSONObject("proxy").toString();
        for (Object invalid : List.of(JSONObject.NULL, "", new JSONObject(),
                new JSONObject(proxy).put("type", "FTP"), new JSONObject(proxy).put("host", "user@proxy"),
                new JSONObject(proxy).put("port", "80"), new JSONObject(proxy).put("port", 1.25),
                new JSONObject(proxy).put("port", 65536), new JSONObject(proxy).put("password", "ignored"))) {
            entry.put("proxy", invalid);
            String original = entries.toString();
            Files.writeString(file, original);
            assertThrows(IOException.class, () -> store.clearProxySettings(id));
            assertEquals(original, Files.readString(file));
        }
    }
}
