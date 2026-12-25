# Ice Client — Clean-Room Android Architecture

## Non-negotiable source boundary

The ice-cleanroom-android branch is a fresh Android application project. Its APK is built from the files in this repository only. The build does not clone LeviLauncher or Xelo Client, run an upstream patcher, include third-party launcher Android classes, or bundle a third-party launcher runtime.

No LeviLauncher or Xelo Client Java/Kotlin source, layouts, resources, Gradle modules, or launcher runtime are dependencies of the clean-room app.

## What exists in this first checkpoint

- Ice-owned Android Activity and application manifest.
- Ice-owned home, module-preview, theme-studio and settings screens.
- Persistent theme selection and local preview controls.
- Nine palettes: Poly Frost, Ice, Glacier, Ruby, Sapphire, Emerald, Netherite, Liquid Glass and Crimson.
- An Ice-owned BedrockRuntimeAdapter interface defining the future runtime boundary; no game runtime implementation is wired yet.
- Android build and unit-test workflow that only builds this project.

## What does not exist yet

This checkpoint is an original launcher shell and theme studio, not a playable Bedrock client. The Bedrock session adapter, account/session handling, version/package discovery, original native loading/injection, in-game overlay and feature runtime have not been implemented. The launch action is deliberately disabled instead of pretending those systems work.

## Integration rule for future work

Any Bedrock integration must be designed as an Ice-owned adapter with documented inputs, outputs, lifecycle and error handling. Do not copy or inherit LeviLauncher or Xelo Client code. If an external library or SDK is considered, evaluate its licence and provenance separately, keep it isolated behind the adapter, and identify it clearly in the project.

## Themes

- Liquid Glass — default; translucent frosted panels, bright glass strokes and cool glows.
- Crimson — deep wine/near-black surfaces with sharp crimson accents.
- Poly Frost — violet and graphite.
- Ice — arctic cyan and midnight blue.
- Glacier — glacial teal.
- Ruby — ruby red and rose.
- Sapphire — royal blue and steel.
- Emerald — forest green and mint.
- Netherite — charcoal and antique metal.
