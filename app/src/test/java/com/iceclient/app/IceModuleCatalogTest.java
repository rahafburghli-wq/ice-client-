package com.iceclient.app;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.HashSet;
import java.util.Set;

public class IceModuleCatalogTest {
    @Test
    public void catalogueContainsEveryMajorFeatureGroup() {
        assertTrue(IceModuleCatalog.ALL.size() >= 90);
        assertTrue(IceModuleCatalog.CATEGORIES.contains("Core"));
        assertTrue(IceModuleCatalog.CATEGORIES.contains("HUD"));
        assertTrue(IceModuleCatalog.CATEGORIES.contains("PvP & Controls"));
        assertTrue(IceModuleCatalog.CATEGORIES.contains("Visuals"));
        assertTrue(IceModuleCatalog.CATEGORIES.contains("Performance"));
        assertTrue(IceModuleCatalog.CATEGORIES.contains("Replay & Media"));
        assertTrue(IceModuleCatalog.CATEGORIES.contains("Training & Stats"));
        assertTrue(IceModuleCatalog.CATEGORIES.contains("Utility"));
        assertTrue(IceModuleCatalog.CATEGORIES.contains("Reliability"));
    }

    @Test
    public void moduleIdsAreUniqueAndEveryEntryDeclaresRuntimeRequirement() {
        Set<String> ids = new HashSet<>();
        for (IceModule module : IceModuleCatalog.ALL) {
            assertTrue("Duplicate id " + module.id, ids.add(module.id));
            assertTrue("Unwired module must not appear enabled: " + module.name,
                    module.requiresBedrockRuntime);
        }
    }

    @Test
    public void moduleSearchAndCategoryFiltersWorkTogether() {
        assertFalse(IceModuleCatalog.filter("HUD", "ping").isEmpty());
        assertTrue(IceModuleCatalog.filter("Visuals", "ping").isEmpty());
        assertFalse(IceModuleCatalog.filter("All", "crosshair").isEmpty());
    }
}
