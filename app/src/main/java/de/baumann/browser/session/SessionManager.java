package de.baumann.browser.session;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Coordinator-side session and tab state only. Call off the main thread, not to rebind a live WebView. */
public final class SessionManager {
    private final SessionStore store;
    private final Path activeFile;
    private final Path enrollmentFile;

    public SessionManager(Context context) {
        this(new SessionStore(context), context.getNoBackupFilesDir().toPath());
    }

    SessionManager(SessionStore store, Path noBackupDir) {
        this.store = store;
        activeFile = noBackupDir.resolve("active-session");
        enrollmentFile = activeFile.resolveSibling("enrolling-session");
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

    /** Read only the committed identity at process bootstrap, before any WebView API. */
    public Optional<SessionProfile> profileForStartup() throws IOException {
        synchronized (SessionStore.LOCK) {
            String id = activeId();
            if (id == null && store.load().isEmpty()) return Optional.empty();
            SessionProfile selected = find(id);
            if (selected == null) throw new IOException("Missing or unknown active session");
            return Optional.of(selected);
        }
    }

    /**
     * Enroll from the legacy directory. Stage the exact ID before publishing the registry:
     * process death between writes must not leave an unbootable registry with no selection.
     * Publishing the registry commits enrollment; the next activeId() finalizes it.
     */
    public void createFirstSession(String name) throws IOException {
        synchronized (SessionStore.LOCK) {
            if (activeId() != null || !store.load().isEmpty()) {
                throw new IllegalStateException("Already enrolled");
            }
            SessionProfile first = SessionStore.newProfile(name);
            SessionStore.writeAtomically(enrollmentFile, first.getId());
            store.save(Collections.singletonList(first));
        }
    }

    public void deleteInactive(String id) throws IOException {
        synchronized (SessionStore.LOCK) {
            if (id.equals(activeId())) throw new IllegalStateException("Session is active");
            if (!store.delete(id)) throw new IllegalArgumentException("Unknown session");
        }
    }

    /** No implicit default session on first launch or after deletion. */
    public Optional<State> restoreTabs() throws IOException {
        synchronized (SessionStore.LOCK) {
            SessionProfile active = find(activeId());
            return active == null ? Optional.empty() : Optional.of(readTabs(active));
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
            SessionProfile target = find(id);
            if (target == null) throw new IllegalArgumentException("Unknown session");
            if (outgoing != null) saveTabs(outgoing);
            State restored = readTabs(target);
            SessionStore.writeAtomically(activeFile, target.getId());
            return restored;
        }
    }

    public void saveTabs(State state) throws IOException {
        synchronized (SessionStore.LOCK) {
            String id = state.profile().getId();
            SessionProfile active = find(activeId());
            if (active == null || !active.getId().equals(id)
                    || !active.getDataDirName().equals(state.profile().getDataDirName())) {
                throw new IllegalStateException("Session is not active");
            }
            try {
                JSONObject tabs = new JSONObject().put("urls", new JSONArray(state.urls()))
                        .put("activeIndex", state.activeIndex());
                SessionStore.writeAtomically(tabsFile(id), tabs.toString());
            } catch (JSONException e) {
                throw new IOException("Cannot encode session tabs", e);
            }
        }
    }

    private SessionProfile find(String id) throws IOException {
        if (id == null) return null;
        for (SessionProfile profile : store.load()) {
            if (profile.getId().equals(id)) return profile;
        }
        return null;
    }

    private String activeId() throws IOException {
        try {
            return new String(Files.readAllBytes(activeFile), StandardCharsets.UTF_8);
        } catch (NoSuchFileException e) {
            // Never infer a selection from a lone profile (e.g. a restored backup).
            String staged;
            try {
                staged = new String(Files.readAllBytes(enrollmentFile), StandardCharsets.UTF_8);
            } catch (NoSuchFileException absent) {
                return null;
            }
            List<SessionProfile> profiles = store.load();
            if (profiles.size() != 1 || !profiles.get(0).getId().equals(staged)) return null;
            Files.move(enrollmentFile, activeFile, StandardCopyOption.ATOMIC_MOVE);
            return staged;
        }
    }

    private Path tabsFile(String id) {
        return activeFile.resolveSibling("tabs-" + id + ".json");
    }

    private State readTabs(SessionProfile profile) throws IOException {
        try {
            byte[] data = Files.readAllBytes(tabsFile(profile.getId()));
            JSONObject tabs = new JSONObject(new String(data, StandardCharsets.UTF_8));
            JSONArray entries = tabs.getJSONArray("urls");
            List<String> urls = new ArrayList<>(entries.length());
            for (int i = 0; i < entries.length(); i++) {
                if (!(entries.get(i) instanceof String url)) throw new IOException("Invalid tab URL");
                urls.add(url);
            }
            if (!(tabs.get("activeIndex") instanceof Integer index)) throw new IOException("Invalid tab index");
            return new State(profile, urls, index);
        } catch (NoSuchFileException e) {
            return new State(profile, Collections.emptyList(), 0);
        } catch (JSONException | IllegalArgumentException e) {
            throw new IOException("Invalid session tabs", e);
        }
    }
}
