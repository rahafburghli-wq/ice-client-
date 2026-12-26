package com.iceclient.app;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;

/** Deletes only a regular file directly inside the selected Ice library folder. */
public final class ImportedFileOperations {
    private ImportedFileOperations() {}

    public static void delete(File libraryFolder, File candidate) throws IOException {
        if (libraryFolder == null || candidate == null) {
            throw new IOException("No Ice library file was selected.");
        }
        File root = libraryFolder.getCanonicalFile();
        File target = candidate.getCanonicalFile();
        if (!root.isDirectory() || !root.equals(target.getParentFile())
                || !Files.isRegularFile(target.toPath(), LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("That file is not inside this Ice library section.");
        }
        if (!Files.deleteIfExists(target.toPath())) {
            throw new IOException("The file no longer exists in this Ice library section.");
        }
    }
}
