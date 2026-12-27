# Ice Client — Kotlin + C++ Android

Ice is an independent Android Minecraft Bedrock companion client. This branch adds an experimental in-process Minecraft host while preserving the existing Ice launcher interface.

## In-client launch architecture

- The Play action now targets an Activity component declared by the Ice APK, not the separate Minecraft package's launcher Activity.
- Ice's AppComponentFactory resolves the installed official Minecraft Activity from the installed package's class loader.
- A dedicated `:minecraft` process hosts the game Activity.
- Ice's own `libminecraftpe.so` is a small NativeActivity entry forwarder. It attempts to load the user's installed Minecraft native library and forwards the standard native Activity startup call.
- The Minecraft APK and native library are not bundled, patched, or redistributed.
- The game's original purchase/account checks are not skipped or replaced.
- This is an experimental host implementation. A successful Android build does not prove that the current Minecraft version will boot. It must be tested on a device with an official Play Store installation.

## Current limitations

- In-client hosting currently targets the official release package `com.mojang.minecraftpe`. Preview is not yet supported.
- The host requires Android 10 or newer because it must attach the game resource context before the game Activity's first `onCreate`.
- The first host implementation stores writable runtime files in Ice's app sandbox. It does not access or overwrite Minecraft's private app data, so existing worlds/settings may not automatically appear. World migration must be handled separately and safely.
- Native library loading is version/device dependent. If the package layout, activity metadata, class loader, or linker namespace is incompatible, the host must fail rather than fall back to launching the separate app.
- No Minecraft hooks, HUD, Preloader modules, or in-game mod menu are implemented by this host milestone.

## Existing launcher features

Ice retains its landscape layout, navy glass panels, icy-blue accents, hero artwork, navigation, themes, LeviMC catalogue, Microsoft device-code authentication, module catalogue, and file management.
