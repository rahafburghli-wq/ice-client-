# Ice Client feature status

## Rust rewrite milestone

The `ice-rust-rewrite` branch is a from-scratch Rust implementation. It removes the old Java launcher and third-party launcher runtime from this branch.

### Available in the Rust alpha
- Rust-rendered landscape launcher and navigation.
- Twenty Ice-owned visual themes.
- Searchable module catalogue with local preview-only preferences.
- LeviMC v4 browser, Android ARM64/client filter, sorting, and offline cache.
- Standard Android launch intent for the official installed Minecraft Bedrock or Preview app.

### Still being reimplemented
- Microsoft/Xbox device-code sign-in and encrypted session storage.
- Android document picker, file import/export, and LeviPack installation.
- LIP dependency resolution and per-instance native package loading.
- Embedded Bedrock runtime and in-game module hooks.

Preview module switches only save local settings; they do not modify Minecraft. A feature is marked working only after a complete implementation has been tested on Android.

## Release rules
- Target Android ARM64.
- CI success does not replace a real device launch test.
- Ice does not include Minecraft binaries or bypass purchase verification.
