#!/usr/bin/env python3
"""Brand the official LeviLauncher Android source as Ice Client."""
from __future__ import annotations
import re
import sys
from pathlib import Path

APP_ID = "com.iceclient.launcher"
APP_NAME = "Ice Client"
VERSION_NAME = "1.0.0"
VERSION_CODE = "100"
REPO_URL = "https://github.com/rahafburghli-wq/ice-client-"


def replace_once(data: str, old: str, new: str, label: str) -> str:
    count = data.count(old)
    if count != 1:
        raise RuntimeError(f"Expected exactly one {label} occurrence; found {count}")
    return data.replace(old, new, 1)


def replace_string_resource(path: Path, key: str, value: str, required: bool = False) -> None:
    data = path.read_text(encoding="utf-8")
    pattern = re.compile(r'(<string\s+name="' + re.escape(key) + r'"[^>]*>)(.*?)(</string>)', re.DOTALL)
    updated, count = pattern.subn(lambda m: m.group(1) + value + m.group(3), data, count=1)
    if required and count != 1:
        raise RuntimeError(f"Required string resource {key!r} missing in {path}")
    if count:
        path.write_text(updated, encoding="utf-8")


def patch_gradle(root: Path) -> None:
    path = root / "app/build.gradle"
    data = path.read_text(encoding="utf-8")
    data = replace_once(data, 'applicationId "org.levimc.launcher"',
                        f'applicationId "{APP_ID}"', "Android application ID")
    data = replace_once(data, "versionCode getVersionCodeByTimestamp()",
                        f"versionCode {VERSION_CODE}", "Android version code")
    data = replace_once(data, "versionName getGitTag()",
                        f'versionName "{VERSION_NAME}"', "Android version name")
    data = replace_once(data, "    implementation files('libs/discord_partner_sdk.aar')\n",
                        "", "private Discord SDK dependency")
    start = data.find("\n        debug {\n")
    end = data.find("\n        beta {\n", start + 1)
    if start < 0 or end < 0:
        raise RuntimeError("Could not isolate the Android debug build type")
    debug = data[start:end]
    debug = replace_once(debug, "debuggable false", "debuggable true", "debug debuggable flag")
    debug = replace_once(debug, "minifyEnabled true", "minifyEnabled false", "debug minification flag")
    data = data[:start] + debug + data[end:]
    path.write_text(data, encoding="utf-8")


def disable_optional_discord(root: Path) -> None:
    path = root / "app/src/main/java/org/levimc/launcher/core/discord/DiscordPresence.java"
    path.write_text("""package org.levimc.launcher.core.discord;

import android.app.Application;

/** Ice build: optional Discord Rich Presence is disabled because its SDK is private. */
public final class DiscordPresence {
    private DiscordPresence() {}
    public static void initialize(Application application) {
        // Optional integration is disabled; launcher/game startup does not depend on it.
    }
    public static boolean isConfigured() { return false; }
    public static void refresh() {}
    public static void shutdown() {}
}
""", encoding="utf-8")


def patch_settings(root: Path) -> None:
    path = root / "settings.gradle"
    data = path.read_text(encoding="utf-8")
    mirror = '        maven { url "https://maven-central.storage-download.googleapis.com/maven2/" }'
    data, count = re.subn(r"(?m)^(\s*)mavenCentral\(\)\s*$",
                          lambda m: mirror + "\n" + m.group(1) + "mavenCentral()", data)
    if count < 2:
        raise RuntimeError(f"Expected both Gradle Maven Central repositories; patched {count}")
    data = replace_once(data, 'rootProject.name = "levilauncher"',
                        'rootProject.name = "IceClient"', "Gradle root project name")
    path.write_text(data, encoding="utf-8")


def patch_branding(root: Path) -> None:
    res = root / "app/src/main/res"
    string_files = sorted(res.glob("values*/strings.xml"))
    default = res / "values/strings.xml"
    if not default.is_file():
        raise RuntimeError("Default Android strings.xml is missing")
    for path in string_files:
        replace_string_resource(path, "app_name", APP_NAME, required=(path == default))
    updates = {
        "mods_title": "Ice Modules (%d)",
        "mods_section_title": "Ice Modules",
        "inbuilt_mods_label": "Ice Modules",
        "manage_mods": "Manage Modules",
        "about_title": "About Ice Client",
        "copyright": "©2024–2026 LeviMC. Ice Client is an independent community fork.",
        "about_footer_github": f"GitHub: {REPO_URL}",
    }
    for key, value in updates.items():
        replace_string_resource(default, key, value, required=(key in {
            "mods_title", "mods_section_title", "copyright"
        }))
    palette = {
        "#10B981": "#29B6E8", "#059669": "#1689B8", "#34D399": "#7CDDF7",
        "#06B6D4": "#26B9E8", "#22D3EE": "#84E2FA", "#E8F5E9": "#E4F7FC",
        "#047857": "#08749C", "#1A3A2A": "#123346", "#F6F3EA": "#071C2D",
    }
    for relative in ("values/colors.xml", "values-night/colors.xml"):
        path = res / relative
        if path.is_file():
            data = path.read_text(encoding="utf-8")
            for old, new in palette.items():
                data = data.replace(old, new)
            path.write_text(data, encoding="utf-8")

    (res / "drawable/ic_ice_logo.xml").write_text("""<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="108" android:viewportHeight="108">
    <path android:fillColor="@android:color/transparent"
        android:strokeColor="#D9F7FF" android:strokeWidth="6"
        android:strokeLineCap="round" android:strokeLineJoin="round"
        android:pathData="M54,14 L54,94 M19.4,34 L88.6,74 M19.4,74 L88.6,34" />
    <path android:fillColor="@android:color/transparent"
        android:strokeColor="#D9F7FF" android:strokeWidth="5"
        android:strokeLineCap="round" android:strokeLineJoin="round"
        android:pathData="M54,14 L44,25 M54,14 L64,25 M54,94 L44,83 M54,94 L64,83 M19.4,34 L34,36 M19.4,34 L23,48 M88.6,74 L74,72 M88.6,74 L85,60 M19.4,74 L23,60 M19.4,74 L34,72 M88.6,34 L85,48 M88.6,34 L74,36" />
    <path android:fillColor="#D9F7FF" android:pathData="M54,43 L64,54 L54,65 L44,54 Z" />
</vector>
""", encoding="utf-8")
    icon = res / "mipmap-anydpi-v26/ic_launcher.xml"
    data = replace_once(icon.read_text(encoding="utf-8"),
                        'android:drawable="@drawable/ic_leaf_logo"',
                        'android:drawable="@drawable/ic_ice_logo"',
                        "launcher icon foreground")
    data = replace_once(data, "@drawable/ic_leaf_logo_mono",
                        "@drawable/ic_ice_logo", "launcher monochrome icon")
    icon.write_text(data, encoding="utf-8")


def patch_about_links(root: Path) -> None:
    path = root / "app/src/main/java/org/levimc/launcher/ui/activities/AboutActivity.java"
    data = path.read_text(encoding="utf-8")
    data = replace_once(data,
        'private static final String URL_REPO = "https://github.com/LiteLDev/LeviLauncher-Android";',
        f'private static final String URL_REPO = "{REPO_URL}";', "About repository URL")
    data = replace_once(data,
        'private static final String URL_ISSUES = "https://github.com/LiteLDev/LeviLauncher-Android/issues";',
        f'private static final String URL_ISSUES = "{REPO_URL}/issues";', "About issues URL")
    data = replace_once(data,
        'private static final String URL_LICENSE = "https://github.com/LiteLDev/LeviLauncher-Android/blob/HEAD/LICENSE";',
        'private static final String URL_LICENSE = "https://www.apache.org/licenses/LICENSE-2.0";',
        "About license URL")
    path.write_text(data, encoding="utf-8")


def main() -> None:
    if len(sys.argv) != 2:
        raise SystemExit("Usage: brand_ice.py <LeviLauncher-Android-source-directory>")
    root = Path(sys.argv[1]).resolve()
    required = [
        "app/build.gradle", "settings.gradle", "app/src/main/res/values/strings.xml",
        "app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml",
        "app/src/main/java/org/levimc/launcher/core/discord/DiscordPresence.java",
        "app/src/main/java/org/levimc/launcher/ui/activities/AboutActivity.java",
    ]
    missing = [name for name in required if not (root / name).is_file()]
    if missing:
        raise RuntimeError("Pinned source layout changed; missing: " + ", ".join(missing))
    patch_gradle(root)
    patch_settings(root)
    disable_optional_discord(root)
    patch_branding(root)
    patch_about_links(root)
    gradle = (root / "app/build.gradle").read_text(encoding="utf-8")
    if f'applicationId "{APP_ID}"' not in gradle:
        raise RuntimeError("Ice application ID was not applied")
    if "localProperties.getProperty('dev.skip_play_store_check', 'false').trim() == 'true' ? 'true' : 'false'" not in gradle:
        raise RuntimeError("Upstream Play Store ownership-check configuration was changed unexpectedly")
    print(f"Branded pinned LeviLauncher source as {APP_NAME} {VERSION_NAME} ({APP_ID})")


if __name__ == "__main__":
    main()
