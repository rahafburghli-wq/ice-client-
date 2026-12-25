# Standalone Android rebuild status

Branch: `ice-standalone-android`

## Completed in this checkpoint
- Replaced the transparent overlay approach: the Ice root view is now the Activity's actual content view. The prior launcher view is not added as a hidden child.
- Added an Ice-owned `IceLauncherHost` interface for launcher actions.
- Added an Ice-owned immutable `IceModInfo` view model so IceHomeUi does not import LeviLauncher's MainActivity or Mod type.
- Added persistent Theme Studio presets: Poly Frost, Ice, Glacier, Ruby, Sapphire, and Netherite.
- Added local live UI preview that does not launch Minecraft.
- Added the new branch to Android CI triggers.

## Still not standalone
The runtime's MainActivity still extends upstream BaseActivity. Startup, Minecraft version/session handling and some management services still come from the pinned upstream project. The interface split is a step toward an Ice-owned Activity, not proof that the current APK is independent.

## Minecraft licence boundary
No purchase/licence check is removed or bypassed. No changes are made to make cracked Minecraft APKs launch. Ice should be tested with a legitimate Bedrock installation.

## Verification still required
- Wait for the new branch CI build to complete.
- Verify the ARM64 APK and seven theme selections in the built app.
- Test the launcher on a physical Android device.
- Test legitimate Minecraft launch, import, and native module loading in an actual game session.
