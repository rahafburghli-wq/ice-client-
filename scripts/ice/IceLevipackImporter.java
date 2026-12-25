package com.iceclient.launcher.mods;

import android.content.ContentResolver;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Enumeration;
import java.util.Locale;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Defensive importer for Android LeviLauncher-compatible .levipack archives.
 *
 * A package must contain exactly one manifest.json, type=preload-native, an
 * Android ARM64 ELF shared-library entry, and optionally minecraft_versions.
 * The import is staged and atomically moved into the selected instance's mods
 * directory only after all validation succeeds.
 */
public final class IceLevipackImporter {
    private static final long MAX_ARCHIVE_BYTES = 160L * 1024L * 1024L;
    private static final long MAX_UNPACKED_BYTES = 320L * 1024L * 1024L;
    private static final long MAX_ENTRY_BYTES = 96L * 1024L * 1024L;
    private static final int MAX_ENTRIES = 2048;
    private static final int MAX_MANIFEST_BYTES = 512 * 1024;
    private static final int BUFFER_SIZE = 16 * 1024;

    private IceLevipackImporter() {}

    public static final class Result {
        public final String id;
        public final String name;
        public final String author;
        public final String version;
        public final File installedDirectory;

        private Result(String id, String name, String author, String version, File installedDirectory) {
            this.id = id;
            this.name = name;
            this.author = author;
            this.version = version;
            this.installedDirectory = installedDirectory;
        }
    }

    public static Result importPackage(ContentResolver resolver, Uri uri, File modsDirectory,
                                       String minecraftVersion, File cacheDirectory) throws IOException {
        if (resolver == null || uri == null || modsDirectory == null || cacheDirectory == null) {
            throw new IOException("Missing import location or selected game instance.");
        }
        File archive = File.createTempFile("ice-levipack-", ".zip", cacheDirectory);
        File staging = null;
        try {
            copyBounded(resolver.openInputStream(uri), archive, MAX_ARCHIVE_BYTES);
            if (!modsDirectory.exists() && !modsDirectory.mkdirs()) {
                throw new IOException("Could not create the selected instance's mods directory.");
            }
            if (!modsDirectory.isDirectory()) throw new IOException("The selected mods path is not a directory.");

            try (ZipFile zip = new ZipFile(archive)) {
                PackageRoot packageRoot = inspect(zip, minecraftVersion);
                String id = packageRoot.id;
                File destination = new File(modsDirectory, id);
                if (destination.exists()) {
                    throw new IOException("A mod named '" + id + "' is already installed. Remove it before replacing it.");
                }

                staging = new File(modsDirectory, ".ice-import-" + UUID.randomUUID());
                if (!staging.mkdir()) throw new IOException("Could not create a temporary install directory.");

                long total = 0;
                int count = 0;
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    if (++count > MAX_ENTRIES) throw new IOException("The package contains too many files.");
                    String rawName = entry.getName();
                    validateArchivePath(rawName);
                    if (!rawName.startsWith(packageRoot.prefix)) continue;

                    String relative = rawName.substring(packageRoot.prefix.length());
                    if (relative.isEmpty()) continue;
                    validateArchivePath(relative);
                    File output = new File(staging, relative);
                    ensureInside(staging, output);
                    if (entry.isDirectory()) {
                        if (!output.exists() && !output.mkdirs()) throw new IOException("Could not create package folder.");
                        continue;
                    }

                    File parent = output.getParentFile();
                    if (parent != null && !parent.exists() && !parent.mkdirs()) {
                        throw new IOException("Could not create package folder.");
                    }
                    long written = copyZipEntryBounded(zip, entry, output, MAX_ENTRY_BYTES);
                    total += written;
                    if (total > MAX_UNPACKED_BYTES) throw new IOException("The unpacked package is too large.");
                }

                File nativeEntry = new File(staging, packageRoot.entry);
                ensureInside(staging, nativeEntry);
                if (!nativeEntry.isFile() || !isArm64Elf(nativeEntry)) {
                    throw new IOException("The package entry is not a valid Android ARM64 native library.");
                }
                File stagedManifest = new File(staging, "manifest.json");
                if (!stagedManifest.isFile()) {
                    throw new IOException("The package manifest was not installed at the mod root.");
                }

                try {
                    Files.move(staging.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE);
                } catch (IOException atomicFailure) {
                    if (destination.exists()) throw new IOException("The mod destination appeared during import.", atomicFailure);
                    Files.move(staging.toPath(), destination.toPath());
                }
                staging = null;
                return new Result(id, packageRoot.name, packageRoot.author,
                        packageRoot.version, destination);
            }
        } finally {
            deleteRecursively(staging);
            if (archive.exists() && !archive.delete()) archive.deleteOnExit();
        }
    }

    private static final class PackageRoot {
        String prefix;
        String id;
        String entry;
        String name;
        String author;
        String version;
    }

    private static PackageRoot inspect(ZipFile zip, String currentVersion) throws IOException {
        ZipEntry manifestEntry = null;
        String manifestPath = null;
        Enumeration<? extends ZipEntry> entries = zip.entries();
        int count = 0;
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            if (++count > MAX_ENTRIES) throw new IOException("The package contains too many files.");
            validateArchivePath(entry.getName());
            if (!entry.isDirectory() && ("manifest.json".equals(entry.getName()) || entry.getName().endsWith("/manifest.json"))) {
                if (manifestEntry != null) throw new IOException("The package must contain exactly one manifest.json.");
                manifestEntry = entry;
                manifestPath = entry.getName();
            }
        }
        if (manifestEntry == null) throw new IOException("No manifest.json was found in the .levipack.");

        byte[] manifestBytes;
        try (InputStream in = zip.getInputStream(manifestEntry)) {
            manifestBytes = readBounded(in, MAX_MANIFEST_BYTES);
        }

        try {
            JSONObject json = new JSONObject(new String(manifestBytes, java.nio.charset.StandardCharsets.UTF_8));
            String type = json.optString("type", "");
            String entry = json.optString("entry", "");
            String name = json.optString("name", "").trim();
            String author = json.optString("author", "Unknown").trim();
            String version = json.optString("version", "").trim();
            if (!"preload-native".equals(type)) {
                throw new IOException("This is not an Android preload-native mod package.");
            }
            if (name.isEmpty() || version.isEmpty()) {
                throw new IOException("The mod manifest must include a name and version.");
            }
            validateArchivePath(entry);
            if (!entry.toLowerCase(Locale.ROOT).endsWith(".so")) {
                throw new IOException("The manifest entry must point to an Android .so library.");
            }

            Object versionValue = json.opt("minecraft_versions");
            if (versionValue instanceof JSONArray && ((JSONArray) versionValue).length() > 0
                    && !supportsVersion((JSONArray) versionValue, currentVersion)) {
                throw new IOException("This mod does not declare compatibility with Minecraft " + currentVersion + ".");
            }
            if (versionValue instanceof String && !((String) versionValue).trim().isEmpty()
                    && !supportsVersion((String) versionValue, currentVersion)) {
                throw new IOException("This mod does not declare compatibility with Minecraft " + currentVersion + ".");
            }

            PackageRoot result = new PackageRoot();
            int slash = manifestPath.lastIndexOf('/');
            result.prefix = slash < 0 ? "" : manifestPath.substring(0, slash + 1);
            String folderName = slash < 0 ? name.replaceAll("[^A-Za-z0-9._-]", "_") : manifestPath.substring(0, slash);
            int lastSlash = folderName.lastIndexOf('/');
            if (lastSlash >= 0) folderName = folderName.substring(lastSlash + 1);
            result.id = sanitizeId(folderName);
            result.entry = entry;
            result.name = name;
            result.author = author.isEmpty() ? "Unknown" : author;
            result.version = version;
            return result;
        } catch (org.json.JSONException e) {
            throw new IOException("The .levipack manifest is invalid JSON.", e);
        }
    }

    private static boolean supportsVersion(String declared, String current) {
        if (declared == null || current == null) return false;
        String pattern = declared.trim();
        String game = current.trim();
        if (pattern.isEmpty() || game.isEmpty()) return false;
        if ("*".equals(pattern)) return true;
        if (pattern.startsWith(">=")) {
            String minimum = pattern.substring(2).trim();
            return !minimum.isEmpty() && compareVersions(game, minimum) >= 0;
        }
        if (pattern.indexOf('*') < 0 && pattern.indexOf('X') < 0 && pattern.indexOf('x') < 0) {
            return game.equals(pattern);
        }
        StringBuilder expression = new StringBuilder("^");
        for (int i = 0; i < pattern.length(); i++) {
            char value = pattern.charAt(i);
            if (value == '*') {
                expression.append(".*");
            } else if (value == 'X' || value == 'x') {
                boolean wholeComponent = (i == 0 || pattern.charAt(i - 1) == '.')
                        && (i == pattern.length() - 1 || pattern.charAt(i + 1) == '.');
                expression.append(wholeComponent ? "\\d+" : "\\d");
            } else {
                expression.append(java.util.regex.Pattern.quote(String.valueOf(value)));
            }
        }
        return game.matches(expression.append('$').toString());
    }

    private static int compareVersions(String left, String right) {
        String[] leftParts = left.split("\\.", -1);
        String[] rightParts = right.split("\\.", -1);
        int count = Math.max(leftParts.length, rightParts.length);
        for (int i = 0; i < count; i++) {
            String a = i < leftParts.length ? leftParts[i] : "0";
            String b = i < rightParts.length ? rightParts[i] : "0";
            if (!a.matches("\\d+") || !b.matches("\\d+")) return Integer.MIN_VALUE;
            try {
                int comparison = Long.compare(Long.parseLong(a), Long.parseLong(b));
                if (comparison != 0) return comparison;
            } catch (NumberFormatException error) {
                return Integer.MIN_VALUE;
            }
        }
        return 0;
    }

    private static boolean supportsVersion(JSONArray ranges, String current) {
        if (current == null || current.trim().isEmpty()) return false;
        String game = current.trim();
        for (int i = 0; i < ranges.length(); i++) {
            String declared = ranges.optString(i, "").trim();
            if (supportsVersion(declared, game)) return true;
        }
        return false;
    }

    private static String sanitizeId(String raw) throws IOException {
        String id = raw == null ? "" : raw.trim();
        if (id.isEmpty() || id.length() > 80 || !id.matches("[A-Za-z0-9._-]+")
                || ".".equals(id) || "..".equals(id)) {
            throw new IOException("The package has an invalid mod folder name.");
        }
        return id;
    }

    private static void validateArchivePath(String path) throws IOException {
        if (path == null || path.isEmpty() || path.startsWith("/") || path.startsWith("\\")
                || path.contains("\\") || path.contains(":")) {
            throw new IOException("The package contains an unsafe file path.");
        }
        String trimmed = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
        if (trimmed.isEmpty()) return;
        for (String segment : trimmed.split("/")) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) {
                throw new IOException("The package contains an unsafe file path.");
            }
        }
    }

    private static void ensureInside(File root, File child) throws IOException {
        String base = root.getCanonicalPath() + File.separator;
        String target = child.getCanonicalPath();
        if (!target.startsWith(base)) throw new IOException("The package attempted to write outside its install folder.");
    }

    private static long copyZipEntryBounded(ZipFile zip, ZipEntry entry, File output, long limit) throws IOException {
        try (InputStream in = zip.getInputStream(entry); FileOutputStream out = new FileOutputStream(output)) {
            byte[] buffer = new byte[BUFFER_SIZE];
            long total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > limit) throw new IOException("A package file exceeds the allowed size.");
                out.write(buffer, 0, read);
            }
            return total;
        }
    }

    private static void copyBounded(InputStream input, File output, long limit) throws IOException {
        if (input == null) throw new IOException("Could not open the selected .levipack.");
        try (InputStream in = input; FileOutputStream out = new FileOutputStream(output)) {
            byte[] buffer = new byte[BUFFER_SIZE];
            long total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > limit) throw new IOException("The .levipack archive is too large.");
                out.write(buffer, 0, read);
            }
        }
    }

    private static byte[] readBounded(InputStream input, int limit) throws IOException {
        try (InputStream in = input; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > limit) throw new IOException("The mod manifest is too large.");
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }

    private static boolean isArm64Elf(File file) throws IOException {
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] header = new byte[20];
            int offset = 0;
            while (offset < header.length) {
                int read = in.read(header, offset, header.length - offset);
                if (read < 0) return false;
                offset += read;
            }
            return header[0] == 0x7f && header[1] == 'E' && header[2] == 'L' && header[3] == 'F'
                    && header[4] == 2 && header[5] == 1
                    && (header[18] & 0xff) == 183 && (header[19] & 0xff) == 0;
        }
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteRecursively(child);
        if (!file.delete()) file.deleteOnExit();
    }
}
).toString());
    }

    private static int compareVersions(String left, String right) {
        String[] leftParts = left.split("\\\\.", -1);
        String[] rightParts = right.split("\\\\.", -1);
        int count = Math.max(leftParts.length, rightParts.length);
        for (int i = 0; i < count; i++) {
            String a = i < leftParts.length ? leftParts[i] : "0";
            String b = i < rightParts.length ? rightParts[i] : "0";
            if (!a.matches("\\d+") || !b.matches("\\d+")) return Integer.MIN_VALUE;
            try {
                int comparison = Long.compare(Long.parseLong(a), Long.parseLong(b));
                if (comparison != 0) return comparison;
            } catch (NumberFormatException error) {
                return Integer.MIN_VALUE;
            }
        }
        return 0;
    }

    private static boolean supportsVersion(JSONArray ranges, String current) {
        if (current == null || current.trim().isEmpty()) return false;
        String game = current.trim();
        for (int i = 0; i < ranges.length(); i++) {
            String declared = ranges.optString(i, "").trim();
            if (supportsVersion(declared, game)) return true;
        }
        return false;
    }

    private static String sanitizeId(String raw) throws IOException {
        String id = raw == null ? "" : raw.trim();
        if (id.isEmpty() || id.length() > 80 || !id.matches("[A-Za-z0-9._-]+")
                || ".".equals(id) || "..".equals(id)) {
            throw new IOException("The package has an invalid mod folder name.");
        }
        return id;
    }

    private static void validateArchivePath(String path) throws IOException {
        if (path == null || path.isEmpty() || path.startsWith("/") || path.startsWith("\\")
                || path.contains("\\") || path.contains(":")) {
            throw new IOException("The package contains an unsafe file path.");
        }
        String trimmed = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
        if (trimmed.isEmpty()) return;
        for (String segment : trimmed.split("/")) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) {
                throw new IOException("The package contains an unsafe file path.");
            }
        }
    }

    private static void ensureInside(File root, File child) throws IOException {
        String base = root.getCanonicalPath() + File.separator;
        String target = child.getCanonicalPath();
        if (!target.startsWith(base)) throw new IOException("The package attempted to write outside its install folder.");
    }

    private static long copyZipEntryBounded(ZipFile zip, ZipEntry entry, File output, long limit) throws IOException {
        try (InputStream in = zip.getInputStream(entry); FileOutputStream out = new FileOutputStream(output)) {
            byte[] buffer = new byte[BUFFER_SIZE];
            long total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > limit) throw new IOException("A package file exceeds the allowed size.");
                out.write(buffer, 0, read);
            }
            return total;
        }
    }

    private static void copyBounded(InputStream input, File output, long limit) throws IOException {
        if (input == null) throw new IOException("Could not open the selected .levipack.");
        try (InputStream in = input; FileOutputStream out = new FileOutputStream(output)) {
            byte[] buffer = new byte[BUFFER_SIZE];
            long total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > limit) throw new IOException("The .levipack archive is too large.");
                out.write(buffer, 0, read);
            }
        }
    }

    private static byte[] readBounded(InputStream input, int limit) throws IOException {
        try (InputStream in = input; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > limit) throw new IOException("The mod manifest is too large.");
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }

    private static boolean isArm64Elf(File file) throws IOException {
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] header = new byte[20];
            int offset = 0;
            while (offset < header.length) {
                int read = in.read(header, offset, header.length - offset);
                if (read < 0) return false;
                offset += read;
            }
            return header[0] == 0x7f && header[1] == 'E' && header[2] == 'L' && header[3] == 'F'
                    && header[4] == 2 && header[5] == 1
                    && (header[18] & 0xff) == 183 && (header[19] & 0xff) == 0;
        }
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteRecursively(child);
        if (!file.delete()) file.deleteOnExit();
    }
}
