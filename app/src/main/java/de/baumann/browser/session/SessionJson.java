package de.baumann.browser.session;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/** Shared validation for legacy imports and authenticated profiles. */
final class SessionJson {
    private static final Pattern SAFE_KEY = Pattern.compile("[a-zA-Z0-9_-]+");

    private SessionJson() {}

    static SessionProfile decode(JSONObject entry) throws JSONException, IOException {
        Object createdAt = entry.get("createdAt");
        if (!(entry.get("id") instanceof String id)
                || !(entry.get("name") instanceof String name)
                || !(entry.get("dataDirName") instanceof String dir)
                || !(createdAt instanceof Long || createdAt instanceof Integer)) {
            throw new IOException("Invalid session fields");
        }
        return new SessionProfile(id, name, dir, ((Number) createdAt).longValue(),
                readProxy(entry), readPrivacy(entry));
    }

    static JSONObject encode(SessionProfile profile) throws JSONException {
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
        return entry;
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

    static boolean validId(String id) {
        return SAFE_KEY.matcher(id).matches();
    }

    static void validate(List<SessionProfile> profiles) throws IOException {
        Set<String> ids = new HashSet<>();
        Set<String> directories = new HashSet<>();
        for (SessionProfile profile : profiles) {
            String id = Objects.requireNonNull(profile.getId(), "id");
            String dir = Objects.requireNonNull(profile.getDataDirName(), "dataDirName");
            if (!validId(id) || !SAFE_KEY.matcher(dir).matches()
                    || !ids.add(id) || !directories.add(dir)) {
                throw new IOException("Invalid or duplicate session ID or directory");
            }
            if (Objects.requireNonNull(profile.getName(), "name").trim().isEmpty()) {
                throw new IOException("Empty session name");
            }
        }
    }
}
