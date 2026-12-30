package de.baumann.browser.session;

import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

public final class SessionProfile {
    private final String id;
    private final String name;
    private final String dataDirName;
    private final long createdAt;
    private final Optional<ProxySettings> proxySettings;
    private final PrivacySettings privacySettings;

    public SessionProfile(String id, String name, String dataDirName, long createdAt) {
        this(id, name, dataDirName, createdAt, Optional.empty());
    }

    public SessionProfile(String id, String name, String dataDirName, long createdAt,
                          Optional<ProxySettings> proxySettings) {
        this(id, name, dataDirName, createdAt, proxySettings, PrivacySettings.INHERIT);
    }

    SessionProfile(String id, String name, String dataDirName, long createdAt,
                   Optional<ProxySettings> proxySettings, PrivacySettings privacySettings) {
        this.id = id;
        this.name = name;
        this.dataDirName = dataDirName;
        this.createdAt = createdAt;
        this.proxySettings = Objects.requireNonNull(proxySettings, "proxySettings");
        this.privacySettings = Objects.requireNonNull(privacySettings, "privacySettings");
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDataDirName() {
        return dataDirName;
    }

    /** Bookmarks follow the bound identity, not its display name or the next startup selection. */
    public Path bookmarkDatabase(Path noBackupDir) {
        return bookmarkDatabase(noBackupDir, id);
    }

    static Path bookmarkDatabase(Path noBackupDir, String id) {
        return database(noBackupDir, "bookmarks-", id);
    }

    public Path faviconDatabase(Path noBackupDir) {
        return faviconDatabase(noBackupDir, id);
    }

    static Path faviconDatabase(Path noBackupDir, String id) {
        return database(noBackupDir, "favicons-", id);
    }

    private static Path database(Path noBackupDir, String prefix, String id) {
        if (id == null || !SessionJson.validId(id)) throw new IllegalArgumentException("Invalid session ID");
        return noBackupDir.resolve(prefix + id + ".db");
    }

    public long getCreatedAt() {
        return createdAt;
    }

    /** Empty means unconfigured, not a verified direct connection. */
    public Optional<ProxySettings> getProxySettings() {
        return proxySettings;
    }

    public PrivacySettings getPrivacySettings() {
        return privacySettings;
    }

    SessionProfile withPrivacySettings(PrivacySettings settings) {
        return new SessionProfile(id, name, dataDirName, createdAt, proxySettings, settings);
    }

    SessionProfile withName(String name) {
        return new SessionProfile(id, name, dataDirName, createdAt, proxySettings, privacySettings);
    }

    SessionProfile withProxySettings(Optional<ProxySettings> settings) {
        return new SessionProfile(id, name, dataDirName, createdAt, settings, privacySettings);
    }
}
