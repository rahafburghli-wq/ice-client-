#!/usr/bin/env python3
"""Attach the Clawz Android AAR to the real Ice/Xelo Minecraft host Activity."""

from pathlib import Path
import sys


def replace_once(text: str, old: str, new: str, label: str) -> str:
    count = text.count(old)
    if count != 1:
        raise RuntimeError(f"Expected exactly one {label} marker; found {count}")
    return text.replace(old, new, 1)


def main() -> None:
    if len(sys.argv) != 2:
        raise SystemExit("Usage: integrate_clawz.py <xelo-source-directory>")

    root = Path(sys.argv[1]).resolve()
    aar = root / "app" / "libs" / "clawz-android-release.aar"
    gradle_file = root / "app" / "build.gradle"
    activity_file = (
        root / "app" / "src" / "main" / "java" / "com" / "origin"
        / "launcher" / "Launcher" / "MinecraftActivity.kt"
    )

    if not aar.is_file():
        raise RuntimeError(f"Clawz AAR is missing: {aar}")
    if not gradle_file.is_file() or not activity_file.is_file():
        raise RuntimeError("The pinned Xelo Android host files were not found.")

    gradle = gradle_file.read_text(encoding="utf-8")
    dependency = '    implementation(files("libs/clawz-android-release.aar"))'
    if dependency not in gradle:
        marker = "dependencies {"
        if gradle.count(marker) != 1:
            raise RuntimeError("Could not find exactly one app dependencies block.")
        gradle = gradle.replace(marker, marker + "\n" + dependency, 1)
        gradle_file.write_text(gradle, encoding="utf-8")

    activity = activity_file.read_text(encoding="utf-8")
    if "import dev.clawz.android.ClawzOverlay" not in activity:
        activity = replace_once(
            activity,
            "package com.origin.launcher.Launcher\n",
            "package com.origin.launcher.Launcher\n\nimport dev.clawz.android.ClawzOverlay\n",
            "Kotlin package declaration"
        )

    if "ClawzOverlay.attach(this)" not in activity:
        activity = replace_once(
            activity,
            "    override fun onResume() {\n        super.onResume()\n        MinecraftActivityState.onResumed()",
            "    override fun onResume() {\n        super.onResume()\n        ClawzOverlay.attach(this)\n        MinecraftActivityState.onResumed()",
            "MinecraftActivity.onResume"
        )

    if "ClawzOverlay.handleKey(this" not in activity:
        activity = replace_once(
            activity,
            "    override fun dispatchKeyEvent(event: KeyEvent): Boolean {",
            "    override fun dispatchKeyEvent(event: KeyEvent): Boolean {\n"
            "        if (ClawzOverlay.handleKey(this, event.keyCode, event.action, event.repeatCount > 0)) {\n"
            "            return true\n        }",
            "MinecraftActivity.dispatchKeyEvent"
        )

    if "ClawzOverlay.detach(this)" not in activity:
        activity = replace_once(
            activity,
            "    override fun onDestroy() {\n        MinecraftActivityState.onDestroyed()",
            "    override fun onDestroy() {\n        ClawzOverlay.detach(this)\n        MinecraftActivityState.onDestroyed()",
            "MinecraftActivity.onDestroy"
        )

    activity_file.write_text(activity, encoding="utf-8")
    print("Clawz AAR dependency and MinecraftActivity menu lifecycle integration applied.")


if __name__ == "__main__":
    main()
