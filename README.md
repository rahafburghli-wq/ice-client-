# Ice Client — Rust Rewrite

Ice Client is being rebuilt as an original Rust-owned Android client. The new work is on the `ice-rust-rewrite` branch; the previous Java-based alpha is preserved on `ice-cleanroom-android`.

## Rust-first architecture

- The launcher UI, navigation, page state, theme system, module catalogue, LeviMC index loader and game-launch request are written in Rust.
- The interface is rendered by egui/eframe using Android GameActivity.
- A tiny Java Activity subclass exists only because Android needs an Activity entry point. It contains no launcher, game, authentication, UI or module logic.
- No LeviLauncher runtime, copied launcher implementation, launcher source submodule or other Minecraft-client launcher code is included in this branch.
- Rust builds the Android ARM64 native library; Gradle packages it into the APK.

## Included in this alpha

- Ice-native landscape dashboard and navigation.
- Twenty selectable Ice themes with saved UI state.
- Searchable module catalogue and local preview switches. These switches do not modify Minecraft yet.
- LeviMC v4 project index with search, popularity/recent sorting, Android ARM64/client filtering and a private offline cache.
- Play action that asks Android to open the official Minecraft Bedrock or Preview package if installed.

## Important limits

The Play action opens the official Minecraft app as a separate Android app. It is not an embedded Bedrock runtime. Ice does not bundle or modify Minecraft files and does not bypass Minecraft licensing or purchase checks.

Microsoft/Xbox authentication, Android document-picker imports/exports, full LeviPack dependency installation, and live in-game module hooks are being reimplemented in Rust. They are not active in this alpha, and the module switches are clearly marked as preview-only.

## Build

GitHub Actions builds the Rust ARM64 library with `cargo-ndk`, then packages the APK with Gradle. The workflow uploads the debug APK as an artifact.
