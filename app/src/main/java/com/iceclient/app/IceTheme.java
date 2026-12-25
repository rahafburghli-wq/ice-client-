package com.iceclient.app;

import java.util.Arrays;
import java.util.List;

/** Ice-owned design tokens. No upstream launcher resources or theme code are used. */
public final class IceTheme {
    public final String name;
    public final int backgroundTop, backgroundBottom, surface, raisedSurface;
    public final int text, muted, accent, accentSoft, stroke;
    public final boolean glass;

    private IceTheme(String name, String top, String bottom, String surface,
                     String raised, String text, String muted, String accent,
                     String accentSoft, String stroke, boolean glass) {
        this.name = name;
        this.backgroundTop = parseHexColor(top);
        this.backgroundBottom = parseHexColor(bottom);
        this.surface = parseHexColor(surface);
        this.raisedSurface = parseHexColor(raised);
        this.text = parseHexColor(text);
        this.muted = parseHexColor(muted);
        this.accent = parseHexColor(accent);
        this.accentSoft = parseHexColor(accentSoft);
        this.stroke = parseHexColor(stroke);
        this.glass = glass;
    }

    private static IceTheme theme(String name, String top, String bottom, String surface,
                                  String raised, String text, String muted, String accent,
                                  String accentSoft, String stroke) {
        return new IceTheme(name, top, bottom, surface, raised, text, muted,
                accent, accentSoft, stroke, false);
    }

    private static IceTheme glass(String name, String top, String bottom, String surface,
                                  String raised, String text, String muted, String accent,
                                  String accentSoft, String stroke) {
        return new IceTheme(name, top, bottom, surface, raised, text, muted,
                accent, accentSoft, stroke, true);
    }

    public static final List<IceTheme> PRESETS = Arrays.asList(
        theme("Poly Frost", "#171426", "#0A0A13", "#211D35", "#2B2644", "#F5F0FF", "#B7ADC9", "#C5A8FF", "#49356C", "#5D4B79"),
        theme("Ice", "#0A2034", "#07111D", "#102B42", "#173A55", "#F0FAFF", "#A8C6D8", "#62DDF5", "#17485B", "#285A70"),
        theme("Glacier", "#0B2528", "#071516", "#123337", "#194247", "#ECFFFF", "#A7C9C9", "#78E1D4", "#1D5651", "#326C66"),
        theme("Ruby", "#2A0B16", "#10060B", "#3A1221", "#4B172A", "#FFF1F4", "#D3AAB5", "#FF587B", "#5B2035", "#78334A"),
        theme("Sapphire", "#0B1935", "#060C1A", "#14264A", "#1B3260", "#F0F5FF", "#AABBDC", "#6D9BFF", "#203D78", "#36578F"),
        theme("Emerald", "#0C261C", "#06140E", "#143629", "#1D4837", "#F0FFF6", "#A9CDB8", "#5DE0A2", "#1D5B40", "#347A59"),
        theme("Netherite", "#202023", "#0B0B0D", "#2B2B31", "#393940", "#F8F4EC", "#BDB5A8", "#D7B47B", "#55432B", "#625747"),
        glass("Liquid Glass", "#0C1B2C", "#080D17", "#3AFFFFFF", "#50DDF7FF", "#F3FBFF", "#AFC5D7", "#9BEAFF", "#356378", "#70E8F9FF"),
        theme("Crimson", "#260810", "#0D0508", "#35101A", "#4A1523", "#FFF3F5", "#D1A6AF", "#FF315A", "#64182B", "#84263D")
    );


    private static int parseHexColor(String value) {
        if (value == null || !value.startsWith("#")) {
            throw new IllegalArgumentException("Invalid colour: " + value);
        }
        String hex = value.substring(1);
        long parsed = Long.parseLong(hex, 16);
        if (hex.length() == 6) return (int) (0xFF000000L | parsed);
        if (hex.length() == 8) return (int) parsed;
        throw new IllegalArgumentException("Expected RRGGBB or AARRGGBB: " + value);
    }

    public static IceTheme find(String name) {
        for (IceTheme preset : PRESETS) {
            if (preset.name.equals(name)) return preset;
        }
        return PRESETS.get(7);
    }
}
