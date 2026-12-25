# Ice Client — Android-first Bedrock client

Ice Client is being built as an original, Android-first Minecraft Bedrock client. Its own interface, in-game module menu, HUD editor, settings, profiles, and feature implementations are the product—not a re-skinned copy of another client's menus.

## Product direction

- Ice-authored Home, Mods, HUD, Packs, and Settings surfaces.
- An Ice-owned module registry with searchable categories, module settings, persistence, and profiles.
- A configurable HUD system with editable overlays and saved layouts.
- Native Android Bedrock modules, written for ARM64 and tested against specific Minecraft versions.
- Import support for third-party Android .levipack packages, alongside Minecraft resource packs, addons, worlds, and skins.
- Android first. A Windows build is a later decision based on community requests.

## Important development transparency

The current engineering branch is a transition build, not the finished independent Ice launcher. The Minecraft account/session and low-level game-start path still use the pinned, Apache-2.0 open-source Android Bedrock runtime foundation from LiteLDev/LeviLauncher-Android. Ice is replacing the visible launcher surface and building its own feature layer around a narrow game-session adapter. The inherited Mods/instance/content screens are temporary integration bridges and are scheduled to be replaced by Ice-owned screens.

No proprietary Flarial, Atlas, or Blueberry source code or assets are included. Those clients are references for product quality, not code dependencies.

## .levipack support

Ice includes a dedicated Android .levipack import path. It stages the selected archive, validates that it has one preload-native manifest, checks the declared Minecraft version range, rejects unsafe archive paths, verifies that the manifest entry is a 64-bit little-endian ARM64 ELF shared library, and installs only after validation succeeds.

A .levipack is a native Android mod package, not a Minecraft resource pack. Windows .dll mods are not loadable on Android. See ICE_LEVIPACK_SUPPORT.md.

## First-release feature commitments

The complete feature roadmap is in FEATURES.md. A ★ is a first-release requirement, not a claim that the feature is already done. Each feature must be connected to the real Bedrock runtime and tested in-game before its status is changed to verified.

## Build

The ice-original-android branch builds an ARM64 debug APK with GitHub Actions. CI validates the package identity and required ARM64 native runtime. The emulator launch check uses an ARM64 system image; it does not replace testing on a physical Android device or an actual Minecraft world.

## Current development scope

The current source milestone includes Ice-authored Home, Mods, HUD, Packs, and Settings screens; an installed .levipack manager; a defensive Android .levipack importer; an in-game ICE button and searchable module menu; and an Ice native Preloader Core containing the first Custom Crosshair module. Its crosshair settings can be edited and saved into PvP, Survival, and Recording profiles. A Java fallback remains available when the native module cannot yet be reached.

This is still a development build. The wider HUD data readers, sprint/sneak, touch editor, low-fire/low-shield/no-hurt-camera, particle reducer, FPS limiter and render-distance presets are not complete. See FEATURES.md for the exact implementation status; do not treat a visible placeholder switch as a working feature.

## Requirements and licensing

- Android 9 or newer, ARM64-v8a.
- A legitimate Minecraft Bedrock installation. Ice does not bundle Minecraft or bypass purchase or account checks.
- Native mods must be built for Android ARM64 and the selected game version.

The runtime foundation retains its original Apache-2.0 license and notices. See NOTICE.md and LICENSE. Minecraft is owned by Mojang/Microsoft. Ice Client is an independent community project and is not affiliated with Mojang, Microsoft, LeviMC, Flarial, Atlas, or Blueberry.
