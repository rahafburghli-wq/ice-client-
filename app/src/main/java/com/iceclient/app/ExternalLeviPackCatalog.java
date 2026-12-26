package com.iceclient.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Safely inspects Android LeviLauncher .levipack archives. It reads metadata
 * and config schemas only; it never extracts or executes a native library.
 */
public final class ExternalLeviPackCatalog {
    public static final String MANIFEST_FORMAT = "ice.external-pack/v1";
    private static final int MAX_ENTRIES = 20000;
    private static final int MAX_MANIFEST_BYTES = 1024 * 1024;
    private static final int MAX_MODULES = 100;
    private static final int MAX_SETTINGS = 40;

    private ExternalLeviPackCatalog() {}

    public static final class Setting {
        public final String id;
        public final String name;
        public final String description;
        public final String type;
        public final int min;
        public final int max;
        public final int defaultValue;
        public final boolean defaultChecked;
        public final String defaultText;
        public final List<String> options;

        Setting(String id, String name, String description, String type, int min, int max,
                int defaultValue, boolean defaultChecked, String defaultText, List<String> options) {
            this.id = id;
            this.name = name;
            this.description = description;
            this.type = type;
            this.min = min;
            this.max = max;
            this.defaultValue = defaultValue;
            this.defaultChecked = defaultChecked;
            this.defaultText = defaultText;
            this.options = Collections.unmodifiableList(options);
        }
    }

    public static final class Module {
        public final String id;
        public final String name;
        public final String category;
        public final String description;
        public final List<Setting> settings;

        Module(String id, String name, String category, String description, List<Setting> settings) {
            this.id = id;
            this.name = name;
            this.category = category;
            this.description = description;
            this.settings = Collections.unmodifiableList(settings);
        }
    }

    public static final class Pack {
        public final String fileName;
        public final String name;
        public final String description;
        public final boolean hasIceManifest;
        public final String status;
        public final List<Module> modules;

        Pack(String fileName, String name, String description, boolean hasIceManifest,
             String status, List<Module> modules) {
            this.fileName = fileName;
            this.name = name;
            this.description = description;
            this.hasIceManifest = hasIceManifest;
            this.status = status;
            this.modules = Collections.unmodifiableList(modules);
        }
    }

    public static Pack inspect(File file) throws IOException {
        if (file == null || !file.isFile()) throw new IOException("LeviPack file is missing.");
        List<Module> modules = new ArrayList<>();
        String packName = stripExtension(file.getName());
        String packDescription = "";
        boolean recognized = false;
        int entryCount = 0;

        try (ZipFile zip = new ZipFile(file)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (++entryCount > MAX_ENTRIES) throw new IOException("LeviPack contains too many archive entries.");
                if (entry.isDirectory()) continue;
                String path = normalizePath(entry.getName());
                if (!isSafeArchivePath(path)) continue;
                String leaf = path.substring(path.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);

                if ("ice-manifest.json".equals(leaf)) {
                    JSONObject root = readJson(zip, entry);
                    if (root != null) {
                        JSONObject ice = root.optJSONObject("ice");
                        JSONArray declared = ice == null ? null : ice.optJSONArray("modules");
                        if (declared == null) declared = root.optJSONArray("iceModules");
                        if (declared == null) declared = root.optJSONArray("externalModules");
                        String format = root.optString("format", root.optString("schema", ""));
                        if (declared == null && (MANIFEST_FORMAT.equals(format)
                                || format.toLowerCase(Locale.ROOT).startsWith("ice-levipack"))) {
                            declared = root.optJSONArray("modules");
                        }
                        if (declared != null) {
                            recognized = true;
                            modules.addAll(parseDeclaredModules(declared));
                            packName = root.optString("name", packName);
                            packDescription = root.optString("description", "");
                        }
                    }
                    continue;
                }

                if (!"manifest.json".equals(leaf)) continue;
                JSONObject manifest = readJson(zip, entry);
                if (manifest == null || !isLeviAndroidModManifest(manifest)) continue;

                recognized = true;
                String folder = parentPath(path);
                String modId = folder.isEmpty() ? stripExtension(file.getName()) : lastSegment(folder);
                String name = manifest.optString("name", modId).trim();
                if (name.isEmpty()) name = modId;
                String author = manifest.optString("author", "").trim();
                String version = manifest.optString("version", "").trim();
                String type = manifest.optString("type", "").trim();
                String entryLibrary = manifest.optString("entry", "").trim();
                StringBuilder details = new StringBuilder();
                if (!author.isEmpty()) details.append("By ").append(author).append(" · ");
                if (!version.isEmpty()) details.append("v").append(version).append(" · ");
                details.append("Loader: ").append(type.isEmpty() ? "unspecified" : type);
                JSONArray versions = manifest.optJSONArray("minecraft_versions");
                if (versions != null && versions.length() > 0) {
                    details.append("\nMinecraft versions: ");
                    for (int i = 0; i < versions.length(); i++) {
                        if (i > 0) details.append(", ");
                        details.append(versions.optString(i, "?"));
                    }
                }

                boolean libraryFound = false;
                if (!entryLibrary.isEmpty()) {
                    String libraryPath = normalizePath(folder.isEmpty()
                            ? entryLibrary : folder + "/" + entryLibrary);
                    libraryFound = zip.getEntry(libraryPath) != null;
                }
                if (!"preload-native".equals(type)) {
                    details.append("\nUnsupported Android loader type for Ice: ").append(type);
                } else if (!libraryFound) {
                    details.append("\nNative entry file is missing from the archive.");
                } else {
                    details.append("\nNative library detected; not loaded by Ice.");
                }

                JSONObject schema = readJson(zip, zip.getEntry(folder.isEmpty()
                        ? "config/config.schema.json" : folder + "/config/config.schema.json"));
                JSONObject config = readJson(zip, zip.getEntry(folder.isEmpty()
                        ? "config/config.json" : folder + "/config/config.json"));
                List<Setting> settings = parseConfigSchema(schema, config);
                modules.add(new Module(safeId(modId), name,
                        "External · " + (type.isEmpty() ? "Unknown loader" : type),
                        details.toString(), settings));
                if (modules.size() >= MAX_MODULES) break;
            }
        } catch (IOException error) {
            throw error;
        } catch (RuntimeException error) {
            throw new IOException("Could not inspect the LeviPack archive.", error);
        }

        String status;
        if (!recognized) {
            status = "UNSUPPORTED FORMAT · NO RECOGNIZED MOD MANIFEST";
            packDescription = "No Android mod manifest was found. This may be a resource/behavior pack, a package for another loader, or an unsupported LeviPack layout.";
        } else if (modules.isEmpty()) {
            status = "MANIFEST FOUND · NO MODULES DECLARED";
        } else {
            status = modules.size() + " MOD(S) DETECTED · ICE RUNTIME NOT CONNECTED";
        }
        return new Pack(file.getName(), packName, packDescription, recognized, status, modules);
    }

    private static boolean isLeviAndroidModManifest(JSONObject manifest) {
        String type = manifest.optString("type", "");
        return manifest.has("entry") && manifest.has("name") && manifest.has("version")
                && ("preload-native".equals(type) || manifest.has("minecraft_versions"));
    }

    private static List<Module> parseDeclaredModules(JSONArray array) {
        List<Module> modules = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (array == null) return modules;
        for (int i = 0; i < array.length() && modules.size() < MAX_MODULES; i++) {
            JSONObject object = array.optJSONObject(i);
            if (object == null) continue;
            String id = safeId(object.optString("id", "module-" + (i + 1)));
            if (id.isEmpty() || !seen.add(id)) continue;
            String name = object.optString("name", object.optString("title", id)).trim();
            if (name.isEmpty()) name = id;
            String category = object.optString("category", "External").trim();
            if (category.isEmpty()) category = "External";
            String description = object.optString("description", "").trim();
            modules.add(new Module(id, name, category, description,
                    parseDeclaredSettings(object.optJSONArray("settings"))));
        }
        return modules;
    }

    private static List<Setting> parseDeclaredSettings(JSONArray array) {
        List<Setting> settings = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (array == null) return settings;
        for (int i = 0; i < array.length() && settings.size() < MAX_SETTINGS; i++) {
            JSONObject object = array.optJSONObject(i);
            if (object == null) continue;
            String id = safeId(object.optString("id", "setting-" + (i + 1)));
            if (id.isEmpty() || !seen.add(id)) continue;
            String name = object.optString("name", object.optString("label", id)).trim();
            if (name.isEmpty()) name = id;
            String type = object.optString("type", "slider").toLowerCase(Locale.ROOT);
            if (!"toggle".equals(type) && !"select".equals(type) && !"text".equals(type)) type = "slider";
            int min = clamp(object.optInt("min", 0), -10000, 10000);
            int max = clamp(object.optInt("max", 100), min + 1, min + 10000);
            int value = clamp(object.optInt("default", min), min, max);
            List<String> options = readOptions(object.optJSONArray("options"));
            if ("select".equals(type) && options.isEmpty()) type = "slider";
            settings.add(new Setting(id, name, object.optString("description", ""), type,
                    min, max, value, object.optBoolean("default", false),
                    object.optString("default", ""), options));
        }
        return settings;
    }

    /** Reads LeviLauncher Preloader config/config.schema.json properties. */
    private static List<Setting> parseConfigSchema(JSONObject schema, JSONObject config) {
        List<Setting> settings = new ArrayList<>();
        if (schema == null) return settings;
        JSONObject properties = schema.optJSONObject("properties");
        if (properties == null) return settings;
        java.util.Iterator<String> keys = properties.keys();
        Set<String> seen = new HashSet<>();
        while (keys.hasNext() && settings.size() < MAX_SETTINGS) {
            String key = keys.next();
            JSONObject property = properties.optJSONObject(key);
            if (property == null || property.optBoolean("readOnly", false)) continue;
            String id = safeId(key);
            if (id.isEmpty() || !seen.add(id)) continue;
            String name = property.optString("title", key).trim();
            if (name.isEmpty()) name = key;
            String description = property.optString("description", "").trim();
            String type = property.optString("type", "string").toLowerCase(Locale.ROOT);
            Object configured = config == null ? null : config.opt(key);
            Object schemaDefault = property.opt("default");
            Object value = configured == null || configured == JSONObject.NULL ? schemaDefault : configured;
            JSONArray enumValues = property.optJSONArray("enum");
            if (enumValues != null && enumValues.length() > 0) {
                List<String> options = readOptions(enumValues);
                String selected = value == null ? options.get(0) : String.valueOf(value);
                if (!options.contains(selected)) selected = options.get(0);
                settings.add(new Setting(id, name, description, "select", 0, 0, 0,
                        false, selected, options));
            } else if ("boolean".equals(type)) {
                boolean checked = value instanceof Boolean
                        ? (Boolean) value : property.optBoolean("default", false);
                settings.add(new Setting(id, name, description, "toggle", 0, 1, 0,
                        checked, "", new ArrayList<>()));
            } else if ("integer".equals(type) || "number".equals(type)) {
                int min = clamp(property.optInt("minimum", 0), -10000, 10000);
                int max = clamp(property.optInt("maximum", 100), min + 1, min + 10000);
                int defaultValue = value instanceof Number ? ((Number) value).intValue()
                        : property.optInt("default", min);
                defaultValue = clamp(defaultValue, min, max);
                settings.add(new Setting(id, name, description, "slider", min, max,
                        defaultValue, false, "", new ArrayList<>()));
            } else if ("string".equals(type)) {
                String text = value == null ? property.optString("default", "") : String.valueOf(value);
                settings.add(new Setting(id, name, description, "text", 0, 0, 0,
                        false, text, new ArrayList<>()));
            }
        }
        return settings;
    }

    private static List<String> readOptions(JSONArray array) {
        List<String> options = new ArrayList<>();
        if (array == null) return options;
        for (int i = 0; i < array.length() && options.size() < 20; i++) {
            Object value = array.opt(i);
            if (value == null || value == JSONObject.NULL) continue;
            String option = String.valueOf(value).trim();
            if (!option.isEmpty()) options.add(option);
        }
        return options;
    }

    private static JSONObject readJson(ZipFile zip, ZipEntry entry) throws IOException {
        if (zip == null || entry == null || entry.isDirectory()) return null;
        if (entry.getSize() > MAX_MANIFEST_BYTES) return null;
        try (InputStream input = zip.getInputStream(entry)) {
            byte[] bytes = readLimited(input, MAX_MANIFEST_BYTES);
            return new JSONObject(new String(bytes, StandardCharsets.UTF_8));
        } catch (org.json.JSONException invalid) {
            return null;
        }
    }

    private static byte[] readLimited(InputStream input, int limit) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int total = 0;
        int count;
        while ((count = input.read(buffer)) != -1) {
            total += count;
            if (total > limit) throw new IOException("LeviPack metadata file is too large.");
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }

    private static String normalizePath(String value) {
        return value == null ? "" : value.replace((char) 92, '/');
    }

    private static boolean isSafeArchivePath(String path) {
        return path != null && !path.isEmpty() && !path.startsWith("/")
                && !path.contains("../") && !path.equals("..") && !path.contains(":");
    }

    private static String parentPath(String value) {
        int slash = value.lastIndexOf('/');
        return slash < 0 ? "" : value.substring(0, slash);
    }

    private static String lastSegment(String value) {
        int slash = value.lastIndexOf('/');
        return slash < 0 ? value : value.substring(slash + 1);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static String safeId(String value) {
        if (value == null) return "";
        StringBuilder clean = new StringBuilder();
        for (int i = 0; i < value.length() && clean.length() < 80; i++) {
            char c = value.charAt(i);
            if (Character.isLetterOrDigit(c) || c == '-' || c == '_' || c == '.') clean.append(c);
        }
        return clean.toString().toLowerCase(Locale.ROOT);
    }

    private static String stripExtension(String value) {
        if (value == null) return "Imported LeviPack";
        int dot = value.lastIndexOf('.');
        return dot > 0 ? value.substring(0, dot) : value;
    }
}
