# Ice Client — Rust Architecture

## Ownership boundary

The `ice-rust-rewrite` branch is an independent implementation owned by Ice. It removes the third-party launcher runtime submodule and all Java launcher/runtime adapters. It does not use source code from LeviLauncher or another Minecraft client.

## Application structure

- `native/ice_client`: Rust application, egui UI, persisted UI state, module catalogue, theme presets, LeviMC feed and Android launch bridge.
- `app/src/rustbridge/java`: one minimal GameActivity subclass required by Android. No app logic lives here.
- `app/src/main/res`: Ice-owned icon and art assets.
- Gradle packages the Rust `libmain.so` into the Android APK.

## Launch contract

Ice asks Android PackageManager for the launch Intent of the official Minecraft Bedrock or Preview package. If found, Ice starts that app through Android's normal Activity API. This does not embed Minecraft inside Ice, replace the game engine, bundle proprietary game assets or change the game's purchase/authentication checks.

A new embedded Bedrock runtime is not claimed. That would require a separately engineered, lawful integration with the user's installed game, not a rebranded copy of another launcher's runtime.

## Current Rust-alpha feature status

- Implemented: Rust-rendered launcher UI, navigation, twenty themes, persisted theme/module preview preferences, module catalogue view, LeviMC v4 online index and offline JSON cache, Android launch request.
- Not yet implemented: Microsoft/Xbox device-code account flow, Android document picker, import/export, LIP dependency resolution and installation, in-game module hooks, embedded game runtime.
- Module switches are presentation preferences only until an Ice-owned in-game bridge is built and device-tested.
