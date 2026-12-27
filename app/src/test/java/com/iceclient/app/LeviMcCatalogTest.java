package com.iceclient.app;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public class LeviMcCatalogTest {
    private String sample() throws Exception {
        JSONObject android = new JSONObject()
                .put("id","github.com/example/AndroidMod")
                .put("name","Android Mod")
                .put("description","A client-side performance helper")
                .put("owner","ExampleDev")
                .put("platform",new JSONArray().put("android-arm64"))
                .put("side",new JSONArray().put("client"))
                .put("gameVersions",new JSONArray().put("1.26.70"))
                .put("tags",new JSONArray().put("performance").put("utility"))
                .put("stars",12).put("downloads",450)
                .put("updated","2026-12-20T00:00:00Z")
                .put("license","MIT");
        JSONObject server = new JSONObject()
                .put("id","github.com/example/ServerOnly")
                .put("name","Server Only")
                .put("platform",new JSONArray().put("win-x64"))
                .put("side",new JSONArray().put("server"))
                .put("stars",2).put("downloads",20);
        return new JSONObject().put("mods",new JSONArray().put(android).put(server)).toString();
    }

    @Test public void parsesCatalogAndPlatformMetadata() throws Exception {
        List<LeviMcCatalog.Entry> entries = LeviMcCatalog.parse(sample());
        assertEquals(2, entries.size());
        assertTrue(entries.get(0).androidArm64());
        assertTrue(entries.get(0).clientSide());
        assertEquals("ExampleDev", entries.get(0).owner);
        assertEquals(450, entries.get(0).downloads);
    }

    @Test public void defaultFilterKeepsAndroidClientBuildsOnly() throws Exception {
        List<LeviMcCatalog.Entry> entries = LeviMcCatalog.parse(sample());
        List<LeviMcCatalog.Entry> visible = new ArrayList<>();
        for (LeviMcCatalog.Entry entry : entries) {
            if (LeviMcCatalog.matches(entry, "", true)) visible.add(entry);
        }
        assertEquals(1, visible.size());
        assertEquals("Android Mod", visible.get(0).name);
    }

    @Test public void searchMatchesNameOwnerTagsAndEveryQueryToken() throws Exception {
        LeviMcCatalog.Entry entry = LeviMcCatalog.parse(sample()).get(0);
        assertTrue(LeviMcCatalog.matches(entry, "example performance", true));
        assertFalse(LeviMcCatalog.matches(entry, "example freecam", true));
    }

    @Test public void downloadableReleaseAssetHasReadableSize() {
        LeviMcCatalog.ReleaseAsset asset = new LeviMcCatalog.ReleaseAsset(
                "Arke-client-android-arm64.mcmod",
                "https://example.invalid/Arke.mcmod",
                "0.2.0",
                14899585L
        );
        assertEquals("14.2 MB", asset.sizeLabel());
        assertEquals("0.2.0", asset.version);
    }

    @Test public void rejectsMissingModsArray() throws Exception {
        try {
            LeviMcCatalog.parse("{\"items\":[]}");
            fail("Expected invalid catalogue response.");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("mods list"));
        }
    }
}
