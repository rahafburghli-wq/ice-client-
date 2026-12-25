#!/usr/bin/env python3
"""Apply Ice branding and launcher fixes to the pinned Xelo Client source tree.

The upstream project is GPL-3.0. Keep its license and notices in the source bundle.
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

APP_ID = "com.iceclient.bedrock"


def replace_once(data: str, old: str, new: str, label: str) -> str:
    if old not in data:
        raise RuntimeError(f"Expected {label} pattern was not found: {old!r}")
    return data.replace(old, new, 1)


def set_string(data: str, key: str, value: str) -> str:
    pattern = re.compile(r'(<string\s+name="' + re.escape(key) + r'">)(.*?)(</string>)', re.S)
    updated, count = pattern.subn(lambda m: m.group(1) + value + m.group(3), data, count=1)
    if count != 1:
        raise RuntimeError(f"Could not locate Android string resource {key!r}")
    return updated


def main() -> None:
    if len(sys.argv) != 2:
        raise SystemExit("Usage: brand_ice.py <xelo-source-directory>")

    root = Path(sys.argv[1]).resolve()
    gradle_file = root / "app" / "build.gradle"
    strings_file = root / "app" / "src" / "main" / "res" / "values" / "strings.xml"
    manifest_file = root / "app" / "src" / "main" / "AndroidManifest.xml"
    settings_file = root / "settings.gradle"
    home_file = root / "app" / "src" / "main" / "java" / "com" / "origin" / "launcher" / "fragments" / "HomeFragment.java"

    for required in (gradle_file, strings_file, manifest_file, settings_file, home_file):
        if not required.is_file():
            raise RuntimeError(f"Expected upstream file missing: {required}")

    gradle = gradle_file.read_text(encoding="utf-8")
    gradle = replace_once(gradle, 'applicationId "com.origin.launcher"',
                          f'applicationId "{APP_ID}"', "applicationId")
    gradle = replace_once(gradle, 'versionCode 16', 'versionCode 1', "versionCode")
    gradle = replace_once(gradle, 'versionName "1.6"', 'versionName "0.1.0"', "versionName")
    # Keep debug and release package IDs consistent so the debug APK can be
    # upgraded by later builds signed with the same configured key.
    gradle = gradle.replace('        applicationIdSuffix ".beta"\n', "")
    gradle = gradle.replace('        versionNameSuffix "-beta"\n', "")
    gradle_file.write_text(gradle, encoding="utf-8")

    strings = strings_file.read_text(encoding="utf-8")
    strings = set_string(strings, "app_name", "Ice Client")
    strings = set_string(strings, "xeloversion", "Ice Client v0.1.0")
    strings = set_string(strings, "welcome", "Ice Client - Minecraft Bedrock Client")
    strings_file.write_text(strings, encoding="utf-8")

    manifest = manifest_file.read_text(encoding="utf-8")
    manifest = manifest.replace('com.origin.launcher.fileprovider', APP_ID + '.fileprovider')
    manifest = manifest.replace('com.origin.launcher.documents', APP_ID + '.documents')
    manifest_file.write_text(manifest, encoding="utf-8")

    # The upstream version chooser screen exists, but its Home button was hidden.
    # Make the existing version-selection path reachable from the launcher home.
    home = home_file.read_text(encoding="utf-8")
    home = replace_once(home, 'versions_button.setVisibility(View.GONE);',
                        'versions_button.setVisibility(View.VISIBLE);',
                        "Home version selector visibility")
    home_file.write_text(home, encoding="utf-8")

    # Replace only visible product-name wording and align FileProvider authorities.
    # Keep Java/Kotlin package names, internal storage folder names, native ABI
    # names, original contributor credits, and license notices intact.
    changed = 0
    source_root = root / "app" / "src" / "main"
    text_suffixes = {".java", ".kt", ".xml", ".json", ".txt"}
    for path in source_root.rglob("*"):
        if not path.is_file() or path.suffix.lower() not in text_suffixes:
            continue
        if path in (strings_file, manifest_file, home_file):
            continue
        try:
            data = path.read_text(encoding="utf-8")
        except UnicodeDecodeError:
            continue
        updated = re.sub(r"Xelo Client", "Ice Client", data, flags=re.IGNORECASE)
        updated = updated.replace("Using the best MCPE Client", "Using Ice Client for Bedrock")
        updated = updated.replace('"com.origin.launcher.fileprovider"',
                                  f'"{APP_ID}.fileprovider"')
        updated = updated.replace('getPackageName() + ".provider"',
                                  'getPackageName() + ".fileprovider"')
        if updated != data:
            path.write_text(updated, encoding="utf-8")
            changed += 1

    # HomeFragment has the one remaining explicit FileProvider authority.
    home = home_file.read_text(encoding="utf-8")
    home = home.replace('"com.origin.launcher.fileprovider"', f'"{APP_ID}.fileprovider"')
    home = re.sub(r"Xelo Client", "Ice Client", home, flags=re.IGNORECASE)
    home_file.write_text(home, encoding="utf-8")

    settings = settings_file.read_text(encoding="utf-8")
    settings = settings.replace('rootProject.name = "mbloader"',
                                'rootProject.name = "IceClient"')
    settings_file.write_text(settings, encoding="utf-8")

    print(f"Ice branding applied. App ID: {APP_ID}; version selector enabled; additional source files updated: {changed}")


if __name__ == "__main__":
    main()
