package de.baumann.browser.session;

import java.util.Objects;
import java.util.Optional;

public final class SessionProfile {
    private final String id;
    private final String name;
    private final String dataDirName;
    private final long createdAt;
    private final Optional<ProxySettings> proxySettings;

    public SessionProfile(String id, String name, String dataDirName, long createdAt) {
        this(id, name, dataDirName, createdAt, Optional.empty());
    }

    public SessionProfile(String id, String name, String dataDirName, long createdAt,
                          Optional<ProxySettings> proxySettings) {
        this.id = id;
        this.name = name;
        this.dataDirName = dataDirName;
        this.createdAt = createdAt;
        this.proxySettings = Objects.requireNonNull(proxySettings, "proxySettings");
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

    public long getCreatedAt() {
        return createdAt;
    }

    /** Empty means unconfigured, not a verified direct connection. */
    public Optional<ProxySettings> getProxySettings() {
        return proxySettings;
    }

    SessionProfile withName(String name) {
        return new SessionProfile(id, name, dataDirName, createdAt, proxySettings);
    }

    SessionProfile withProxySettings(Optional<ProxySettings> settings) {
        return new SessionProfile(id, name, dataDirName, createdAt, settings);
    }
}
