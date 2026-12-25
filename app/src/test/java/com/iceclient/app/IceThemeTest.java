package com.iceclient.app;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.HashSet;
import java.util.Set;

public class IceThemeTest {
    @Test
    public void allNineThemesArePresentAndUnique() {
        assertEquals(9, IceTheme.PRESETS.size());
        Set<String> names = new HashSet<>();
        for (IceTheme theme : IceTheme.PRESETS) {
            assertTrue("Duplicate theme: " + theme.name, names.add(theme.name));
        }
        assertTrue(names.contains("Liquid Glass"));
        assertTrue(names.contains("Crimson"));
    }

    @Test
    public void unknownThemeFallsBackToLiquidGlass() {
        assertEquals("Liquid Glass", IceTheme.find("not-a-theme").name);
    }
}
