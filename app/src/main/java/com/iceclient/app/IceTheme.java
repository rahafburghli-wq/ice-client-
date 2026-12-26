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
        glass("Liquid Glass", "#07172A", "#060B16", "#B0122744", "#D0183557", "#F4FAFF", "#AFC3DD", "#59B9FF", "#193C68", "#80518BD0"),
        theme("Crimson", "#260810", "#0D0508", "#35101A", "#4A1523", "#FFF3F5", "#D1A6AF", "#FF315A", "#64182B", "#84263D"),
        theme("Aurora", "#071C28", "#06111D", "#0E2B36", "#16414A", "#E8FFFA", "#A9CFCB", "#64F3D1", "#144A49", "#2A746E"),
        theme("Ender", "#140D27", "#080615", "#21163A", "#2C2050", "#F5F0FF", "#B9AED8", "#B58CFF", "#482B72", "#7654A6"),
        theme("Nether", "#250D08", "#100603", "#39170E", "#502012", "#FFF2E8", "#D9B3A3", "#FF7738", "#6B2B15", "#9B4D28"),
        theme("Sakura", "#2A1423", "#120B17", "#3C2034", "#512B45", "#FFF4FB", "#D8B7CB", "#FF9DCB", "#693454", "#A95C83"),
        theme("Abyss", "#051927", "#030B14", "#0A2638", "#10364D", "#E9F8FF", "#9DBFD0", "#39D0E8", "#12485E", "#28758A"),
        theme("Amethyst", "#1D102D", "#0B0715", "#2B1942", "#3B2259", "#F8F0FF", "#C0ABD5", "#C58BFF", "#563578", "#8154A9"),
        theme("Desert", "#2B1D10", "#120D08", "#3D2A17", "#50391F", "#FFF7E8", "#D8C2A1", "#EAB85C", "#694A21", "#9E7839"),
        theme("Cyber", "#0C1029", "#050714", "#171B3A", "#222752", "#F2F4FF", "#B2B6E0", "#55D8FF", "#353078", "#5B5AA5"),
        theme("Galaxy", "#0A0D25", "#040611", "#151936", "#21264A", "#F6F2FF", "#B9B5D8", "#C18BFF", "#492A70", "#7653A8"),
        theme("Void", "#101114", "#050608", "#191A20", "#252630", "#F5F6FA", "#A7ABB6", "#C9D0DC", "#414957", "#626B7C"),
        theme("Prism", "#170D2B", "#080B1A", "#24163B", "#35204F", "#FFF7FF", "#D2C0DF", "#FF9DE2", "#4B3978", "#8F65B0")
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
