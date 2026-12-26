package com.iceclient.app;

import java.io.File;

/** Small Java boundary to Ice's Rust ARM64 core. */
public final class NativeCore {
    private static final boolean AVAILABLE;

    static {
        boolean loaded;
        try {
            System.loadLibrary("ice_core");
            loaded = true;
        } catch (LinkageError | SecurityException error) {
            loaded = false;
        }
        AVAILABLE = loaded;
    }

    private NativeCore() {}

    public static boolean isAvailable() {
        return AVAILABLE;
    }

    public static boolean validateArchive(File file, long maxExpandedBytes, int maxEntries) {
        if (!AVAILABLE || file == null || !file.isFile()
                || maxExpandedBytes <= 0 || maxEntries <= 0) {
            return false;
        }
        return nativeValidateArchivePath(file.getAbsolutePath(), maxExpandedBytes, maxEntries);
    }

    private static native boolean nativeValidateArchivePath(
            String path, long maxExpandedBytes, int maxEntries);
}
