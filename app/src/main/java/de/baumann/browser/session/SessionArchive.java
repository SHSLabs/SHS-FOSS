package de.baumann.browser.session;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static java.nio.charset.StandardCharsets.UTF_8;

/** All calls hold SessionStore.LOCK. The encrypted manifest is the commit point. */
final class SessionArchive {
    static final class Registry {
        final List<SessionProfile> profiles = new ArrayList<>();
        final Map<String, String> pins = new HashMap<>();
        final Map<String, String> secrets = new HashMap<>(); // ciphertext only
        String active;
        String retiring;

        int indexOf(String id) {
            for (int i = 0; i < profiles.size(); i++) {
                if (profiles.get(i).getId().equals(id)) return i;
            }
            throw new IllegalArgumentException("Unknown session");
        }
    }

    private final Path legacy;
    private final Path directory;
    private final Path file;
    private final Path preparing;
    private final SessionCipher cipher;

    SessionArchive(Path filesDir, Path noBackupDir, SessionCipher cipher) {
        legacy = filesDir.resolve("sessions.json");
        directory = noBackupDir;
        file = directory.resolve("sessions.enc");
        preparing = directory.resolve("sessions.preparing");
        this.cipher = cipher;
    }

    Registry read() throws IOException {
        byte[] bytes = readIfPresent(file);
        if (bytes == null) return initialize();
        // Never interpret a broken encrypted file as legacy JSON, or regenerate a lost key.
        Registry registry = new Registry();
        try {
            JSONObject manifest = new JSONObject(new String(cipher.open(null, "registry", bytes), UTF_8));
            JSONArray entries = manifest.getJSONArray("profiles");
            for (int i = 0; i < entries.length(); i++) {
                JSONObject entry = entries.getJSONObject(i);
                String id = entry.getString("id");
                if (!SessionJson.validId(id)) throw new IOException("Invalid profile ID");
                byte[] payload = open(id, "profile", entry.getString("sealed"));
                SessionProfile profile = SessionJson.decode(new JSONObject(new String(payload, UTF_8)));
                if (!id.equals(profile.getId())) throw new IOException("Mismatched profile ID");
                registry.profiles.add(profile);
                if (entry.has("pin")) registry.pins.put(id, entry.getString("pin"));
                if (entry.has("secret")) {
                    if (profile.getProxySettings().isEmpty()) throw new IOException("Missing proxy endpoint");
                    registry.secrets.put(id, entry.getString("secret"));
                }
            }
            SessionJson.validate(registry.profiles);
            if (manifest.has("active")) registry.active = manifest.getString("active");
            if (manifest.has("retiring")) registry.retiring = manifest.getString("retiring");
        } catch (JSONException e) {
            throw new IOException("Invalid session registry");
        }
        if (Files.exists(preparing)) finishImport();
        if (registry.retiring != null) finishRetirement(registry);
        return registry;
    }

    // Until publication, original files are authoritative. A marker allows retry after a
    // crash between key generation and atomic rename, but not a silent post-import reset.
    private Registry initialize() throws IOException {
        Registry registry = new Registry();
        byte[] source = readIfPresent(legacy);
        byte[] selection = readIfPresent(directory.resolve("active-session"));
        if (source == null) {
            if (selection != null) throw new IOException("Missing legacy registry");
            if (Files.exists(preparing)) {
                // The import marker is authoritative for an interrupted empty enrollment.
                cipher.provision(null);
                write(registry);
                finishImport();
            } else if (cipher.hasRegistryKey()) {
                throw new IOException("Missing encrypted registry");
            }
            return registry;
        }
        try {
            JSONArray entries = new JSONArray(new String(source, UTF_8));
            for (int i = 0; i < entries.length(); i++) {
                registry.profiles.add(SessionJson.decode(entries.getJSONObject(i)));
            }
        } catch (JSONException e) {
            throw new IOException("Invalid legacy registry");
        }
        SessionJson.validate(registry.profiles);
        if (selection != null) registry.active = new String(selection, UTF_8);
        else if (registry.profiles.size() == 1) {
            byte[] staged = readIfPresent(directory.resolve("enrolling-session"));
            String id = registry.profiles.get(0).getId();
            if (staged != null && id.equals(new String(staged, UTF_8))) registry.active = id;
        }
        beginImport();
        for (SessionProfile profile : registry.profiles) {
            String id = profile.getId();
            cipher.provision(id);
            byte[] tabs = readIfPresent(directory.resolve("tabs-" + id + ".json"));
            if (tabs != null) {
                SessionManager.parseTabs(profile, tabs); // validate before discarding the source
                writeTabs(id, tabs);
            }
        }
        write(registry);
        finishImport();
        return registry;
    }

    private void beginImport() throws IOException {
        writeAtomically(preparing, new byte[0]);
        cipher.provision(null);
    }

    private void finishImport() throws IOException {
        removeWithTemp(legacy);
        removeWithTemp(directory.resolve("active-session"));
        removeWithTemp(directory.resolve("enrolling-session"));
        // Include orphan plaintext snapshots from deletions by older versions.
        try (DirectoryStream<Path> paths = Files.newDirectoryStream(directory, "tabs-*.json*")) {
            for (Path path : paths) {
                if (path.getFileName().toString().matches("tabs-[a-zA-Z0-9_-]+\\.json(\\.tmp)?")) {
                    Files.deleteIfExists(path);
                }
            }
        }
        Files.deleteIfExists(preparing);
    }

    void insert(Registry registry, String id) throws IOException {
        boolean initial = Files.notExists(file);
        if (initial) beginImport();
        cipher.provision(id);
        write(registry);
        if (initial) finishImport();
    }

    void write(Registry registry) throws IOException {
        SessionJson.validate(registry.profiles);
        try {
            JSONArray entries = new JSONArray();
            for (SessionProfile profile : registry.profiles) {
                String id = profile.getId();
                entries.put(new JSONObject().put("id", id)
                        .put("sealed", seal(id, "profile", SessionJson.encode(profile)))
                        .put("pin", registry.pins.get(id))
                        .put("secret", registry.secrets.get(id)));
            }
            JSONObject manifest = new JSONObject().put("profiles", entries)
                    .put("active", registry.active).put("retiring", registry.retiring);
            writeAtomically(file, cipher.seal(null, "registry", manifest.toString().getBytes(UTF_8)));
        } catch (JSONException e) {
            throw new IOException("Cannot encode session registry");
        }
    }

    void retire(Registry registry, String id) throws IOException {
        registry.retiring = id;
        write(registry); // Commit removal before destroying the only key for this identity.
        finishRetirement(registry);
    }

    private void finishRetirement(Registry registry) throws IOException {
        String id = registry.retiring;
        if (!SessionJson.validId(id) || id.equals(registry.active)
                || registry.profiles.stream().anyMatch(p -> p.getId().equals(id))) {
            throw new IOException("Invalid session deletion");
        }
        // A failed key revocation must not strand plaintext, and a blocked file must
        // not prevent deletion of its siblings. Retain the marker until all succeed.
        IOException failure = null;
        try {
            cipher.revoke(id);
        } catch (IOException e) {
            failure = e;
        }
        Path plaintext = directory.resolve("tabs-" + id + ".json");
        Path encrypted = tabsFile(id);
        List<Path> files = new ArrayList<>(List.of(plaintext, temp(plaintext), encrypted, temp(encrypted)));
        for (Path database : List.of(SessionProfile.bookmarkDatabase(directory, id),
                SessionProfile.faviconDatabase(directory, id))) {
            files.add(database);
            for (String suffix : List.of("-journal", "-wal", "-shm")) {
                files.add(database.resolveSibling(database.getFileName() + suffix));
            }
        }
        for (Path path : files) {
            try {
                Files.deleteIfExists(path);
            } catch (IOException e) {
                if (failure == null) failure = e;
                else failure.addSuppressed(e);
            }
        }
        try {
            SessionDownloads.retire(directory, id);
        } catch (IOException e) {
            if (failure == null) failure = e;
            else failure.addSuppressed(e);
        }
        if (failure != null) throw failure;
        registry.retiring = null;
        write(registry); // Failure leaves an authenticated, idempotent retry on the next read.
    }

    SessionDownloads downloads(String id) throws IOException {
        if (id == null || !id.equals(read().active) || !SessionJson.validId(id)) {
            throw new IllegalStateException("Session is not active");
        }
        return new SessionDownloads(directory, id, cipher);
    }

    private Path tabsFile(String id) {
        return directory.resolve("tabs-" + id + ".enc");
    }

    void writeTabs(String id, byte[] data) throws IOException {
        writeAtomically(tabsFile(id), cipher.seal(id, "tabs", data));
    }

    byte[] readTabs(String id) throws IOException {
        byte[] bytes = readIfPresent(tabsFile(id));
        return bytes == null ? null : cipher.open(id, "tabs", bytes);
    }

    private String seal(String id, String purpose, JSONObject object) throws IOException {
        return Base64.getEncoder().encodeToString(cipher.seal(id, purpose, object.toString().getBytes(UTF_8)));
    }

    private byte[] open(String id, String purpose, String encoded) throws IOException {
        try {
            return cipher.open(id, purpose, Base64.getDecoder().decode(encoded));
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid encrypted session data");
        }
    }

    private static String credentialPurpose(ProxySettings endpoint) {
        return "proxy:" + endpoint.type() + ":" + endpoint.port() + ":" + endpoint.host();
    }

    String sealCredentials(String id, ProxySettings endpoint, ProxyCredentials value) throws IOException {
        try {
            JSONObject data = new JSONObject().put("username", value.username()).put("password", value.password());
            return seal(id, credentialPurpose(endpoint), data);
        } catch (JSONException e) {
            throw new IOException("Cannot encode proxy credentials");
        }
    }

    ProxyCredentials openCredentials(String id, ProxySettings endpoint, String sealed) throws IOException {
        try {
            JSONObject data = new JSONObject(new String(open(id, credentialPurpose(endpoint), sealed), UTF_8));
            return new ProxyCredentials(data.getString("username"), data.getString("password"));
        } catch (JSONException | IllegalArgumentException e) {
            throw new IOException("Invalid proxy credentials");
        }
    }

    private static byte[] readIfPresent(Path path) throws IOException {
        try {
            return Files.readAllBytes(path);
        } catch (NoSuchFileException e) {
            return null;
        }
    }

    private static Path temp(Path file) {
        return file.resolveSibling(file.getFileName() + ".tmp");
    }

    private static void removeWithTemp(Path file) throws IOException {
        Files.deleteIfExists(file);
        Files.deleteIfExists(temp(file));
    }

    static void writeAtomically(Path file, byte[] content) throws IOException {
        Path tmp = temp(file);
        try {
            Files.write(tmp, content);
            try (FileChannel channel = FileChannel.open(tmp, StandardOpenOption.WRITE)) {
                channel.force(true);
            }
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
