package com.iceclient.launcher.ui;

/** Immutable launcher-facing view of an installed native mod. */
public final class IceModInfo {
    public final String id;
    public final String displayName;
    public final String author;
    public final String version;
    public final String entryPath;
    public final boolean enabled;

    public IceModInfo(String id, String displayName, String author,
                      String version, String entryPath, boolean enabled) {
        this.id = id == null ? "" : id;
        this.displayName = displayName == null ? this.id : displayName;
        this.author = author == null ? "" : author;
        this.version = version == null ? "?" : version;
        this.entryPath = entryPath == null ? "" : entryPath;
        this.enabled = enabled;
    }
}
