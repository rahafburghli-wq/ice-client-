# Ice Client for Android

**Ice Client** is an Android Bedrock launcher with an integrated client-modules experience.

This build is based on the official LeviLauncher Android project, pinned to release source v1.7.8. It is not the old Xelo-based prototype. Game launching, instance management, native mod loading, content management, and crash reporting come from the Android launcher runtime rather than a custom game-start layer.

## Included

- Minecraft Bedrock version/profile management and version isolation.
- Microsoft account handling and the official Minecraft launch/runtime pipeline.
- ARM64 native mod loading with module enable/disable, per-module configuration, and keybind support where available.
- Built-in client modules inherited from upstream Android source: FPS display/unlocker, zoom, HUD controls, AutoSprint, camera perspective, CPS display, gyro, virtual cursor, and hotbar/overlay controls.
- Resource-pack, world, screenshot, and content management.
- In-game module/configuration interface with Ice branding.
- Crash reporting and log collection retained from upstream.

## Flarial-inspired direction

Ice uses an original, touch-friendly configurable-module approach inspired by modern Bedrock client customization: a searchable module list, per-feature settings, and configurable controls. This repository does not include Flarial's proprietary Android app, Windows DLL, private source, or assets.

Java/desktop features such as Distant Horizons, Litematica/Schematica, desktop replay tooling, and Java shader loaders are not claimed as Android Bedrock features. They require separate Android/Bedrock implementations and testing.

## Requirements

- Android 9 or newer, ARM64-v8a.
- A legitimate Minecraft Bedrock installation from Google Play. Ice does not bundle Minecraft or bypass purchase/Play Store checks.
- Storage for game instances and imported content.

## Install

1. Download IceClient-Android-1.0.0 from this repository's Actions artifacts.
2. Install the APK. Its package ID is com.iceclient.launcher, so it can coexist with LeviLauncher and the older Xelo-based Ice prototype.
3. Open Ice Client and follow the Minecraft and Android permission checks.
4. Select or import a supported game version, then use the module and content managers.

## Build and test

GitHub Actions checks out pinned LeviLauncher Android source and its submodules, applies Ice branding, runs unit tests, builds an ARM64 debug APK, validates its package and native runtime, and runs an Android ARM64 emulator launcher-startup smoke test.

The APK is a debug build for device testing, not a Play Store release. CI startup tests cannot replace a Minecraft game-launch test on your actual phone.

## Credits and licenses

Ice Client retains LeviMC/LeviLauncher attribution and the upstream Apache-2.0 license. See NOTICE.md for upstream components and third-party notices. Minecraft is owned by Mojang/Microsoft. Ice Client is an independent community project, not affiliated with Mojang, Microsoft, LeviMC, or Flarial.
