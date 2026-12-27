# Ice Client — Kotlin + C++ Android

Ice is an independent, Android-first Minecraft Bedrock companion client. This branch establishes the Kotlin + C++ architecture while retaining the existing Ice visual design.

## What is in this branch

- Kotlin Android launcher Activity and Gradle Kotlin plugin.
- Original Ice landscape interface, navy glass panels, icy-blue accents, hero art, navigation, theme artwork, and module pages retained during the language migration.
- The previous Ice screen controller remains as a temporary Java compatibility base. It is Ice-owned code, not code imported from another launcher; its screens will be migrated to Kotlin incrementally to avoid visual regressions.
- C++17 Android NDK library built with CMake and exposed through JNI.
- C++ native ZIP central-directory validation with Java fallback for unsupported ZIP variants and devices.
- Android ARM64 and ARMv7 builds.
- Ice-owned LeviMC catalogue, module catalogue, theme system, file library, and Microsoft device-code authentication remain part of the app.

## Minecraft launch behavior

The Play button opens an already-installed official Minecraft Bedrock or Preview application using Android's package manager. It does not copy or embed another launcher's runtime, inject libraries into a separate app, bypass Google Play checks, or claim that Minecraft is running inside Ice. The user must install and own the official game.

## Native code and in-game mods

The libice_core.so library in this branch belongs to the Ice launcher process. Its current native feature is archive inspection; it does not provide FPS improvements or game hooks.

Actual Android in-game mods require an in-process native mod loader. LeviMC documents Android native mods through the Preloader SDK and its pl:: API, including a mod lifecycle for registering and removing hooks. Ice's own compatible Preloader host, version matching, game startup and unload lifecycle still need to be integrated. A C++ library packaged only inside the launcher cannot hook a separate Minecraft process.

Until that integration is implemented and tested, Ice module toggles and imported LeviPacks remain configuration/catalogue features and are not presented as active in-game mods.

## Build

GitHub Actions builds the debug APK for arm64-v8a and armeabi-v7a, runs local unit tests, checks the APK package identity, and verifies the C++ library is packaged.
