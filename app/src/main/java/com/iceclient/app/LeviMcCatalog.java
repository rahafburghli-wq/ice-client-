package com.iceclient.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/** Reads LeviMC's public v4 catalogue for the Ice-owned native LeviMC screen. */
public final class LeviMcCatalog {
    public static final String INDEX_URL = "https://levimc.org/api/v4/mods/index.json";
    private static final String CACHE_NAME = "levimc-mod-index-v4.json";
    private static final int MAX_INDEX_BYTES = 6 * 1024 * 1024;
    private LeviMcCatalog() {}

    public static final class Entry {
        public final String id, name, description, owner, logo, projectUrl, detailUrl, license, updated;
        public final long stars, downloads;
        public final List<String> platforms, sides, gameVersions, tags, dependencies;

        Entry(String id, String name, String description, String owner, String logo,
              String projectUrl, String detailUrl, String license, String updated,
              long stars, long downloads, List<String> platforms, List<String> sides,
              List<String> gameVersions, List<String> tags, List<String> dependencies) {
            this.id=id; this.name=name; this.description=description; this.owner=owner;
            this.logo=logo; this.projectUrl=projectUrl; this.detailUrl=detailUrl;
            this.license=license; this.updated=updated; this.stars=stars; this.downloads=downloads;
            this.platforms=Collections.unmodifiableList(platforms);
            this.sides=Collections.unmodifiableList(sides);
            this.gameVersions=Collections.unmodifiableList(gameVersions);
            this.tags=Collections.unmodifiableList(tags);
            this.dependencies=Collections.unmodifiableList(dependencies);
        }

        public boolean androidArm64() { return platforms.contains("android-arm64"); }
        public boolean clientSide() { return sides.contains("client"); }
        public String platformLabel() { return platforms.isEmpty() ? "Not declared" : join(platforms); }
        public String sideLabel() { return sides.isEmpty() ? "Not declared" : join(sides); }
    }

    public static final class LoadResult {
        public final List<Entry> entries;
        public final boolean fromCache;
        public final String notice;
        LoadResult(List<Entry> entries, boolean fromCache, String notice) {
            this.entries = Collections.unmodifiableList(entries);
            this.fromCache = fromCache;
            this.notice = notice == null ? "" : notice;
        }
    }

    public static LoadResult load(File appFilesDir) throws IOException {
        if (appFilesDir == null) throw new IOException("Ice private storage is unavailable.");
        File cache = new File(appFilesDir, CACHE_NAME);
        IOException networkFailure;
        try {
            String json = fetchIndex();
            List<Entry> entries = parse(json);
            writeCache(cache, json);
            return new LoadResult(entries, false, "");
        } catch (IOException error) {
            networkFailure = error;
        }
        if (cache.isFile()) {
            try {
                String json = readLimited(new FileInputStream(cache), MAX_INDEX_BYTES);
                return new LoadResult(parse(json), true, networkFailure.getMessage());
            } catch (IOException ignored) {
                // A corrupt or obsolete cache is not treated as a valid catalogue.
            }
        }
        throw networkFailure;
    }

    private static String fetchIndex() throws IOException {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(INDEX_URL).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(12000);
            connection.setReadTimeout(18000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", "IceClient-Android/0.9.13");
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) throw new IOException("LeviMC returned HTTP " + status + ".");
            try (InputStream input = connection.getInputStream()) {
                return readLimited(input, MAX_INDEX_BYTES);
            }
        } catch (IOException error) {
            throw new IOException("Could not reach LeviMC: " + error.getMessage(), error);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    public static List<Entry> parse(String raw) throws IOException {
        try {
            JSONObject root = new JSONObject(raw);
            JSONArray mods = root.optJSONArray("mods");
            if (mods == null) throw new IOException("LeviMC response did not contain a mods list.");
            List<Entry> result = new ArrayList<>();
            for (int i=0; i<mods.length(); i++) {
                JSONObject object = mods.optJSONObject(i);
                if (object == null) continue;
                String id = object.optString("id", "").trim();
                String name = object.optString("name", "").trim();
                if (id.isEmpty() || name.isEmpty()) continue;
                result.add(new Entry(
                        id, name,
                        object.optString("description", ""),
                        object.optString("owner", "Unknown"),
                        object.optString("logo", ""),
                        object.optString("url", ""),
                        object.optString("json", ""),
                        object.optString("license", ""),
                        object.optString("updated", ""),
                        object.optLong("stars", 0L),
                        object.optLong("downloads", 0L),
                        strings(object.optJSONArray("platform")),
                        strings(object.optJSONArray("side")),
                        strings(object.optJSONArray("gameVersions")),
                        strings(object.optJSONArray("tags")),
                        keys(object.optJSONObject("deps"))
                ));
            }
            if (mods.length() > 0 && result.isEmpty()) throw new IOException("LeviMC returned no readable projects.");
            return result;
        } catch (JSONException error) {
            throw new IOException("LeviMC returned invalid catalogue JSON.", error);
        } catch (RuntimeException error) {
            throw new IOException("LeviMC returned invalid catalogue JSON.", error);
        }
    }

    public static boolean matches(Entry entry, String query, boolean androidOnly) {
        if (androidOnly && (!entry.androidArm64() || !entry.clientSide())) return false;
        String normalized = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) return true;
        StringBuilder haystack = new StringBuilder(entry.name).append(' ')
                .append(entry.id).append(' ').append(entry.description).append(' ')
                .append(entry.owner).append(' ').append(entry.platformLabel()).append(' ')
                .append(entry.sideLabel()).append(' ').append(join(entry.tags)).append(' ')
                .append(join(entry.gameVersions));
        for (String token : normalized.split("\\s+")) {
            if (token.isEmpty()) continue;
            if (!haystack.toString().toLowerCase(Locale.ROOT).contains(token)) return false;
        }
        return true;
    }

    public static void sort(List<Entry> entries, boolean popularity) {
        if (popularity) {
            entries.sort(Comparator.comparingLong((Entry e) -> e.downloads).reversed()
                    .thenComparing(Comparator.comparingLong((Entry e) -> e.stars).reversed())
                    .thenComparing(e -> e.name, String.CASE_INSENSITIVE_ORDER));
        } else {
            entries.sort(Comparator.comparing((Entry e) -> e.updated).reversed()
                    .thenComparing(Comparator.comparingLong((Entry e) -> e.downloads).reversed()));
        }
    }

    private static List<String> strings(JSONArray array) {
        List<String> result = new ArrayList<>();
        if (array == null) return result;
        for (int i=0;i<array.length();i++) {
            String value = array.optString(i, "").trim();
            if (!value.isEmpty()) result.add(value);
        }
        return result;
    }

    private static List<String> keys(JSONObject object) {
        List<String> result = new ArrayList<>();
        if (object == null) return result;
        Iterator<String> iterator = object.keys();
        while (iterator.hasNext()) result.add(iterator.next());
        return result;
    }

    private static String readLimited(InputStream input, int limit) throws IOException {
        try (InputStream in=input; ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int total=0, count;
            while ((count=in.read(buffer))!=-1) {
                total += count;
                if (total > limit) throw new IOException("LeviMC catalogue is larger than the supported 6 MB limit.");
                out.write(buffer,0,count);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static void writeCache(File target, String json) throws IOException {
        File parent = target.getParentFile();
        if (parent == null || (!parent.isDirectory() && !parent.mkdirs())) {
            throw new IOException("Could not create the LeviMC cache folder.");
        }
        File temporary = File.createTempFile("levimc-index-", ".tmp", parent);
        try {
            try (FileOutputStream output = new FileOutputStream(temporary)) {
                output.write(json.getBytes(StandardCharsets.UTF_8));
                output.getFD().sync();
            }
            try {
                Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            if (temporary.exists()) temporary.delete();
        }
    }

    private static String join(List<String> values) {
        StringBuilder result = new StringBuilder();
        for (String value : values) {
            if (result.length() > 0) result.append(", ");
            result.append(value);
        }
        return result.toString();
    }
}
