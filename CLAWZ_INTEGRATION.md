# Clawz integration in Ice Client

Ice's Android CI now builds the Clawz ARM64 AAR from the `android-port` branch of `rahafburghli-wq/Clawz-client-android-`, includes it in the Xelo-based app and patches the real Bedrock host Activity.

The build process:
1. Checks out the pinned Xelo Android client base and the Clawz Android port.
2. Builds `clawz-android-release.aar` with the Android NDK.
3. Runs Ice's existing branding/Preloader preparation.
4. Adds the AAR dependency and attaches the floating menu to `MinecraftActivity`, which hosts Bedrock.
5. Forwards F9/back key handling to Clawz before existing game key handling and detaches it on Activity teardown.
6. Builds the installable debug APK and bundles both Xelo and Clawz source.

This currently integrates the native library and module catalogue UI only. Every gameplay/render feature remains `ENGINE PENDING`. Physical-device testing is still required for overlay Z-order above GameActivity's native surface, touch routing, orientation changes and Activity recreation. No Minecraft authentication/licensing behavior is altered and no Play Store ownership or install-source verification is added.
