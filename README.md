# Ice Client — Minecraft Bedrock for Android

Ice is being built as a **combined Android launcher and Bedrock client**. The intended deliverable is one installable Android app: launch Minecraft, manage client options and content, and access supported client modules without needing to install a separate launcher.

## Current development baseline

The first Android build is based on **Xelo Client 1.6 beta** (GPL-3.0), pinned to upstream commit `a810750f22bd11f5b02c5ec1ca0cd4fe852443cd`. The build workflow applies Ice branding and produces an installable ARM64 debug APK.

The upstream base already includes an Android launcher flow, native Preloader integration, launcher-side overlays/modules, theme and config import/export, resource-pack handling, options editing, and device information. Its own README marks the in-game mod menu and version manager as unfinished. Ice does not claim those are complete yet.

## Target device and compatibility

- Platform: Android, `arm64-v8a`
- Primary test device: Redmi Note 14 4G (Helio G99-Ultra / Mali-G57)
- Initial Minecraft target: Bedrock 1.26.70
- Graphics target: OpenGL-first; no Vulkan-only requirement
- Status: **experimental — no on-device compatibility or performance result has been certified yet**

The launcher requires a legitimate Minecraft Bedrock installation. Ice does not provide Minecraft game files, bypass account checks, or bypass server protections.

## Build

Open the **Actions** tab and run **Build Ice Client (Android)**, or push a commit to `main`. The workflow checks out the pinned upstream source, applies the Ice app identity, compiles the ARM64 Android app, and uploads:

- `IceClient-Android` — signed debug APK for device testing
- `IceClient-Corresponding-Source` — source bundle for the exact build, including upstream sources and Ice's modifications

The CI debug signing key is temporary, so a later CI build may need the previous test APK uninstalled before installing the new one. A persistent release signing key can be configured before public releases.

## Roadmap

1. Establish a repeatable Android APK build and verify launch on the target phone.
2. Make the launcher, content manager, module toggles, and saved settings reliable.
3. Port and validate the in-game menu and client modules against the exact Bedrock build.
4. Add Ice-specific performance profiles and features, measuring real gameplay FPS and thermal behavior instead of advertising untested gains.
5. Add a persistent release-signing workflow and publish versioned releases.

## Credits and license

Ice's initial application base is **Xelo Client** by the Xelo Client contributors. The upstream project is licensed under **GNU GPL-3.0**. This derivative retains the upstream attribution and license; modifications distributed from this repository and the corresponding source bundle are also provided under GPL-3.0. See [LICENSE](LICENSE) and the upstream [Xelo Client repository](https://github.com/Xelo-Client/Xelo-Client).

Ice is an independent community project and is not affiliated with, endorsed by, or sponsored by Mojang or Microsoft.
