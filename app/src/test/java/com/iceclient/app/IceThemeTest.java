package com.iceclient.app;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.HashSet;
import java.util.Set;

public class IceThemeTest {
    @Test
    public void allTwentyThemesArePresentAndUnique() {
        assertEquals(20, IceTheme.PRESETS.size());
        Set<String> names = new HashSet<>();
        for (IceTheme theme : IceTheme.PRESETS) {
            assertTrue("Duplicate theme: " + theme.name, names.add(theme.name));
        }
        assertTrue(names.contains("Liquid Glass"));
        assertTrue(names.contains("Crimson"));
        assertTrue(names.contains("Aurora"));
        assertTrue(names.contains("Ender"));
        assertTrue(names.contains("Nether"));
        assertTrue(names.contains("Sakura"));
        assertTrue(names.contains("Abyss"));
        assertTrue(names.contains("Amethyst"));
        assertTrue(names.contains("Desert"));
        assertTrue(names.contains("Cyber"));
        assertTrue(names.contains("Galaxy"));
        assertTrue(names.contains("Void"));
        assertTrue(names.contains("Prism"));
    }

    @Test
    public void unknownThemeFallsBackToLiquidGlass() {
        assertEquals("Liquid Glass", IceTheme.find("not-a-theme").name);
    }
}
