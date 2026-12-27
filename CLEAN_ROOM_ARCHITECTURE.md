# Ice Client — Kotlin + C++ Architecture

## Source boundary

Ice owns its Android launcher, navigation, visual design, themes, file library, LeviMC catalogue, authentication flow, and native code. This branch intentionally has no LeviLauncher source submodule, copied runtime, Rust crate, or Pojav Controls dependency.

The existing Ice UI is preserved through a temporary Java compatibility base class beneath the Kotlin launcher Activity. This is a migration bridge for Ice-owned screens only; it keeps the current layout and behavior stable while screens are moved to Kotlin incrementally.

## Android application layer — Kotlin

- Kotlin Activity is the Android manifest entry point.
- Kotlin/JVM is the target language for navigation, settings, authentication, file access, import/export, and module presentation.
- Existing Ice-owned Java screens, catalogues and authentication remain during migration so the original client look does not regress.
- The app launches only an already-installed official Minecraft/Preview package through Android's normal package manager.

## Native layer — C++

- Android NDK + CMake build libice_core.so.
- Kotlin calls the C++ library using JNI.
- The first C++ workload checks ZIP central-directory metadata, file-entry names, entry counts, and expanded-size limits. Java remains a fallback for unsupported archive variants.
- This library is loaded by Ice itself; it is not injected into Minecraft and does not claim gameplay hooks or an FPS benefit.

## In-game native mods

Android native mods use the Android Preloader SDK and its pl:: API, not the Windows LeviLamina mod runtime. A native mod has a lifecycle (load, enable, disable, unload); game hooks and runtime UI are registered while enabled and removed when disabled.

Ice still needs its own version-compatible in-process Preloader host and game Activity integration before C++ HUDs, keybinds, or hooks can work inside Minecraft. The current separate-app Play action cannot share Ice's process or load Ice's launcher library into Minecraft. Imported LeviPacks are inspected as data and never executed by the launcher.

## Compatibility

- Minimum Android API: 28.
- Build ABIs: arm64-v8a and armeabi-v7a.
- Target Android API: 35.
- Bedrock game versions are not claimed supported by the launcher-side native library. Native mod compatibility will be declared per Preloader/game build once the in-process host exists.

## Security and licensing

- No Minecraft APK or proprietary Minecraft native library is bundled.
- Ice does not perform Google Play Store installer-source or ownership verification. Minecraft's own in-game licensing behavior is left untouched.
- Imported archives are validated and held in Ice's private file library; pack code is not loaded or executed.
- MinecraftAuth is retained as a separately licensed dependency; see THIRD_PARTY_NOTICES.md.
