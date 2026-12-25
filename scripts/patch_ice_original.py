#!/usr/bin/env python3
"""Apply the Ice-owned Android UI and direct .levipack import flow."""
from pathlib import Path
import shutil
import sys

MAIN = Path("app/src/main/java/org/levimc/launcher/ui/activities/MainActivity.java")
SOURCES = {
    Path("scripts/ice/IceHomeUi.java"): Path("app/src/main/java/com/iceclient/launcher/ui/IceHomeUi.java"),
    Path("scripts/ice/IceLauncherHost.java"): Path("app/src/main/java/com/iceclient/launcher/ui/IceLauncherHost.java"),
    Path("scripts/ice/IceModInfo.java"): Path("app/src/main/java/com/iceclient/launcher/ui/IceModInfo.java"),
    Path("scripts/ice/IceLevipackImporter.java"): Path("app/src/main/java/com/iceclient/launcher/mods/IceLevipackImporter.java"),
    Path("scripts/ice/IceClientOverlay.java"): Path("app/src/main/java/com/iceclient/launcher/game/IceClientOverlay.java"),
    Path("scripts/ice/IceNativeBridge.java"): Path("app/src/main/java/com/iceclient/launcher/game/IceNativeBridge.java"),
    Path("scripts/ice/IceCoreModInstaller.java"): Path("app/src/main/java/com/iceclient/launcher/mods/IceCoreModInstaller.java"),
}

def replace_once(text: str, old: str, new: str, label: str) -> str:
    count = text.count(old)
    if count != 1:
        raise RuntimeError(f"Expected one {label} anchor, found {count}")
    return text.replace(old, new, 1)

def main() -> None:
    if len(sys.argv) != 2:
        raise SystemExit("Usage: patch_ice_original.py <Android-project-root>")
    root = Path(sys.argv[1]).resolve()
    repo_root = Path(__file__).resolve().parent.parent
    for source_rel, destination_rel in SOURCES.items():
        source = repo_root / source_rel
        destination = root / destination_rel
        if not source.is_file():
            raise RuntimeError(f"Missing Ice source file: {source}")
        destination.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(source, destination)


    native_source = repo_root / "scripts/native/icecore"
    native_target = root / "app/src/main/cpp/icecore"
    native_target.mkdir(parents=True, exist_ok=True)
    for filename in ("CMakeLists.txt", "IceCoreMod.cpp"):
        source = native_source / filename
        if not source.is_file():
            raise RuntimeError(f"Missing Ice native source file: {source}")
        shutil.copyfile(source, native_target / filename)

    cpp_root = root / "app/src/main/cpp/CMakeLists.txt"
    if not cpp_root.is_file():
        raise RuntimeError(f"Missing app CMake root: {cpp_root}")
    cmake = cpp_root.read_text(encoding="utf-8")
    cmake = replace_once(
        cmake, "add_subdirectory(preloader)\n",
        "add_subdirectory(preloader)\nadd_subdirectory(icecore)\n",
        "Ice native core CMake target"
    )
    cpp_root.write_text(cmake, encoding="utf-8")

    activity = root / MAIN
    if not activity.is_file():
        raise RuntimeError(f"Missing Android MainActivity: {activity}")
    text = activity.read_text(encoding="utf-8")

    import_anchor = "import org.levimc.launcher.databinding.ActivityMainBinding;\n"
    imports = (
        import_anchor
        + "import com.iceclient.launcher.ui.IceHomeUi;\n"
        + "import com.iceclient.launcher.ui.IceLauncherHost;\n"
        + "import com.iceclient.launcher.ui.IceModInfo;\n"
        + "import com.iceclient.launcher.mods.IceLevipackImporter;\n"
        + "import org.levimc.launcher.core.mods.ModManager;\n"
        + "import java.io.File;\n"
        + "import com.iceclient.launcher.mods.IceCoreModInstaller;\n"
    )
    text = replace_once(text, import_anchor, imports, "Ice-owned Android feature imports")
    text = replace_once(text, "public class MainActivity extends BaseActivity {",
                        "public class MainActivity extends BaseActivity implements IceLauncherHost {",
                        "Ice launcher backend interface")
    text = replace_once(
        text, "public class MainActivity extends BaseActivity implements IceLauncherHost {",
        "public class MainActivity extends BaseActivity implements IceLauncherHost {\n"
        + "    @Override\n"
        + "    protected boolean shouldSkipNavBar() { return true; }\n",
        "disable inherited navigation shell for Ice UI"
    )

    field_anchor = "    private ActivityMainBinding binding;\n"
    text = replace_once(
        text, field_anchor,
        field_anchor + "    private ActivityResultLauncher<String[]> iceLevipackPicker;\n",
        "Ice .levipack picker field"
    )

    create_anchor = "        super.onCreate(savedInstanceState);\n        binding = ActivityMainBinding.inflate(getLayoutInflater());"
    create_replacement = """        super.onCreate(savedInstanceState);
        iceLevipackPicker = registerForActivityResult(
                new ActivityResultContracts.OpenDocument(),
                uri -> {
                    if (uri == null) return;
                    try {
                        getContentResolver().takePersistableUriPermission(
                                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    } catch (SecurityException ignored) {
                    }
                    importIceLevipack(uri);
                }
        );
        binding = ActivityMainBinding.inflate(getLayoutInflater());"""
    text = replace_once(text, create_anchor, create_replacement, "Ice .levipack document picker registration")

    text = replace_once(
        text,
        "        setContentView(binding.getRoot());",
        "        IceHomeUi.install(this, this, binding.getRoot());",
        "Ice-owned launcher surface install"
    )

    # Keep the Ice interface as the only launcher surface. Session services remain behind the adapter.
    text = replace_once(text, "        setupNavBar();\n", "", "remove inherited launcher navigation")
    updater_block = """        if (!isInstanceShortcutIntent()) {
            new GithubReleaseUpdater(this, "LiteLDev", "LeviLauncher-Android", permissionResultLauncher).checkUpdateOnLaunch();
        }
"""
    text = replace_once(text, updater_block, "", "remove inherited launcher self-updater")
    text = replace_once(text, "        showEulaIfNeeded();\n", "", "remove inherited launcher EULA screen")
    text = replace_once(text, "        setupOnBackPressedCallback();\n", "", "remove inherited launcher exit dialog")
    text = replace_once(
        text, "        binding.getRoot().post(this::showPostEulaFlow);",
        "        getWindow().getDecorView().post(this::initializeLauncher);",
        "start Ice launcher initialization on the Ice view"
    )
    text = replace_once(
        text, "            showPostEulaFlow();\n            return;",
        "            initializeLauncher();\\n            return;",
        "initialize game services without inherited changelog flow"
    )
    text = replace_once(
        text, "        final View root = binding.getRoot();",
        "        final View root = getWindow().getDecorView();",
        "attach restart handoff to Ice decor view"
    )
    text = replace_once(
        text, "                    binding.getRoot().postDelayed(this::showPostEulaFlow, 220L);",
        "                    getWindow().getDecorView().postDelayed(this::initializeLauncher, 220L);",
        "route deferred initialization to Ice decor view"
    )
    text = replace_once(
        text, "        binding.getRoot().post(this::performActualLaunch);",
        "        getWindow().getDecorView().post(this::performActualLaunch);",
        "route shortcut launch to Ice decor view"
    )

    wrappers = """    // Ice-owned UI actions. The Bedrock session itself remains behind this narrow adapter.
    public void iceLaunchGame() {
        GameVersion selected = versionManager == null ? null : versionManager.getSelectedVersion();
        if (selected != null && selected.modsDir != null) {
            try {
                if (IceCoreModInstaller.install(this, selected.modsDir)) {
                    ModManager manager = ModManager.getInstance();
                    manager.setCurrentVersion(selected);
                    manager.refreshMods();
                }
            } catch (Exception error) {
                String reason = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
                Toast.makeText(this, "Ice Core could not be installed: " + reason, Toast.LENGTH_LONG).show();
            }
        }
        launchGame();
    }
    public void iceOpenMods() { openModsFullscreen(); }
    public void iceOpenContent() { openContentManagement(); }
    public void iceSelectVersion() { showVersionSelectDialog(); }
    public void iceOpenInstanceSettings() { openInstanceSettings(); }

    public List<IceModInfo> iceGetInstalledMods() {
        GameVersion selected = versionManager == null ? null : versionManager.getSelectedVersion();
        List<IceModInfo> result = new ArrayList<>();
        if (selected == null) return result;
        for (Mod mod : ModManager.forVersion(selected).getMods()) {
            result.add(new IceModInfo(mod.getId(), mod.getDisplayName(), mod.getAuthor(),
                    mod.getVersion(), mod.getEntryPath(), mod.isEnabled()));
        }
        return result;
    }

    public void iceSetModEnabled(String modId, boolean enabled) {
        GameVersion selected = versionManager == null ? null : versionManager.getSelectedVersion();
        if (selected != null) ModManager.forVersion(selected).setModEnabled(modId, enabled);
    }

    public void iceImportLevipack() {
        if (!isVersionManagerReady()) return;
        if (iceLevipackPicker == null) {
            Toast.makeText(this, "The .levipack picker is unavailable.", Toast.LENGTH_LONG).show();
            return;
        }
        iceLevipackPicker.launch(new String[] {
                "application/zip", "application/octet-stream", "application/x-zip-compressed"
        });
    }

    private void importIceLevipack(Uri uri) {
        GameVersion selected = versionManager == null ? null : versionManager.getSelectedVersion();
        if (selected == null || selected.modsDir == null) {
            Toast.makeText(this, "Select a Minecraft instance before importing a mod.", Toast.LENGTH_LONG).show();
            return;
        }
        new Thread(() -> {
            try {
                IceLevipackImporter.Result result = IceLevipackImporter.importPackage(
                        getContentResolver(), uri, selected.modsDir, selected.versionCode, getCacheDir());
                ModManager manager = ModManager.getInstance();
                manager.setCurrentVersion(selected);
                manager.refreshMods();
                runOnUiThread(() -> Toast.makeText(this,
                        "Installed " + result.name + " " + result.version + " as " + result.id,
                        Toast.LENGTH_LONG).show());
            } catch (Exception error) {
                String reason = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
                runOnUiThread(() -> Toast.makeText(this, "Could not import .levipack: " + reason,
                        Toast.LENGTH_LONG).show());
            }
        }, "IceLevipackImport").start();
    }

"""
    text = replace_once(text, "    private void launchGame() {", wrappers + "    private void launchGame() {",
                        "Ice-owned launcher and package actions")

    splash = root / "app/src/main/java/org/levimc/launcher/ui/activities/SplashActivity.java"
    if not splash.is_file():
        raise RuntimeError(f"Missing Android splash activity: {splash}")
    splash_text = splash.read_text(encoding="utf-8")
    splash_text = replace_once(
        splash_text,
        "        binding.tvVersion.setText(getString(R.string.splash_version, BuildConfig.VERSION_NAME));",
        "        binding.imgLeaf.setImageResource(R.drawable.ic_ice_logo);\\n"
        + "        binding.tvVersion.setText(\\"ICE CLIENT  •  ANDROID\\");",
        "Ice splash logo and title"
    )
    splash.write_text(splash_text, encoding="utf-8")

    minecraft = root / "app/src/main/java/org/levimc/launcher/core/minecraft/MinecraftActivity.kt"
    if not minecraft.is_file():
        raise RuntimeError(f"Missing Bedrock game activity: {minecraft}")
    kotlin = minecraft.read_text(encoding="utf-8")
    import_anchor = "import androidx.appcompat.widget.AppCompatEditText\n"
    kotlin = replace_once(
        kotlin, import_anchor,
        import_anchor + "import com.iceclient.launcher.game.IceClientOverlay\n"
        + "import com.iceclient.launcher.game.IceNativeBridge\n",
        "Ice in-game overlay import"
    )
    start_anchor = """    private fun startInbuiltModServices() {
        overlayManager = InbuiltOverlayManager(this)
        overlayManager?.showEnabledOverlays()
    }"""
    start_replacement = """    private fun startInbuiltModServices() {
        overlayManager = InbuiltOverlayManager(this)
        overlayManager?.showEnabledOverlays()
        IceClientOverlay.attach(this)
    }"""
    kotlin = replace_once(kotlin, start_anchor, start_replacement, "Ice in-game overlay attach")
    stop_anchor = """    private fun stopInbuiltModServices() {
        overlayManager?.hideAllOverlays()
        overlayManager = null
    }"""
    stop_replacement = """    private fun stopInbuiltModServices() {
        IceClientOverlay.detach(this)
        overlayManager?.hideAllOverlays()
        overlayManager = null
    }"""
    kotlin = replace_once(kotlin, stop_anchor, stop_replacement, "Ice in-game overlay detach")
    kotlin = replace_once(kotlin, "        ModManager.enableLoadedMods()\n        trace.mark(\"Native mod enable finished\")", "        ModManager.enableLoadedMods()\n        val iceVersionDirectory = intent.getStringExtra(\"MINECRAFT_VERSION_DIR\")\n            ?.takeIf { it.isNotBlank() }\n            ?.replace(Regex(\"[^A-Za-z0-9._-]\"), \"_\")\n            ?: \"default\"\n        val iceCoreCacheLibrary = File(\n            cacheDir,\n            \"native_mods/$iceVersionDirectory/mods/ice_client_core/libice_client_core.so\"\n        )\n        if (IceNativeBridge.loadInstalledLibrary(iceCoreCacheLibrary)) {\n            trace.mark(\"Ice native bridge loaded\", iceCoreCacheLibrary.absolutePath)\n        }\n        trace.mark(\"Native mod enable finished\")", "Ice native bridge cache load")
    minecraft.write_text(kotlin, encoding="utf-8")

    activity.write_text(text, encoding="utf-8")
    print("Installed Ice-owned home UI, direct secure .levipack import, and Bedrock session bridge.")

if __name__ == "__main__":
    main()
