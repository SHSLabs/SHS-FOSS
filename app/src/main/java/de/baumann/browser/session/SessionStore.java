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
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

/** Session metadata owned by the coordinator process. Call off the main thread. */
public final class SessionStore {
    // Serialize registry changes with SessionManager snapshots and active-ID updates.
    static final Object LOCK = new Object();
    private static final Pattern SAFE_KEY = Pattern.compile("[a-zA-Z0-9_-]+");
    private final Path file;

    public SessionStore(Context context) {
        this(context.getFilesDir().toPath());
    }

    SessionStore(Path filesDir) {
        file = filesDir.resolve("sessions.json");
    }

    public List<SessionProfile> load() throws IOException {
        synchronized (LOCK) {
            List<SessionProfile> profiles = new ArrayList<>();
            try {
                String json = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
                JSONArray entries = new JSONArray(json);
                for (int i = 0; i < entries.length(); i++) {
                    JSONObject entry = entries.getJSONObject(i);
                    Object createdAt = entry.get("createdAt");
                    if (!(entry.get("id") instanceof String id)
                            || !(entry.get("name") instanceof String name)
                            || !(entry.get("dataDirName") instanceof String dir)
                            || !(createdAt instanceof Long || createdAt instanceof Integer)) {
                        throw new IOException("Invalid session fields");
                    }
                    profiles.add(new SessionProfile(id, name, dir, ((Number) createdAt).longValue(),
                            readProxy(entry), readPrivacy(entry)));
                }
            } catch (NoSuchFileException e) {
                // The registry is created on the first save.
            } catch (JSONException e) {
                throw new IOException("Invalid session registry", e);
            }
            validate(profiles);
            return profiles;
        }
    }

    private static Optional<ProxySettings> readProxy(JSONObject entry) throws IOException {
        // Only absence means unconfigured (including registries predating this field).
        if (!entry.has("proxy")) return Optional.empty();
        if (!(entry.opt("proxy") instanceof JSONObject proxy) || proxy.length() != 3
                || !(proxy.opt("type") instanceof String type)
                || !(proxy.opt("host") instanceof String host)
                || !(proxy.opt("port") instanceof Integer port)) {
            throw new IOException("Invalid session proxy fields");
        }
        try {
            return Optional.of(new ProxySettings(ProxySettings.Type.valueOf(type), host, port));
        } catch (IllegalArgumentException e) {
            // Do not include untrusted endpoint data in diagnostics.
            throw new IOException("Invalid session proxy settings");
        }
    }

    private static PrivacySettings readPrivacy(JSONObject entry) throws IOException {
        if (!entry.has("privacy")) return PrivacySettings.INHERIT;
        // Never silently coerce malformed flags or discard an unrecognized restriction on save.
        if (!(entry.opt("privacy") instanceof JSONObject privacy) || privacy.length() != 3
                || !(privacy.opt("blockTrackers") instanceof Boolean trackers)
                || !(privacy.opt("reduceFingerprinting") instanceof Boolean fingerprint)
                || !(privacy.opt("restrictWebRtc") instanceof Boolean webRtc)) {
            throw new IOException("Invalid session privacy settings");
        }
        return new PrivacySettings(trackers, fingerprint, webRtc);
    }

    private static void validate(List<SessionProfile> profiles) throws IOException {
        Set<String> ids = new HashSet<>();
        Set<String> directories = new HashSet<>();
        for (SessionProfile profile : profiles) {
            String id = Objects.requireNonNull(profile.getId(), "id");
            String dir = Objects.requireNonNull(profile.getDataDirName(), "dataDirName");
            if (!SAFE_KEY.matcher(id).matches() || !SAFE_KEY.matcher(dir).matches()
                    || !ids.add(id) || !directories.add(dir)) {
                throw new IOException("Invalid or duplicate session ID or directory");
            }
            if (Objects.requireNonNull(profile.getName(), "name").trim().isEmpty()) {
                throw new IOException("Empty session name");
            }
        }
    }

    public void save(List<SessionProfile> profiles) throws IOException {
        synchronized (LOCK) {
            List<SessionProfile> snapshot = new ArrayList<>(profiles);
            validate(snapshot);
            JSONArray entries = new JSONArray();
            try {
                for (SessionProfile profile : snapshot) {
                    JSONObject entry = new JSONObject()
                            .put("id", profile.getId())
                            .put("name", profile.getName())
                            .put("dataDirName", profile.getDataDirName())
                            .put("createdAt", profile.getCreatedAt());
                    if (profile.getProxySettings().isPresent()) {
                        ProxySettings proxy = profile.getProxySettings().get();
                        entry.put("proxy", new JSONObject()
                                .put("type", proxy.type().name())
                                .put("host", proxy.host())
                                .put("port", proxy.port()));
                    }
                    PrivacySettings privacy = profile.getPrivacySettings();
                    if (!privacy.equals(PrivacySettings.INHERIT)) {
                        entry.put("privacy", new JSONObject()
                                .put("blockTrackers", privacy.blockTrackers())
                                .put("reduceFingerprinting", privacy.reduceFingerprinting())
                                .put("restrictWebRtc", privacy.restrictWebRtc()));
                    }
                    entries.put(entry);
                }
            } catch (JSONException e) {
                throw new IOException("Cannot encode session registry", e);
            }

            writeAtomically(file, entries.toString());
        }
    }

    /** Caller holds LOCK for the entire read-modify-write operation. */
    static void writeAtomically(Path file, String content) throws IOException {
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.write(temp, content.getBytes(StandardCharsets.UTF_8));
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    static SessionProfile newProfile(String name) {
        String id = UUID.randomUUID().toString();
        return new SessionProfile(id, name, "session_" + id, System.currentTimeMillis());
    }

    public SessionProfile create(String name) throws IOException {
        synchronized (LOCK) {
            List<SessionProfile> profiles = load();
            SessionProfile profile = newProfile(name);
            profiles.add(profile);
            save(profiles);
            return profile;
        }
    }

    /** Only the label changes. The directory and tab snapshot remain keyed by the same identity. */
    public void rename(String id, String name) throws IOException {
        update(id, profile -> profile.withName(name));
    }

    /** Stores a request for this session only. Does not apply a proxy to WebView or native traffic. */
    public void setProxySettings(String id, ProxySettings settings) throws IOException {
        update(id, profile -> profile.withProxySettings(Optional.of(settings)));
    }

    public void clearProxySettings(String id) throws IOException {
        update(id, profile -> profile.withProxySettings(Optional.empty()));
    }

    /** Applied at the next process binding. Pass PrivacySettings.INHERIT to remove session rules. */
    public void setPrivacySettings(String id, PrivacySettings settings) throws IOException {
        update(id, profile -> profile.withPrivacySettings(settings));
    }

    private void update(String id, UnaryOperator<SessionProfile> change) throws IOException {
        synchronized (LOCK) {
            List<SessionProfile> profiles = load();
            for (int i = 0; i < profiles.size(); i++) {
                SessionProfile profile = profiles.get(i);
                if (profile.getId().equals(id)) {
                    profiles.set(i, change.apply(profile));
                    save(profiles);
                    return;
                }
            }
            throw new IllegalArgumentException("Unknown session");
        }
    }

    /** Removes only the profile record, not the browser data directory. */
    public boolean delete(String id) throws IOException {
        synchronized (LOCK) {
            List<SessionProfile> profiles = load();
            if (!profiles.removeIf(profile -> profile.getId().equals(id))) {
                return false;
            }
            save(profiles);
            return true;
        }
    }
}
