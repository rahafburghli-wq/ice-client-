package com.iceclient.app;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

public class ExternalLeviPackCatalogTest {
    private File createNativePack() throws Exception {
        JSONObject manifest = new JSONObject()
                .put("type", "preload-native")
                .put("name", "My Android Mod")
                .put("author", "Ice Test")
                .put("version", "0.1.0")
                .put("entry", "libmy_mod.so")
                .put("minecraft_versions", new JSONArray().put("1.26.*"));

        JSONObject properties = new JSONObject()
                .put("enabled", new JSONObject()
                        .put("type", "boolean").put("title", "Enabled")
                        .put("description", "Turns the mod on or off.").put("default", true))
                .put("zoom", new JSONObject()
                        .put("type", "integer").put("title", "Zoom level")
                        .put("minimum", 1).put("maximum", 8).put("default", 3))
                .put("message", new JSONObject()
                        .put("type", "string").put("title", "Message")
                        .put("default", "Hello Ice"));
        JSONObject schema = new JSONObject()
                .put("title", "My Mod Config")
                .put("type", "object")
                .put("properties", properties);
        JSONObject config = new JSONObject()
                .put("enabled", true)
                .put("zoom", 3)
                .put("message", "Hello Ice");

        File file = File.createTempFile("ice-native-pack", ".levipack");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file))) {
            put(zip, "my_mod/manifest.json", manifest.toString());
            put(zip, "my_mod/config/config.schema.json", schema.toString());
            put(zip, "my_mod/config/config.json", config.toString());
            zip.putNextEntry(new ZipEntry("my_mod/libmy_mod.so"));
            zip.write(new byte[]{
                    0x7F, 'E', 'L', 'F', 2, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                    0, 0, (byte) 0xB7, 0
            });
            zip.closeEntry();
        }
        file.deleteOnExit();
        return file;
    }

    private File createOrdinaryMinecraftPack() throws Exception {
        JSONObject manifest = new JSONObject()
                .put("format_version", 2)
                .put("header", new JSONObject().put("name", "Resource Pack"))
                .put("modules", new JSONArray().put(
                        new JSONObject().put("type", "resources").put("uuid", "example")));
        File file = File.createTempFile("ice-resource-pack", ".levipack");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file))) {
            put(zip, "resource_pack/manifest.json", manifest.toString());
        }
        file.deleteOnExit();
        return file;
    }

    private void put(ZipOutputStream zip, String path, String text) throws Exception {
        zip.putNextEntry(new ZipEntry(path));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private ExternalLeviPackCatalog.Setting findSetting(
            ExternalLeviPackCatalog.Module module, String id) {
        for (ExternalLeviPackCatalog.Setting setting : module.settings) {
            if (id.equals(setting.id)) return setting;
        }
        return null;
    }

    @Test
    public void readsNativeLeviPackManifestAndConfigSchema() throws Exception {
        ExternalLeviPackCatalog.Pack pack = ExternalLeviPackCatalog.inspect(createNativePack());
        assertTrue(pack.hasIceManifest);
        assertEquals("My Android Mod", pack.modules.get(0).name);
        assertTrue(pack.status.contains("1 MOD"));
        assertTrue(pack.modules.get(0).description.contains("Android ARM64 ELF verified"));
        assertEquals(3, findSetting(pack.modules.get(0), "zoom").defaultValue);
        assertTrue(findSetting(pack.modules.get(0), "enabled").defaultChecked);
        assertEquals("Hello Ice", findSetting(pack.modules.get(0), "message").defaultText);
    }

    @Test
    public void recognizesLipPackageManifestWithoutClaimingInstallation() throws Exception {
        File file = File.createTempFile("ice-lip-package", ".levipack");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file))) {
            put(zip, "lip.toml",
                    "format = 4\\n" +
                    "id = \"github.com/example/android-mod\"\\n" +
                    "version = \"1.2.3\"\\n" +
                    "[info]\\n" +
                    "name = \"Example Android Mod\"\\n" +
                    "description = \"Test package\"\\n" +
                    "side = \"client\"\\n" +
                    "platform = \"android-arm64\"\\n");
        }
        file.deleteOnExit();
        ExternalLeviPackCatalog.Pack pack = ExternalLeviPackCatalog.inspect(file);
        assertEquals("Example Android Mod", pack.name);
        assertTrue(pack.status.contains("LIP PACKAGE DETECTED"));
        assertTrue(pack.description.contains("Android ARM64 variant declared"));
    }

    @Test
    public void doesNotTreatOrdinaryMinecraftManifestAsNativeMod() throws Exception {
        ExternalLeviPackCatalog.Pack pack =
                ExternalLeviPackCatalog.inspect(createOrdinaryMinecraftPack());
        assertFalse(pack.hasIceManifest);
        assertTrue(pack.modules.isEmpty());
    }
}
