package de.baumann.browser.session;

import android.content.Context;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;

import de.baumann.browser.session.SessionArchive.Registry;

/** Session metadata owned by the coordinator process. Call off the main thread. */
public final class SessionStore {
    // Serialize registry changes with SessionManager snapshots and active-ID updates.
    static final Object LOCK = new Object();
    final SessionArchive archive;

    public SessionStore(Context context) {
        this(context.getFilesDir().toPath(), context.getNoBackupFilesDir().toPath(),
                new SessionCipher.AndroidKeys());
    }

    SessionStore(Path filesDir, Path noBackupDir, SessionCipher.Keys keys) {
        archive = new SessionArchive(filesDir, noBackupDir, new SessionCipher(keys));
    }

    public List<SessionProfile> load() throws IOException {
        synchronized (LOCK) {
            return archive.read().profiles;
        }
    }

    static SessionProfile newProfile(String name) {
        String id = UUID.randomUUID().toString();
        return new SessionProfile(id, name, "session_" + id, System.currentTimeMillis());
    }

    public SessionProfile create(String name) throws IOException {
        SessionProfile profile = newProfile(name);
        add(profile);
        return profile;
    }

    /** Create an inactive session from privacy flags only. Never reuse the source profile or its routing. */
    public SessionProfile duplicateConfiguration(String sourceId, String newName) throws IOException {
        synchronized (LOCK) {
            Registry registry = archive.read();
            PrivacySettings source = registry.profiles.get(registry.indexOf(sourceId)).getPrivacySettings();
            // Explicit allowlist: new profile fields must not become copyable by default.
            PrivacySettings rules = new PrivacySettings(source.blockTrackers(),
                    source.reduceFingerprinting(), source.restrictWebRtc());
            SessionProfile copy = newProfile(newName).withPrivacySettings(rules);
            insert(registry, copy);
            return copy;
        }
    }

    // No bulk replacement: removing an identity must go through key revocation.
    void add(SessionProfile profile) throws IOException {
        synchronized (LOCK) {
            insert(archive.read(), profile);
        }
    }

    private void insert(Registry registry, SessionProfile profile) throws IOException {
        registry.profiles.add(profile);
        SessionJson.validate(registry.profiles);
        archive.insert(registry, profile.getId());
    }

    /** Only the label changes. The directory and tab snapshot remain keyed by the same identity. */
    public void rename(String id, String name) throws IOException {
        update(id, profile -> profile.withName(name));
    }

    /** Endpoint-only replacement deliberately drops any previously stored credentials. */
    public void setProxySettings(String id, ProxySettings settings) throws IOException {
        replaceProxy(id, Optional.of(settings), null, false);
    }

    /** Atomically store the endpoint and its credentials. This does not route traffic. */
    public void setProxySettings(String id, ProxySettings settings, ProxyCredentials credentials) throws IOException {
        replaceProxy(id, Optional.of(settings), Objects.requireNonNull(credentials), false);
    }

    public void clearProxySettings(String id) throws IOException {
        replaceProxy(id, Optional.empty(), null, false);
    }

    public void editActiveProxy(String id, Optional<ProxySettings> settings) throws IOException {
        replaceProxy(id, settings, null, true);
    }

    private void replaceProxy(String id, Optional<ProxySettings> settings, ProxyCredentials credentials,
                              boolean requireActive) throws IOException {
        synchronized (LOCK) {
            Registry registry = archive.read();
            if (requireActive && !id.equals(registry.active)) throw new IllegalStateException("Session changed");
            int index = registry.indexOf(id);
            registry.profiles.set(index, registry.profiles.get(index).withProxySettings(settings));
            if (credentials == null) registry.secrets.remove(id);
            else registry.secrets.put(id, archive.sealCredentials(id, settings.get(), credentials));
            archive.write(registry);
        }
    }

    /** Access separately; simply listing profiles must not decrypt passwords. */
    public Optional<ProxyCredentials> getProxyCredentials(String id) throws IOException {
        synchronized (LOCK) {
            Registry registry = archive.read();
            SessionProfile profile = registry.profiles.get(registry.indexOf(id));
            String sealed = registry.secrets.get(id);
            if (sealed == null) return Optional.empty();
            return Optional.of(archive.openCredentials(id, profile.getProxySettings().get(), sealed));
        }
    }

    public void clearProxyCredentials(String id) throws IOException {
        synchronized (LOCK) {
            Registry registry = archive.read();
            registry.indexOf(id);
            if (registry.secrets.remove(id) != null) archive.write(registry);
        }
    }

    /** Applied at the next process binding. Pass PrivacySettings.INHERIT to remove session rules. */
    public void setPrivacySettings(String id, PrivacySettings settings) throws IOException {
        update(id, profile -> profile.withPrivacySettings(settings));
    }

    public void setPrivacyAndOrbot(String id, PrivacySettings settings, boolean useOrbot) throws IOException {
        synchronized (LOCK) {
            Registry registry = archive.read();
            int index = registry.indexOf(id);
            SessionProfile profile = registry.profiles.get(index);
            if (!id.equals(registry.active)) throw new IllegalStateException("Session changed");
            Optional<ProxySettings> route = profile.getProxySettings();
            if (route.isEmpty() && useOrbot) route = Optional.of(TorMode.ORBOT);
            else if (route.equals(Optional.of(TorMode.ORBOT)) && !useOrbot) {
                route = Optional.empty();
                registry.secrets.remove(id);
            }
            registry.profiles.set(index, profile.withPrivacySettings(settings).withProxySettings(route));
            archive.write(registry);
        }
    }

    private void update(String id, UnaryOperator<SessionProfile> change) throws IOException {
        synchronized (LOCK) {
            Registry registry = archive.read();
            int index = registry.indexOf(id);
            registry.profiles.set(index, change.apply(registry.profiles.get(index)));
            archive.write(registry);
        }
    }

    /** Never allow direct store callers to remove the selected identity. */
    void delete(String id) throws IOException {
        delete(id, null);
    }

    void delete(String id, char[] pin) throws IOException {
        synchronized (LOCK) {
            Registry registry = archive.read();
            if (id.equals(registry.active)) throw new IllegalStateException("Session is active");
            int index = registry.indexOf(id);
            String verifier = registry.pins.get(id);
            if (verifier != null) {
                SessionLock target = new SessionLock();
                target.restoreLocked(id, verifier);
                if (!target.verifyPin(id, pin)) throw new SecurityException("Session PIN required");
            }
            registry.profiles.remove(index);
            registry.pins.remove(id);
            registry.secrets.remove(id);
            archive.retire(registry, id);
        }
    }
}
