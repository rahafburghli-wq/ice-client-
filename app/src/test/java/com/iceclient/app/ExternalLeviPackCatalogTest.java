package com.iceclient.app;

import org.junit.Test;
import static org.junit.Assert.*;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class ExternalLeviPackCatalogTest {
    private File archive(String entryName, String json) throws Exception {
        File file = File.createTempFile("ice-pack-test", ".levipack");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file))) {
            zip.putNextEntry(new ZipEntry(entryName));
            zip.write(json.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        file.deleteOnExit();
        return file;
    }

    @Test
    public void readsOnlyExplicitIceModuleManifestAndItsSettings() throws Exception {
        String json = "{\\"format\\":\\"ice.external-pack/v1\\",\\"name\\":\\"Sample Pack\\","
                + "\\"description\\":\\"Test bundle\\",\\"modules\\":[{\\"id\\":\\"zoom-addon\\","
                + "\\"name\\":\\"Zoom Add-on\\",\\"description\\":\\"Extra zoom control\\","
                + "\\"settings\\":[{\\"id\\":\\"level\\",\\"name\\":\\"Zoom level\\","
                + "\\"type\\":\\"slider\\",\\"min\\":1,\\"max\\":8,\\"default\\":3},"
                + "{\\"id\\":\\"enabled\\",\\"name\\":\\"Enabled\\",\\"type\\":\\"toggle\\","
                + "\\"default\\":true}]}]}";
        ExternalLeviPackCatalog.Pack pack = ExternalLeviPackCatalog.inspect(
                archive("ice-manifest.json", json));
        assertTrue(pack.hasIceManifest);
        assertEquals("Sample Pack", pack.name);
        assertEquals(1, pack.modules.size());
        assertEquals("Zoom Add-on", pack.modules.get(0).name);
        assertEquals(2, pack.modules.get(0).settings.size());
        assertEquals(3, pack.modules.get(0).settings.get(0).defaultValue);
        assertTrue(pack.modules.get(0).settings.get(1).defaultChecked);
    }

    @Test
    public void doesNotMistakeOrdinaryMinecraftPackModulesForIceModules() throws Exception {
        String json = "{\\"header\\":{\\"name\\":\\"Resource Pack\\"},"
                + "\\"modules\\":[{\\"type\\":\\"resources\\",\\"uuid\\":\\"example\\"}]}";
        ExternalLeviPackCatalog.Pack pack = ExternalLeviPackCatalog.inspect(
                archive("manifest.json", json));
        assertFalse(pack.hasIceManifest);
        assertTrue(pack.modules.isEmpty());
    }
}
