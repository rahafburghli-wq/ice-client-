# Notices and upstream credits

Ice Client's Android launcher/runtime is derived from:

- LeviLauncher for Android — https://github.com/LiteLDev/LeviLauncher-Android
  - Source pinned to release v1.7.8, commit 50d3eb447d63e9665eb04de89e894fd39049664f.
  - Licensed under the Apache License 2.0. Upstream copyright and attribution notices are retained in source.
  - Ice-specific changes include application ID, app name/icon/theme, About links, disabling optional Discord Rich Presence when its private SDK is not bundled, and build configuration.

The upstream build includes these submodules/dependencies, governed by their own licenses and notices:

- Android Preloader — https://github.com/LiteLDev/preloader-android
- Microsoft libHttpClient — https://github.com/microsoft/libHttpClient (see its LICENSE and NOTICE files in the checked-out submodule).

No Flarial source code, app package, DLL, or proprietary assets are included. Ice's configurable-module direction is an independent implementation. Flarial names and marks remain the property of their respective owners.

The build workflow fetches source at the pinned commit and produces an ARM64 Android debug APK.
