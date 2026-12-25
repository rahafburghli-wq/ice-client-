#!/usr/bin/env python3
"""Apply Ice branding, Android native mod loading, and LeviMC integration.

The launcher UI/game runtime starts from Xelo Client (GPL-3.0). The bundled
Android Preloader is replaced by LiteLDev/preloader-android at the pinned
commit in the build workflow. Preserve both upstream projects' notices.
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

APP_ID = "com.iceclient.bedrock"


def replace_once(data: str, old: str, new: str, label: str) -> str:
    if old not in data:
        raise RuntimeError(f"Expected {label} pattern was not found: {old!r}")
    return data.replace(old, new, 1)


def write_file(root: Path, relative: str, content: str) -> None:
    target = root / relative
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(content, encoding="utf-8")


def patch_xml_activity(manifest_path: Path) -> None:
    data = manifest_path.read_text(encoding="utf-8")
    marker = '        <activity\n            android:name=".activity.InbuiltModsActivity"'
    activity = '''        <activity
            android:name=".activity.LeviMcActivity"
            android:exported="false"
            android:screenOrientation="sensorPortrait"
            android:configChanges="keyboardHidden|orientation|screenSize|uiMode" />
'''
    data = replace_once(data, marker, activity + marker, "LeviMC activity registration")
    manifest_path.write_text(data, encoding="utf-8")


def main() -> None:
    if len(sys.argv) != 2:
        raise SystemExit("Usage: brand_ice.py <xelo-source-directory>")

    root = Path(sys.argv[1]).resolve()
    gradle_file = root / "app" / "build.gradle"
    strings_file = root / "app" / "src" / "main" / "res" / "values" / "strings.xml"
    manifest_file = root / "app" / "src" / "main" / "AndroidManifest.xml"
    settings_file = root / "settings.gradle"
    modules_file = root / "app" / "src" / "main" / "java" / "com" / "origin" / "launcher" / "fragments" / "ModulesFragment.java"
    minecraft_activity = root / "app" / "src" / "main" / "java" / "com" / "origin" / "launcher" / "Launcher" / "MinecraftActivity.kt"

    for required in (gradle_file, strings_file, manifest_file, settings_file, modules_file, minecraft_activity):
        if not required.is_file():
            raise RuntimeError(f"Expected upstream file missing: {required}")

    # Give the derivative its own Android package ID. Keep Java/Kotlin namespace
    # packages unchanged because the Preloader's exported JNI names depend on them.
    gradle = gradle_file.read_text(encoding="utf-8")
    gradle = replace_once(gradle, 'applicationId "com.origin.launcher"',
                          f'applicationId "{APP_ID}"', "applicationId")
    gradle = replace_once(gradle, 'versionCode 16', 'versionCode 2', "versionCode")
    gradle = replace_once(gradle, 'versionName "1.6"', 'versionName "0.2.0"', "versionName")
    gradle = gradle.replace('        applicationIdSuffix ".beta"\n', "")
    gradle = gradle.replace('        versionNameSuffix "-beta"\n', "")
    gradle_file.write_text(gradle, encoding="utf-8")

    # Ice-visible launcher identity. Keep upstream contributor and license credit.
    strings = strings_file.read_text(encoding="utf-8")
    replacements = {
        "app_name": "Ice Client",
        "xeloversion": "Ice Client v0.2.0",
        "welcome": "Ice Client - Minecraft Bedrock Client",
    }
    for key, value in replacements.items():
        pattern = re.compile(r'(<string\s+name="' + re.escape(key) + r'">)(.*?)(</string>)', re.S)
        strings, count = pattern.subn(lambda m: m.group(1) + value + m.group(3), strings, count=1)
        if count != 1:
            # Not all forks have the same optional version string key.
            if key == "xeloversion":
                continue
            raise RuntimeError(f"Could not locate Android string resource {key!r}")
    strings_file.write_text(strings, encoding="utf-8")

    settings = settings_file.read_text(encoding="utf-8")
    settings = settings.replace('rootProject.name = "mbloader"',
                                'rootProject.name = "IceClient"')

    # Maven Central returned HTTP 429 for many Android/Kotlin build artifacts
    # in GitHub Actions. Put Google's documented GCS Maven Central mirror
    # before Maven Central in both plugin and dependency repository lists.
    # Keep Maven Central as a fallback and retain JitPack + LeviMC repositories.
    mirror = 'maven { url "https://maven-central.storage-download.googleapis.com/maven2/" }'
    settings = settings.replace("mavenCentral()", mirror + "\\n        mavenCentral()")
    settings = settings.replace(
        "repositoriesMode.set(RepositoriesMode.PREFER_PROJECT)",
        "repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)"
    )
    jitpack_marker = 'maven{url "https://repo.opencollab.dev/maven-releases"}'
    if jitpack_marker in settings and "https://jitpack.io" not in settings:
        settings = settings.replace(
            jitpack_marker,
            jitpack_marker + '\\n        maven { url "https://jitpack.io" }'
        )
    if settings.count(mirror) < 2:
        raise RuntimeError("Maven Central mirror was not added to both Gradle repository blocks")
    settings_file.write_text(settings, encoding="utf-8")

    # Add a first-class LeviMC row in the Modules section.
    modules = modules_file.read_text(encoding="utf-8")
    if "LeviMcActivity" not in modules:
        import_marker = "import com.origin.launcher.activity.InbuiltModsActivity;"
        modules = replace_once(
            modules, import_marker,
            import_marker + "\nimport com.origin.launcher.activity.LeviMcActivity;",
            "LeviMC activity import"
        )
    if '"levimc_entry"' not in modules:
        touch_marker = '''            moduleItems.add(new ModuleItem(
                    "Touch Modules",
                    "Manage Xelo touch mods (AutoSprint, Quick Drop, etc.)",
                    "inbuilt_mods_entry"
            ));'''
        modules = replace_once(
            modules, touch_marker,
            '''            moduleItems.add(new ModuleItem(
                    "LeviMC Mods",
                    "Browse Android-compatible mods and import .levipack packages",
                    "levimc_entry"
            ));

''' + touch_marker,
            "LeviMC module entry"
        )
    old_branch = '''        if (module.getConfigKey().equals("inbuilt_mods_entry")) {'''
    new_branch = '''        if (module.getConfigKey().equals("inbuilt_mods_entry")
                || module.getConfigKey().equals("levimc_entry")) {'''
    modules = replace_once(modules, old_branch, new_branch, "LeviMC module card")
    old_click = '''            moduleCard.setOnClickListener(v -> {
                Intent intent = new Intent(requireContext(), InbuiltModsActivity.class);
                startActivity(intent);
            });'''
    new_click = '''            moduleCard.setOnClickListener(v -> {
                Class<?> target = module.getConfigKey().equals("levimc_entry")
                        ? LeviMcActivity.class : InbuiltModsActivity.class;
                startActivity(new Intent(requireContext(), target));
            });'''
    modules = replace_once(modules, old_click, new_click, "LeviMC module navigation")
    modules_file.write_text(modules, encoding="utf-8")

    # Add a search field to the existing in-game mod menu. The upstream adapter
    # already provides the toggle controls; this adds filtering within each tab.
    menu_layout_file = root / "app" / "src" / "main" / "res" / "layout" / "dialog_mod_menu.xml"
    menu_dialog_file = root / "app" / "src" / "main" / "java" / "com" / "origin" / "launcher" / "dialogs" / "ModMenuDialog.java"
    if not menu_layout_file.is_file() or not menu_dialog_file.is_file():
        raise RuntimeError("Expected in-game mod menu sources were not found")
    menu_layout = menu_layout_file.read_text(encoding="utf-8")
    menu_layout = menu_layout.replace('android:text="Xelo Client"', 'android:text="Ice Client"')
    recycler_marker = '''            <androidx.recyclerview.widget.RecyclerView
                android:id="@+id/mod_recycler_view"'''
    search_view = '''            <EditText
                android:id="@+id/mod_menu_search"
                android:layout_width="match_parent"
                android:layout_height="40dp"
                android:layout_marginBottom="8dp"
                android:background="@drawable/recycler_stroke"
                android:hint="Search modules"
                android:inputType="text"
                android:singleLine="true"
                android:paddingStart="10dp"
                android:paddingEnd="10dp"
                android:textColor="@color/onSurface"
                android:textColorHint="@color/onSurfaceVariant"
                android:textSize="13sp" />

'''
    if "mod_menu_search" not in menu_layout:
        menu_layout = replace_once(menu_layout, recycler_marker, search_view + recycler_marker,
                                   "in-game menu search field")
    menu_layout_file.write_text(menu_layout, encoding="utf-8")

    menu_dialog = menu_dialog_file.read_text(encoding="utf-8")
    if "mod_menu_search" not in menu_dialog:
        menu_dialog = replace_once(
            menu_dialog,
            "import android.view.Window;",
            "import android.view.Window;\nimport android.text.Editable;\nimport android.text.TextWatcher;\nimport android.widget.EditText;",
            "mod menu search imports"
        )
        menu_dialog = replace_once(
            menu_dialog,
            "import java.util.List;",
            "import java.util.List;\nimport java.util.Locale;",
            "mod menu locale import"
        )
        menu_dialog = replace_once(
            menu_dialog,
            "    private List<ModMenuAdapter.ModEntry> qolMods;",
            "    private List<ModMenuAdapter.ModEntry> qolMods;\n    private List<ModMenuAdapter.ModEntry> activeTabMods;\n    private EditText searchInput;",
            "mod menu search state"
        )
        menu_dialog = replace_once(
            menu_dialog,
            "        recyclerView.setAdapter(new ModMenuAdapter(utilityMods, modManager));",
            """        searchInput = dialog.findViewById(R.id.mod_menu_search);
        activeTabMods = utilityMods;
        recyclerView.setAdapter(new ModMenuAdapter(utilityMods, modManager));
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                updateSearchResults();
            }
            @Override public void afterTextChanged(Editable editable) {}
        });""",
            "mod menu search listener"
        )
        menu_dialog = replace_once(
            menu_dialog,
            "                recyclerView.setAdapter(new ModMenuAdapter(tabData.get(index), modManager));",
            "                activeTabMods = tabData.get(index);\n                updateSearchResults();",
            "mod menu tab search refresh"
        )
        method_marker = "    private void applyTabColors(LinearLayout tab, int textColor, boolean selected) {"
        search_method = """    private void updateSearchResults() {
        if (recyclerView == null || activeTabMods == null) return;
        String query = searchInput == null ? "" : searchInput.getText().toString().trim().toLowerCase(Locale.ROOT);
        List<ModMenuAdapter.ModEntry> filtered = new ArrayList<>();
        for (ModMenuAdapter.ModEntry entry : activeTabMods) {
            if (query.isEmpty()
                    || entry.modName.toLowerCase(Locale.ROOT).contains(query)
                    || entry.modId.toLowerCase(Locale.ROOT).contains(query)) {
                filtered.add(entry);
            }
        }
        recyclerView.setAdapter(new ModMenuAdapter(filtered, modManager));
    }

"""
        menu_dialog = replace_once(menu_dialog, method_marker, search_method + method_marker,
                                   "mod menu search method")
    menu_dialog_file.write_text(menu_dialog, encoding="utf-8")

    patch_xml_activity(manifest_file)

    # unpaircore included old Preloader headers from a lowercase source path.
    # Point it directly at the compatibility shims in the new Preloader include tree.
    unpair_cmake_file = root / "app" / "src" / "main" / "cpp" / "unpaircore" / "CMakeLists.txt"
    unpair_cmake = unpair_cmake_file.read_text(encoding="utf-8")
    if "${CMAKE_SOURCE_DIR}/Preloader/include" not in unpair_cmake:
        unpair_cmake = replace_once(
            unpair_cmake,
            "        src\n        ${CMAKE_SOURCE_DIR}/preloader/src",
            "        src\n        ${CMAKE_SOURCE_DIR}/Preloader/include\n        ${CMAKE_SOURCE_DIR}/preloader/src",
            "unpaircore Preloader compatibility include path"
        )
    unpair_cmake_file.write_text(unpair_cmake, encoding="utf-8")

    # The original Xelo submodule uses an older loader API. Keep the project
    # build path stable but point the source bundle at LeviMC's Android API.
    gitmodules = root / ".gitmodules"
    if gitmodules.is_file():
        gitdata = gitmodules.read_text(encoding="utf-8")
        gitdata = gitdata.replace(
            "https://github.com/Viablecobra/Preloader.git",
            "https://github.com/LiteLDev/preloader-android.git"
        )
        gitmodules.write_text(gitdata, encoding="utf-8")

    # Xelo's unpaircore consumes three legacy header names. The Android
    # Preloader keeps the corresponding implementation under memory/*.hpp;
    # these thin aliases preserve those call sites without duplicating hooks.
    write_file(root, "app/src/main/cpp/Preloader/include/pl/Hook.h", r'''#pragma once
#include "pl/memory/Hook.hpp"

namespace pl::hook {
using Priority = pl::memory::HookPriority;
inline int pl_hook(pl::memory::FuncPtr target, pl::memory::FuncPtr detour,
                   pl::memory::FuncPtr *original, Priority priority) {
    return pl::memory::hook(target, detour, original, priority);
}
inline bool pl_unhook(pl::memory::FuncPtr target, pl::memory::FuncPtr detour) {
    return pl::memory::unhook(target, detour);
}
} // namespace pl::hook
''')
    write_file(root, "app/src/main/cpp/Preloader/include/pl/Signature.h", r'''#pragma once
#include <cstdint>
#include "pl/memory/Signature.hpp"

namespace pl::signature {
inline uintptr_t pl_resolve_signature(const char *signature, const char *moduleName) {
    if (!signature || !moduleName) return 0;
    return pl::memory::resolveSignature(signature, moduleName);
}
} // namespace pl::signature
''')
    write_file(root, "app/src/main/cpp/Preloader/include/pl/Logger.h", r'''#pragma once
#include "pl/Logger.hpp"
''')

    # Xelo's bundled FPS, Zoom, and motion-blur sources still call the old
    # Gloss API directly. The Android Preloader now owns GlossHook internally
    # and exports pl::memory::hook; route these consumers through that API.
    # This avoids depending on private Preloader source headers or duplicating
    # GlossHook static state in the overlay libraries.
    zoom_file = root / "app" / "src" / "main" / "cpp" / "XeloOverlay" / "src" / "zoom" / "zoom.cpp"
    zoom = zoom_file.read_text(encoding="utf-8")
    zoom = replace_once(zoom, '#include "pl/Gloss.h"\n', "",
                        "Zoom legacy Gloss include")
    zoom = replace_once(zoom, "    GlossInit(true);\n", "",
                        "Zoom redundant Gloss initialization")
    zoom_file.write_text(zoom, encoding="utf-8")

    fps_file = root / "app" / "src" / "main" / "cpp" / "XeloOverlay" / "src" / "counter" / "fps.cpp"
    fps = fps_file.read_text(encoding="utf-8")
    fps = replace_once(
        fps, '#include "pl/Gloss.h"',
        '#include <dlfcn.h>\n#include "pl/memory/Hook.hpp"',
        "FPS modern Preloader hook include"
    )
    fps = replace_once(
        fps, "static EGLBoolean (*g_orig_eglSwapBuffers)(EGLDisplay, EGLSurface) = nullptr;\n",
        "static EGLBoolean (*g_orig_eglSwapBuffers)(EGLDisplay, EGLSurface) = nullptr;\nstatic void *g_eglHandle = nullptr;\n",
        "FPS EGL library handle state"
    )
    fps = replace_once(
        fps,
        '''static bool hookEglSwapBuffers() {
    GHandle hEGL = GlossOpen("libEGL.so");
    if (!hEGL) {
        LOGE("Failed to open libEGL.so");
        return false;
    }

    void* swap = (void*)GlossSymbol(hEGL, "eglSwapBuffers", nullptr);
    if (!swap) {
        LOGE("Failed to find eglSwapBuffers");
        return false;
    }

    GHook h = GlossHook(swap, (void*)hook_eglSwapBuffers, (void**)&g_orig_eglSwapBuffers);
    if (!h) {
        LOGE("Failed to hook eglSwapBuffers");
        return false;
    }

    LOGI("Successfully hooked eglSwapBuffers");
    return true;
}

extern "C" {''',
        '''static bool hookEglSwapBuffers() {
    g_eglHandle = dlopen("libEGL.so", RTLD_NOW | RTLD_NOLOAD);
    if (!g_eglHandle) {
        g_eglHandle = dlopen("libEGL.so", RTLD_NOW);
    }
    if (!g_eglHandle) {
        LOGE("Failed to open libEGL.so");
        return false;
    }

    void *swap = dlsym(g_eglHandle, "eglSwapBuffers");
    if (!swap) {
        LOGE("Failed to find eglSwapBuffers");
        return false;
    }

    if (pl::memory::hook(
            swap,
            reinterpret_cast<void *>(hook_eglSwapBuffers),
            reinterpret_cast<void **>(&g_orig_eglSwapBuffers)) != 0) {
        LOGE("Failed to hook eglSwapBuffers");
        return false;
    }

    LOGI("Successfully hooked eglSwapBuffers");
    return true;
}

extern "C" {''',
        "FPS Gloss calls migrated to Preloader hook API"
    )
    fps = replace_once(fps, "    GlossInit(true);\n\n", "",
                       "FPS redundant Gloss initialization")
    if "Gloss" in fps:
        raise RuntimeError("FPS source still depends on legacy Gloss API")
    fps_file.write_text(fps, encoding="utf-8")

    motion_blur_file = root / "app" / "src" / "main" / "cpp" / "xelo_motion_blur" / "src" / "main.cpp"
    motion_blur = motion_blur_file.read_text(encoding="utf-8")
    motion_blur = replace_once(
        motion_blur,
        '#include "pl/Hook.h"\n#include "pl/Gloss.h"',
        '#include "pl/memory/Hook.hpp"',
        "motion-blur modern Preloader hook include"
    )
    motion_blur = replace_once(
        motion_blur,
        '''static void* mainthread(void*) {
    sleep(3);
    GlossInit(true);
    GHandle hegl = GlossOpen("libEGL.so");

    if (hegl) {
        void* swap = (void*)GlossSymbol(hegl, "eglSwapBuffers", nullptr);
        if (swap) GlossHook(swap, (void*)hook_eglswapbuffers, (void**)&orig_eglswapbuffers);
    }

    return nullptr;
}''',
        '''static void* mainthread(void*) {
    sleep(3);
    void *eglHandle = dlopen("libEGL.so", RTLD_NOW | RTLD_NOLOAD);
    if (!eglHandle) {
        eglHandle = dlopen("libEGL.so", RTLD_NOW);
    }

    if (eglHandle) {
        void *swap = dlsym(eglHandle, "eglSwapBuffers");
        if (swap) {
            pl::memory::hook(
                swap,
                reinterpret_cast<void *>(hook_eglswapbuffers),
                reinterpret_cast<void **>(&orig_eglswapbuffers));
        }
    }

    return nullptr;
}''',
        "motion-blur Gloss calls migrated to Preloader hook API"
    )
    if "Gloss" in motion_blur:
        raise RuntimeError("Motion-blur source still depends on legacy Gloss API")
    motion_blur_file.write_text(motion_blur, encoding="utf-8")

    # Route each launched Minecraft instance through the standalone Android
    # Preloader bridge. Xelo already loads libpreloader.so and the selected
    # Minecraft runtime before Mojang's Activity initializes.
    activity = minecraft_activity.read_text(encoding="utf-8")
    activity = replace_once(
        activity,
        '    private var overlayManager: InbuiltOverlayManager? = null',
        '    private var overlayManager: InbuiltOverlayManager? = null\n    private var selectedLaunchVersion: GameVersion? = null',
        "selected Minecraft version field"
    )
    version_end = '''            } else {
                null
            }

            gameManager = GamePackageManager.getInstance(applicationContext, version)'''
    activity = replace_once(
        activity, version_end,
        '''            } else {
                null
            }
            selectedLaunchVersion = version

            gameManager = GamePackageManager.getInstance(applicationContext, version)''',
        "selected Minecraft version capture"
    )
    game_load = '''            if (!gameManager.loadLibrary("minecraftpe")) {
                throw RuntimeException("Failed to load libminecraftpe.so")
            }'''
    activity = replace_once(
        activity, game_load,
        game_load + '''
            IceNativeModLoader.loadAndEnable(this, selectedLaunchVersion)''',
        "native mod load before Minecraft initialization"
    )
    activity = replace_once(
        activity,
        '''        MinecraftActivityState.onDestroyed()
        stopInbuiltModServices()''',
        '''        MinecraftActivityState.onDestroyed()
        IceNativeModLoader.disableAndUnload()
        stopInbuiltModServices()''',
        "native mod unload on game exit"
    )
    minecraft_activity.write_text(activity, encoding="utf-8")

    # The official Preloader JNI exports resolve these exact package/class/method
    # names. Mod is deliberately a small carrier: the current Preloader reads the
    # manifest and mod root itself during nativeLoadMod.
    write_file(root, "app/src/main/java/org/levimc/launcher/core/mods/Mod.java", r'''package org.levimc.launcher.core.mods;

/** JNI descriptor required by LiteLDev/preloader-android. */
public final class Mod {
    public Mod() {}
}
''')
    write_file(root, "app/src/main/java/org/levimc/launcher/core/mods/ModManager.java", r'''package org.levimc.launcher.core.mods;

/**
 * Narrow Java bridge for the official Android Preloader lifecycle API.
 * Keep this class and Mod's package/signatures in sync with PreLoader.cpp.
 */
public final class ModManager {
    private ModManager() {}

    public static native boolean nativeLoadMod(String libPath, Mod mod);
    public static native boolean nativeLoadMod(String libPath, String modRootPath, Mod mod);
    public static native void nativeEnableLoadedMods();
    public static native void nativeDisableAndUnloadLoadedMods();
}
''')

    write_file(root, "app/src/main/java/com/origin/launcher/Launcher/IceNativeModLoader.java", r'''package com.origin.launcher.Launcher;

import android.content.Context;
import android.os.Build;
import android.util.Log;

import com.origin.launcher.versions.GameVersion;
import org.json.JSONArray;
import org.json.JSONObject;
import org.levimc.launcher.core.mods.Mod;
import org.levimc.launcher.core.mods.ModManager;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class IceNativeModLoader {
    private static final String TAG = "IceNativeModLoader";
    private static final long MAX_ARCHIVE_BYTES = 192L * 1024L * 1024L;
    private static final int MAX_ZIP_ENTRIES = 6000;
    private static boolean enabledInProcess;
    private static int loadedCount;

    private IceNativeModLoader() {}

    public static synchronized int loadAndEnable(Context context, GameVersion version) {
        if (enabledInProcess || context == null || version == null || version.modsDir == null) return loadedCount;
        File modsDir = version.modsDir;
        if (!modsDir.isDirectory()) return 0;

        File cacheRoot = new File(context.getCodeCacheDir(), "ice_native_mods");
        if (!cacheRoot.exists() && !cacheRoot.mkdirs()) {
            Log.e(TAG, "Could not create private native-mod cache: " + cacheRoot);
            return 0;
        }

        int loaded = 0;
        File[] folders = modsDir.listFiles(File::isDirectory);
        if (folders == null) return 0;

        for (File modRoot : folders) {
            try {
                File manifestFile = new File(modRoot, "manifest.json");
                if (!manifestFile.isFile()) continue;
                JSONObject manifest = readManifest(manifestFile);
                if (!isNativeManifest(manifest)) continue;
                String modName = safeModName(manifest.optString("name", modRoot.getName()));
                String entry = manifest.optString("entry", "").trim();
                if (entry.isEmpty() || !isSafeRelativePath(entry)) {
                    Log.w(TAG, "Skipping " + modName + ": invalid entry path");
                    continue;
                }
                if (!isMinecraftCompatible(manifest.optJSONArray("minecraft_versions"), version.versionCode)) {
                    Log.i(TAG, "Skipping " + modName + ": incompatible with Minecraft " + version.versionCode);
                    continue;
                }

                File library = childFile(modRoot, entry);
                if (!library.isFile() || !library.getName().toLowerCase(Locale.ROOT).endsWith(".so")) {
                    Log.w(TAG, "Skipping " + modName + ": native entry file is missing");
                    continue;
                }
                if (!isArm64Elf(library)) {
                    Log.w(TAG, "Skipping " + modName + ": entry is not an Android ARM64 ELF library");
                    continue;
                }

                // Shared storage is commonly mounted noexec on Android. Stage the
                // entire package into the app-private code cache before dlopen.
                File cachedRoot = new File(cacheRoot, modName);
                deleteRecursively(cachedRoot);
                copyRecursively(modRoot, cachedRoot);
                File cachedLibrary = childFile(cachedRoot, entry);
                if (!cachedLibrary.isFile() || !isArm64Elf(cachedLibrary)) {
                    Log.w(TAG, "Skipping " + modName + ": private cache copy failed validation");
                    continue;
                }
                if (!cachedLibrary.canRead()) cachedLibrary.setReadable(true, true);
                if (cachedLibrary.canWrite()) cachedLibrary.setReadOnly();

                boolean ok = ModManager.nativeLoadMod(
                        cachedLibrary.getAbsolutePath(),
                        modRoot.getAbsolutePath(),
                        new Mod()
                );
                if (ok) {
                    loaded++;
                    Log.i(TAG, "Loaded native mod " + modName);
                } else {
                    Log.e(TAG, "Preloader rejected native mod " + modName);
                }
            } catch (Throwable error) {
                Log.e(TAG, "Unable to load native mod from " + modRoot, error);
            }
        }

        if (loaded > 0) {
            try {
                ModManager.nativeEnableLoadedMods();
                enabledInProcess = true;
                loadedCount = loaded;
            } catch (Throwable error) {
                Log.e(TAG, "Preloader failed to enable native mods", error);
                try { ModManager.nativeDisableAndUnloadLoadedMods(); } catch (Throwable ignored) {}
                loaded = 0;
            }
        }
        return loaded;
    }

    public static synchronized void disableAndUnload() {
        if (!enabledInProcess) return;
        try {
            ModManager.nativeDisableAndUnloadLoadedMods();
        } catch (Throwable error) {
            Log.e(TAG, "Preloader failed to unload native mods", error);
        } finally {
            enabledInProcess = false;
            loadedCount = 0;
        }
    }

    public static String importPackage(Context context, InputStream archive, String fileName,
                                       GameVersion version) throws IOException {
        if (version == null || version.modsDir == null) {
            throw new IOException("Select a Minecraft version before importing a mod.");
        }
        if (!Build.SUPPORTED_ABIS[0].equals("arm64-v8a")) {
            throw new IOException("This Ice build currently imports Android ARM64 native mods only.");
        }

        File tempRoot = new File(context.getCacheDir(), "ice-mod-import-" + UUID.randomUUID());
        if (!tempRoot.mkdirs()) throw new IOException("Could not create temporary import folder.");

        try {
            extractArchive(archive, tempRoot);
            List<File> manifests = findNativeManifests(tempRoot, 4);
            if (manifests.isEmpty()) {
                throw new IOException("This archive has no Android native mod manifest.json. A lip.toml modpack needs the full lip package engine and cannot be imported as a single .mcmod.");
            }

            List<PreparedMod> prepared = new ArrayList<>();
            for (File manifestFile : manifests) {
                JSONObject manifest = readManifest(manifestFile);
                if (!isNativeManifest(manifest)) continue;
                String name = safeModName(manifest.optString("name", manifestFile.getParentFile().getName()));
                String entry = manifest.optString("entry", "").trim();
                if (entry.isEmpty() || !isSafeRelativePath(entry)) {
                    throw new IOException("Mod " + name + " has an invalid native entry path.");
                }
                if (!isMinecraftCompatible(manifest.optJSONArray("minecraft_versions"), version.versionCode)) {
                    throw new IOException("Mod " + name + " does not declare compatibility with Minecraft " + version.versionCode + ".");
                }
                File modRoot = manifestFile.getParentFile();
                File library = childFile(modRoot, entry);
                if (!library.isFile() || !library.getName().toLowerCase(Locale.ROOT).endsWith(".so")) {
                    throw new IOException("Mod " + name + " is missing its ARM64 .so entry.");
                }
                if (!isArm64Elf(library)) {
                    throw new IOException("Mod " + name + " does not contain an Android ARM64 native library.");
                }
                prepared.add(new PreparedMod(name, modRoot));
            }

            if (prepared.isEmpty()) {
                throw new IOException("No preload-native mods were found in this archive.");
            }

            File modsDir = version.modsDir;
            if (!modsDir.exists() && !modsDir.mkdirs()) {
                throw new IOException("Could not create this instance's mods directory.");
            }

            List<String> installed = new ArrayList<>();
            for (PreparedMod item : prepared) {
                installModDirectory(item.source, new File(modsDir, item.name));
                installed.add(item.name);
            }
            return "Imported " + String.join(", ", installed) + ". Restart Minecraft to load the mods.";
        } finally {
            deleteRecursively(tempRoot);
        }
    }

    public static List<String> listInstalledMods(GameVersion version) {
        List<String> result = new ArrayList<>();
        if (version == null || version.modsDir == null || !version.modsDir.isDirectory()) return result;
        File[] folders = version.modsDir.listFiles(File::isDirectory);
        if (folders == null) return result;
        for (File folder : folders) {
            File manifest = new File(folder, "manifest.json");
            if (!manifest.isFile()) continue;
            try {
                JSONObject json = readManifest(manifest);
                if (isNativeManifest(json)) {
                    result.add(json.optString("name", folder.getName()) + "  ·  " + json.optString("version", "unknown"));
                }
            } catch (Exception ignored) {}
        }
        return result;
    }

    private static final class PreparedMod {
        final String name;
        final File source;
        PreparedMod(String name, File source) { this.name = name; this.source = source; }
    }

    private static void extractArchive(InputStream input, File root) throws IOException {
        String rootPath = root.getCanonicalPath() + File.separator;
        long totalBytes = 0;
        int entryCount = 0;
        try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(input))) {
            ZipEntry entry;
            byte[] buffer = new byte[32768];
            while ((entry = zip.getNextEntry()) != null) {
                if (++entryCount > MAX_ZIP_ENTRIES) throw new IOException("Archive contains too many files.");
                String name = entry.getName().replace('\\', '/');
                if (name.isEmpty() || name.startsWith("/") || name.matches("^[A-Za-z]:.*")) {
                    throw new IOException("Archive contains an unsafe path.");
                }
                for (String part : name.split("/")) {
                    if ("..".equals(part)) throw new IOException("Archive contains a path traversal entry.");
                }
                File target = new File(root, name);
                String canonical = target.getCanonicalPath();
                if (!canonical.startsWith(rootPath) && !canonical.equals(root.getCanonicalPath())) {
                    throw new IOException("Archive contains an unsafe path.");
                }
                if (entry.isDirectory()) {
                    if (!target.exists() && !target.mkdirs()) throw new IOException("Could not create an archive folder.");
                    continue;
                }
                File parent = target.getParentFile();
                if (parent != null && !parent.exists() && !parent.mkdirs()) throw new IOException("Could not create an archive folder.");
                try (BufferedOutputStream out = new BufferedOutputStream(new FileOutputStream(target))) {
                    int read;
                    while ((read = zip.read(buffer)) != -1) {
                        totalBytes += read;
                        if (totalBytes > MAX_ARCHIVE_BYTES) throw new IOException("Unpacked mod archive is too large.");
                        out.write(buffer, 0, read);
                    }
                }
            }
        }
    }

    private static List<File> findNativeManifests(File folder, int remainingDepth) {
        List<File> found = new ArrayList<>();
        File manifest = new File(folder, "manifest.json");
        if (manifest.isFile()) {
            try {
                if (isNativeManifest(readManifest(manifest))) {
                    found.add(manifest);
                    return found;
                }
            } catch (Exception ignored) {}
        }
        if (remainingDepth <= 0) return found;
        File[] children = folder.listFiles(File::isDirectory);
        if (children == null) return found;
        for (File child : children) found.addAll(findNativeManifests(child, remainingDepth - 1));
        return found;
    }

    private static JSONObject readManifest(File file) throws IOException {
        long length = file.length();
        if (length <= 0 || length > 1024 * 1024) throw new IOException("Mod manifest is empty or too large.");
        byte[] data;
        try (FileInputStream in = new FileInputStream(file)) {
            data = new byte[(int) length];
            int offset = 0;
            while (offset < data.length) {
                int count = in.read(data, offset, data.length - offset);
                if (count < 0) break;
                offset += count;
            }
            if (offset != data.length) throw new IOException("Could not read the full mod manifest.");
        }
        try {
            return new JSONObject(new String(data, StandardCharsets.UTF_8));
        } catch (Exception error) {
            throw new IOException("Invalid mod manifest.json.", error);
        }
    }

    private static boolean isNativeManifest(JSONObject manifest) {
        return "preload-native".equalsIgnoreCase(manifest.optString("type", ""));
    }

    private static String safeModName(String name) throws IOException {
        String value = name == null ? "" : name.trim();
        if (!value.matches("[A-Za-z0-9._-]{1,80}") || ".".equals(value) || "..".equals(value)) {
            throw new IOException("Mod manifest has an unsafe or missing name.");
        }
        return value;
    }

    private static boolean isSafeRelativePath(String path) {
        if (path.startsWith("/") || path.matches("^[A-Za-z]:.*")) return false;
        for (String part : path.replace('\\', '/').split("/")) if ("..".equals(part)) return false;
        return true;
    }

    private static File childFile(File root, String relative) throws IOException {
        File result = new File(root, relative.replace('\\', '/'));
        String rootPath = root.getCanonicalPath() + File.separator;
        if (!result.getCanonicalPath().startsWith(rootPath)) throw new IOException("Native entry escapes its mod directory.");
        return result;
    }

    private static boolean isArm64Elf(File library) {
        byte[] header = new byte[20];
        try (FileInputStream input = new FileInputStream(library)) {
            int offset = 0;
            while (offset < header.length) {
                int count = input.read(header, offset, header.length - offset);
                if (count < 0) return false;
                offset += count;
            }
            if (header[0] != 0x7f || header[1] != 'E' || header[2] != 'L' || header[3] != 'F') return false;
            if (header[4] != 2 || header[5] != 1) return false;
            return (ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN).getShort(18) & 0xffff) == 183;
        } catch (IOException error) {
            return false;
        }
    }

    private static boolean isMinecraftCompatible(JSONArray patterns, String minecraftVersion) {
        if (patterns == null || patterns.length() == 0) return true;
        boolean sawValue = false;
        for (int i = 0; i < patterns.length(); i++) {
            String pattern = patterns.optString(i, "").trim();
            if (pattern.isEmpty()) continue;
            sawValue = true;
            if ("*".equals(pattern) || minecraftVersion.equals(pattern)) return true;
            if (pattern.endsWith(".*") && minecraftVersion.startsWith(pattern.substring(0, pattern.length() - 1))) return true;
            if (pattern.startsWith(">=") && compareVersions(minecraftVersion, pattern.substring(2).trim()) >= 0) return true;
        }
        return !sawValue;
    }

    private static int compareVersions(String left, String right) {
        try {
            String[] a = left.split("\\.");
            String[] b = right.split("\\.");
            for (int i = 0; i < Math.max(a.length, b.length); i++) {
                long x = i < a.length ? Long.parseLong(a[i]) : 0;
                long y = i < b.length ? Long.parseLong(b[i]) : 0;
                if (x != y) return Long.compare(x, y);
            }
            return 0;
        } catch (Exception error) {
            return -1;
        }
    }

    private static void installModDirectory(File source, File destination) throws IOException {
        File parent = destination.getParentFile();
        if (parent == null || (!parent.exists() && !parent.mkdirs())) throw new IOException("Could not prepare mod directory.");
        File temporary = new File(parent, "." + destination.getName() + ".ice-importing");
        File backup = new File(parent, "." + destination.getName() + ".ice-backup");
        deleteRecursively(temporary);
        deleteRecursively(backup);
        copyRecursively(source, temporary);
        if (destination.exists() && !destination.renameTo(backup)) {
            deleteRecursively(temporary);
            throw new IOException("Could not replace existing mod " + destination.getName() + ".");
        }
        if (!temporary.renameTo(destination)) {
            if (backup.exists()) backup.renameTo(destination);
            deleteRecursively(temporary);
            throw new IOException("Could not finish installing mod " + destination.getName() + ".");
        }
        deleteRecursively(backup);
    }

    private static void copyRecursively(File source, File destination) throws IOException {
        if (source.isDirectory()) {
            if (!destination.exists() && !destination.mkdirs()) throw new IOException("Could not create mod folder.");
            File[] children = source.listFiles();
            if (children == null) throw new IOException("Could not read mod folder.");
            for (File child : children) copyRecursively(child, new File(destination, child.getName()));
        } else {
            File parent = destination.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) throw new IOException("Could not create mod folder.");
            try (InputStream in = new FileInputStream(source);
                 BufferedOutputStream out = new BufferedOutputStream(new FileOutputStream(destination))) {
                byte[] buffer = new byte[32768];
                int count;
                while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
            }
        }
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) deleteRecursively(child);
        }
        file.delete();
    }
}
''')

    write_file(root, "app/src/main/java/com/origin/launcher/activity/LeviMcActivity.java", r'''package com.origin.launcher.activity;

import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.OpenableColumns;
import android.view.View;
import android.webkit.DownloadListener;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.origin.launcher.Launcher.IceNativeModLoader;
import com.origin.launcher.R;
import com.origin.launcher.versions.GameVersion;
import com.origin.launcher.versions.VersionManager;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

public final class LeviMcActivity extends AppCompatActivity {
    private static final String CATALOG_URL = "https://levimc.org/mods/";
    private WebView webView;
    private TextView status;
    private String loadedCatalogVersion = "";
    private long activeDownloadId = -1L;
    private boolean receiverRegistered;
    private final ActivityResultLauncher<String[]> packagePicker =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) importUri(uri, displayName(uri));
            });

    private final BroadcastReceiver downloadReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            long id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L);
            if (id == activeDownloadId) finishDownload(id);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        buildScreen();
        registerDownloadReceiver();
        updateVersionStatus();
        loadedCatalogVersion = selectedVersion() == null ? "" : selectedVersion().versionCode;
        webView.loadUrl(buildCatalogUrl());
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF101418);
        int pad = dp(12);
        root.setPadding(pad, pad, pad, 0);

        TextView title = new TextView(this);
        title.setText("LeviMC Mods");
        title.setTextColor(0xFFF5F7FA);
        title.setTextSize(23);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title);

        status = new TextView(this);
        status.setTextColor(0xFFB7C3D0);
        status.setTextSize(12);
        status.setPadding(0, dp(5), 0, dp(8));
        root.addView(status);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);

        MaterialButton importButton = new MaterialButton(this);
        importButton.setText("Import LeviPack");
        importButton.setAllCaps(false);
        importButton.setOnClickListener(v -> packagePicker.launch(
                new String[]{"application/zip", "application/octet-stream", "*/*"}));
        actions.addView(importButton, new LinearLayout.LayoutParams(0, dp(48), 1f));

        MaterialButton installedButton = new MaterialButton(this);
        installedButton.setText("Installed Mods");
        installedButton.setAllCaps(false);
        installedButton.setOnClickListener(v -> showInstalledMods());
        LinearLayout.LayoutParams installedParams = new LinearLayout.LayoutParams(0, dp(48), 1f);
        installedParams.setMarginStart(dp(8));
        actions.addView(installedButton, installedParams);
        root.addView(actions);

        webView = new WebView(this);
        webView.setBackgroundColor(0xFF101418);
        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setDomStorageEnabled(true);
        webView.getSettings().setLoadWithOverviewMode(true);
        webView.getSettings().setUseWideViewPort(true);
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient());
        webView.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) ->
                startDownload(url, userAgent, contentDisposition, mimeType));
        root.addView(webView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    private void updateVersionStatus() {
        GameVersion version = selectedVersion();
        String versionText = version == null ? "No Minecraft instance selected"
                : "Minecraft " + version.versionCode;
        status.setText(versionText + "  ·  Android ARM64\nShowing client-side catalogue results for the selected game version. Before downloading, verify the package's lip.toml includes a client entry for platform android-arm64. The website's Platform filter is for loader ecosystems, not Android CPU architecture. Windows .dll / LeviLamina builds cannot run on Android.");
    }

    private GameVersion selectedVersion() {
        return VersionManager.get(this).getSelectedVersion();
    }

    private String buildCatalogUrl() {
        android.net.Uri.Builder builder = android.net.Uri.parse(CATALOG_URL).buildUpon()
                .appendQueryParameter("env", "client");
        GameVersion version = selectedVersion();
        if (version != null && version.versionCode != null
                && version.versionCode.matches("[0-9A-Za-z._+\\-]{1,64}")) {
            String catalogueVersion = version.versionCode;
            String[] parts = catalogueVersion.split("\\.");
            if (parts.length > 3) {
                catalogueVersion = parts[0] + "." + parts[1] + "." + parts[2];
            }
            builder.appendQueryParameter("gv", catalogueVersion);
        }
        return builder.build().toString();
    }

    @Override protected void onResume() {
        super.onResume();
        GameVersion version = selectedVersion();
        String current = version == null || version.versionCode == null ? "" : version.versionCode;
        if (webView != null && !current.equals(loadedCatalogVersion)) {
            loadedCatalogVersion = current;
            webView.loadUrl(buildCatalogUrl());
        }
        updateVersionStatus();
    }

    private void startDownload(String url, String userAgent, String contentDisposition, String mimeType) {
        Uri uri = Uri.parse(url);
        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            Toast.makeText(this, "Ice only downloads mod packages over HTTPS.", Toast.LENGTH_LONG).show();
            return;
        }
        String fileName = android.webkit.URLUtil.guessFileName(url, contentDisposition, mimeType);
        String lower = fileName.toLowerCase(java.util.Locale.ROOT);
        if (!(lower.endsWith(".levipack") || lower.endsWith(".mcmod") || lower.endsWith(".zip"))) {
            String pathName = uri.getLastPathSegment();
            if (pathName != null && (pathName.toLowerCase(java.util.Locale.ROOT).endsWith(".levipack")
                    || pathName.toLowerCase(java.util.Locale.ROOT).endsWith(".mcmod")
                    || pathName.toLowerCase(java.util.Locale.ROOT).endsWith(".zip"))) {
                fileName = pathName;
            } else {
                Toast.makeText(this, "That link is not a .levipack, .mcmod, or .zip mod package.", Toast.LENGTH_LONG).show();
                return;
            }
        }

        try {
            DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            DownloadManager.Request request = new DownloadManager.Request(uri);
            request.setTitle(fileName);
            request.setDescription("Downloading LeviMC mod for Ice Client");
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, fileName);
            if (userAgent != null) request.addRequestHeader("User-Agent", userAgent);
            activeDownloadId = manager.enqueue(request);
            Toast.makeText(this, "Downloading " + fileName, Toast.LENGTH_SHORT).show();
        } catch (Exception error) {
            Toast.makeText(this, "Download could not start: " + error.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void registerDownloadReceiver() {
        IntentFilter filter = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(downloadReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(downloadReceiver, filter);
        }
        receiverRegistered = true;
    }

    private void finishDownload(long id) {
        DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        DownloadManager.Query query = new DownloadManager.Query().setFilterById(id);
        try (Cursor cursor = manager.query(query)) {
            if (cursor == null || !cursor.moveToFirst()) return;
            int statusColumn = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS);
            int reasonColumn = cursor.getColumnIndex(DownloadManager.COLUMN_REASON);
            if (statusColumn < 0 || cursor.getInt(statusColumn) != DownloadManager.STATUS_SUCCESSFUL) {
                int reason = reasonColumn >= 0 ? cursor.getInt(reasonColumn) : -1;
                Toast.makeText(this, "LeviMC download failed (code " + reason + ").", Toast.LENGTH_LONG).show();
                return;
            }
        } catch (Exception error) {
            Toast.makeText(this, "Could not check download: " + error.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }

        Uri downloaded = manager.getUriForDownloadedFile(id);
        if (downloaded == null) {
            Toast.makeText(this, "Download finished but Android did not return the package file.", Toast.LENGTH_LONG).show();
            return;
        }
        importUri(downloaded, "LeviMC package");
    }

    private void importUri(Uri uri, String name) {
        GameVersion version = selectedVersion();
        if (version == null) {
            Toast.makeText(this, "Select a Minecraft version before importing mods.", Toast.LENGTH_LONG).show();
            return;
        }
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) throw new java.io.IOException("Android could not open the selected file.");
            String result = IceNativeModLoader.importPackage(this, input, name, version);
            Toast.makeText(this, result, Toast.LENGTH_LONG).show();
        } catch (Exception error) {
            Toast.makeText(this, "Import failed: " + error.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private String displayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) return cursor.getString(index);
            }
        } catch (Exception ignored) {}
        return "selected package";
    }

    private void showInstalledMods() {
        List<String> mods = IceNativeModLoader.listInstalledMods(selectedVersion());
        String message = mods.isEmpty() ? "No native mods installed for this Minecraft instance."
                : android.text.TextUtils.join("\n", mods);
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Installed native mods")
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show();
    }

    @Override public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        if (receiverRegistered) {
            try { unregisterReceiver(downloadReceiver); } catch (Exception ignored) {}
            receiverRegistered = false;
        }
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
        }
        super.onDestroy();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
''')

    print("Ice branding, Android Preloader JNI bridge, LeviMC browser, and safe .levipack/.mcmod importer applied.")


if __name__ == "__main__":
    main()
