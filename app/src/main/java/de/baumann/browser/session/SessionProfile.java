package de.baumann.browser.session;

public final class SessionProfile {
    private final String id;
    private final String name;
    private final String dataDirName;
    private final long createdAt;

    public SessionProfile(String id, String name, String dataDirName, long createdAt) {
        this.id = id;
        this.name = name;
        this.dataDirName = dataDirName;
        this.createdAt = createdAt;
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
}
