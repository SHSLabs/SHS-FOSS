package de.baumann.browser.session;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Coordinator-side session and tab state only. Call off the main thread, not to rebind a live WebView. */
public final class SessionManager {
    private final SessionStore store;

    public SessionManager(Context context) {
        this(new SessionStore(context));
    }

    SessionManager(SessionStore store) {
        this.store = store;
    }

    /** Ordered, restorable URLs and the zero-based selection, as in BrowserActivity.saveTabs. */
    public record State(SessionProfile profile, List<String> urls, int activeIndex) {
        public State {
            Objects.requireNonNull(profile, "profile");
            urls = Collections.unmodifiableList(new ArrayList<>(urls));
            for (String url : urls) {
                if (url == null || url.isEmpty() || "about:blank".equals(url)) {
                    throw new IllegalArgumentException("Expected a restorable tab URL");
                }
            }
            if (activeIndex < 0 || activeIndex >= urls.size()) activeIndex = 0;
        }
    }

    public void enrollPin(String id, char[] pin) throws IOException {
        SessionLock enrollment = new SessionLock();
        enrollment.setPin(id, pin);
        synchronized (SessionStore.LOCK) {
            SessionArchive.Registry registry = store.archive.read();
            if (!id.equals(registry.active) || registry.pins.containsKey(id)) {
                throw new IllegalStateException("Session changed or already protected");
            }
            registry.pins.put(id, enrollment.verifier(id));
            store.archive.write(registry);
        }
    }

    public Optional<SessionProfile> profileForStartup() throws IOException {
        return profileForStartup(new SessionLock());
    }

    public Optional<SessionProfile> profileForStartup(SessionLock lock) throws IOException {
        synchronized (SessionStore.LOCK) {
            SessionArchive.Registry registry = store.archive.read();
            if (registry.active == null && registry.profiles.isEmpty()) return Optional.empty();
            SessionProfile selected = find(registry, registry.active);
            if (selected == null) throw new IOException("Missing or unknown active session");
            String verifier = registry.pins.get(registry.active);
            if (verifier != null) lock.restoreLocked(registry.active, verifier);
            return Optional.of(selected);
        }
    }

    /** The first profile and its selection commit in the same authenticated manifest. */
    public void createFirstSession(String name) throws IOException {
        synchronized (SessionStore.LOCK) {
            SessionArchive.Registry registry = store.archive.read();
            if (registry.active != null || !registry.profiles.isEmpty()) {
                throw new IllegalStateException("Already enrolled");
            }
            SessionProfile first = SessionStore.newProfile(name);
            registry.active = first.getId();
            registry.profiles.add(first);
            SessionJson.validate(registry.profiles);
            store.archive.insert(registry, first.getId());
        }
    }

    public void deleteInactive(String id) throws IOException {
        deleteInactive(id, null);
    }

    public void deleteInactive(String id, char[] pin) throws IOException {
        store.delete(id, pin);
    }

    public SessionDownloads.Entry saveDownload(String id, String name, byte[] data) throws IOException {
        synchronized (SessionStore.LOCK) {
            return store.archive.downloads(id).save(name, data);
        }
    }

    public List<SessionDownloads.Entry> listDownloads(String id) throws IOException {
        synchronized (SessionStore.LOCK) {
            return store.archive.downloads(id).list();
        }
    }

    public byte[] readDownload(String id, SessionDownloads.Entry entry) throws IOException {
        synchronized (SessionStore.LOCK) {
            return store.archive.downloads(id).read(entry);
        }
    }

    /** No implicit default session on first launch or after deletion. */
    public Optional<State> restoreTabs() throws IOException {
        synchronized (SessionStore.LOCK) {
            SessionArchive.Registry registry = store.archive.read();
            SessionProfile active = find(registry, registry.active);
            return active == null ? Optional.empty() : Optional.of(readTabs(active));
        }
    }

    /** Empty means only the snapshot failed; a missing or changed binding still stops startup. */
    public Optional<State> restoreBoundTabs(SessionProfile bound) throws IOException {
        synchronized (SessionStore.LOCK) {
            SessionArchive.Registry registry = store.archive.read();
            SessionProfile active = find(registry, registry.active);
            if (active == null || !bound.getId().equals(active.getId())
                    || !bound.getDataDirName().equals(active.getDataDirName())) {
                throw new IOException("Session changed");
            }
            try {
                return Optional.of(readTabs(active));
            } catch (IOException unreadable) {
                return Optional.empty();
            }
        }
    }

    public State switchTo(String id) throws IOException {
        return switchTo(id, null);
    }

    /**
     * Commit a selection for the next process. This is a storage operation, NOT a live
     * WebView switch. Browser callers use BrowserApplication.switchSession so the
     * target snapshot is never handed to a process bound to the previous directory.
     */
    public State switchTo(String id, State outgoing) throws IOException {
        synchronized (SessionStore.LOCK) {
            SessionArchive.Registry registry = store.archive.read();
            SessionProfile target = find(registry, id);
            if (target == null) throw new IllegalArgumentException("Unknown session");
            if (outgoing != null) saveTabs(outgoing);
            State restored = readTabs(target);
            registry.active = target.getId();
            store.archive.write(registry);
            return restored;
        }
    }

    public void saveTabs(State state) throws IOException {
        synchronized (SessionStore.LOCK) {
            String id = state.profile().getId();
            SessionArchive.Registry registry = store.archive.read();
            SessionProfile active = find(registry, registry.active);
            if (active == null || !active.getId().equals(id)
                    || !active.getDataDirName().equals(state.profile().getDataDirName())) {
                throw new IllegalStateException("Session is not active");
            }
            try {
                JSONObject tabs = new JSONObject().put("urls", new JSONArray(state.urls()))
                        .put("activeIndex", state.activeIndex());
                store.archive.writeTabs(id, tabs.toString().getBytes(StandardCharsets.UTF_8));
            } catch (JSONException e) {
                throw new IOException("Cannot encode session tabs", e);
            }
        }
    }

    private static SessionProfile find(SessionArchive.Registry registry, String id) {
        for (SessionProfile profile : registry.profiles) {
            if (profile.getId().equals(id)) return profile;
        }
        return null;
    }

    private State readTabs(SessionProfile profile) throws IOException {
        byte[] data = store.archive.readTabs(profile.getId());
        if (data == null) return new State(profile, Collections.emptyList(), 0);
        return parseTabs(profile, data);
    }

    static State parseTabs(SessionProfile profile, byte[] data) throws IOException {
        try {
            JSONObject tabs = new JSONObject(new String(data, StandardCharsets.UTF_8));
            JSONArray entries = tabs.getJSONArray("urls");
            List<String> urls = new ArrayList<>(entries.length());
            for (int i = 0; i < entries.length(); i++) {
                if (!(entries.get(i) instanceof String url)) throw new IOException("Invalid tab URL");
                urls.add(url);
            }
            if (!(tabs.get("activeIndex") instanceof Integer index)) throw new IOException("Invalid tab index");
            return new State(profile, urls, index);
        } catch (JSONException | IllegalArgumentException e) {
            throw new IOException("Invalid session tabs");
        }
    }
}
