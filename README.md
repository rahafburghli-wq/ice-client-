# Ice Client — Kotlin + C++ Android

Ice is an independent Android Minecraft Bedrock companion client. This branch adds an experimental in-process Minecraft host while preserving the existing Ice launcher interface.

## In-client launch architecture

- The Play action targets an Activity component declared by the Ice APK, not the separate Minecraft package's launcher Activity.
- Ice's AppComponentFactory resolves the installed official Minecraft Activity from the installed package's class loader.
- A dedicated `:minecraft` process hosts the game Activity.
- Before the game's Activity calls `onCreate`, Ice attaches a Context that supplies the official game's class loader, assets, and resources.
- Android's `NativeActivity` resolves the `minecraftpe` library through the Activity's `BaseDexClassLoader.findLibrary()` and passes that class loader's native search path to native startup. Ice does not bundle or directly `dlopen` Minecraft's library.
- The Minecraft APK and native library are not bundled, patched, or redistributed.
- The game's original purchase and account checks are not skipped or replaced.
- Ice does not check the app's installer source or add Google Play Store verification. This is an experimental host implementation; a successful Android build does not prove that the current Minecraft version will boot, so it must be tested on a device with Minecraft installed.

## Current limitations

- In-client hosting currently targets the official release package `com.mojang.minecraftpe`. Preview is not yet supported.
- The host requires Android 10 or newer because it attaches the game resource context before the game Activity's first `onCreate`.
- Writable runtime files are isolated under Ice's app sandbox. Existing Minecraft worlds and settings may not automatically appear; world migration must be handled separately and safely.
- Native library loading, package resources, authentication, and game storage remain version/device dependent. If the installed package is incompatible, the host must fail rather than fall back to launching the separate app.
- No Minecraft hooks, HUD, Preloader modules, or in-game mod menu are implemented by this host milestone.

## Existing launcher features

Ice retains its landscape layout, navy glass panels, icy-blue accents, hero artwork, navigation, themes, LeviMC catalogue, Microsoft device-code authentication, module catalogue, and file management.
