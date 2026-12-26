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
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Reads optional Ice module metadata from an imported LeviPack without extracting
 * or executing its contents. Only the documented Ice manifest schema is treated
 * as module metadata; ordinary Minecraft manifest "modules" are not plugins.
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
        public final String type;
        public final int min;
        public final int max;
        public final int defaultValue;
        public final boolean defaultChecked;
        public final List<String> options;

        Setting(String id, String name, String type, int min, int max,
                int defaultValue, boolean defaultChecked, List<String> options) {
            this.id = id;
            this.name = name;
            this.type = type;
            this.min = min;
            this.max = max;
            this.defaultValue = defaultValue;
            this.defaultChecked = defaultChecked;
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
        byte[] iceManifest = null;
        byte[] genericManifest = null;
        int entryCount = 0;

        try (ZipFile zip = new ZipFile(file)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (++entryCount > MAX_ENTRIES) throw new IOException("LeviPack contains too many archive entries.");
                if (entry.isDirectory()) continue;
                String path = entry.getName().replace((char) 92, '/');
                String leaf = path.substring(path.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
                if (!"ice-manifest.json".equals(leaf) && !"manifest.json".equals(leaf)) continue;
                long size = entry.getSize();
                if (size > MAX_MANIFEST_BYTES) continue;
                byte[] bytes;
                try (InputStream input = zip.getInputStream(entry)) {
                    bytes = readLimited(input, MAX_MANIFEST_BYTES);
                }
                if ("ice-manifest.json".equals(leaf)) {
                    iceManifest = bytes;
                    break;
                }
                if (genericManifest == null) genericManifest = bytes;
            }
        } catch (IOException error) {
            throw error;
        } catch (RuntimeException error) {
            throw new IOException("Could not inspect the LeviPack archive.", error);
        }

        byte[] selected = iceManifest != null ? iceManifest : genericManifest;
        if (selected == null) {
            return new Pack(file.getName(), stripExtension(file.getName()),
                    "No Ice module manifest was found in this bundle.", false,
                    "UNSUPPORTED FORMAT · NO ICE MANIFEST", new ArrayList<>());
        }

        try {
            JSONObject root = new JSONObject(new String(selected, StandardCharsets.UTF_8));
            JSONObject ice = root.optJSONObject("ice");
            String format = root.optString("format", root.optString("schema", ""));
            JSONArray moduleArray = null;
            boolean recognized = iceManifest != null
                    || MANIFEST_FORMAT.equals(format)
                    || format.toLowerCase(Locale.ROOT).startsWith("ice-levipack");
            if (ice != null) {
                moduleArray = ice.optJSONArray("modules");
                recognized = true;
            }
            if (moduleArray == null) moduleArray = root.optJSONArray("iceModules");
            if (moduleArray == null) moduleArray = root.optJSONArray("externalModules");
            if (moduleArray != null) recognized = true;
            if (moduleArray == null && recognized) moduleArray = root.optJSONArray("modules");

            String name = root.optString("name", stripExtension(file.getName())).trim();
            if (name.isEmpty()) name = stripExtension(file.getName());
            String description = root.optString("description", "").trim();
            List<Module> modules = parseModules(moduleArray);
            String status;
            if (!recognized) status = "UNSUPPORTED FORMAT · NO ICE MODULE METADATA";
            else if (modules.isEmpty()) status = "ICE MANIFEST FOUND · NO MODULES DECLARED";
            else status = modules.size() + " MODULES DETECTED · GAME RUNTIME NOT CONNECTED";
            return new Pack(file.getName(), name, description, recognized, status, modules);
        } catch (Exception error) {
            return new Pack(file.getName(), stripExtension(file.getName()),
                    "The bundle contains a manifest, but Ice could not read its module metadata.",
                    false, "UNSUPPORTED MANIFEST · CHECK FORMAT", new ArrayList<>());
        }
    }

    private static List<Module> parseModules(JSONArray array) {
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
                    parseSettings(object.optJSONArray("settings"))));
        }
        return modules;
    }

    private static List<Setting> parseSettings(JSONArray array) {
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
            if (!"toggle".equals(type) && !"select".equals(type)) type = "slider";
            int min = object.optInt("min", 0);
            int max = object.optInt("max", 100);
            if (max <= min) max = min + 1;
            max = Math.min(max, min + 10000);
            int value = Math.max(min, Math.min(max, object.optInt("default", min)));
            List<String> options = new ArrayList<>();
            JSONArray optionArray = object.optJSONArray("options");
            if (optionArray != null) {
                for (int j = 0; j < optionArray.length() && options.size() < 20; j++) {
                    String option = optionArray.optString(j, "").trim();
                    if (!option.isEmpty()) options.add(option);
                }
            }
            if ("select".equals(type) && options.isEmpty()) type = "slider";
            settings.add(new Setting(id, name, type, min, max, value,
                    object.optBoolean("default", false), options));
        }
        return settings;
    }

    private static byte[] readLimited(InputStream input, int limit) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int total = 0;
        int count;
        while ((count = input.read(buffer)) != -1) {
            total += count;
            if (total > limit) throw new IOException("LeviPack manifest is too large.");
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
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
