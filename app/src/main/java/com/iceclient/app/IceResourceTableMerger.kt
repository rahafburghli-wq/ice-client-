package com.iceclient.app

import android.content.pm.ApplicationInfo
import android.content.res.Resources
import android.content.res.loader.ResourcesLoader
import android.content.res.loader.ResourcesProvider
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.File

/**
 * Android 11+ resource-table merger for the experimental in-client host.
 *
 * Kept in a separate class so loading Ice's launcher on Android 9/10 does not
 * resolve framework types that were only added in API 30.
 */
internal object IceResourceTableMerger {
    private const val TAG = "IceMinecraftHost"

    @Volatile
    private var retainedLoader: ResourcesLoader? = null

    fun merge(
        hostResources: Resources,
        gameApplicationInfo: ApplicationInfo
    ): Resources {
        check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            "Minecraft in-client hosting requires Android 11 or newer for public ResourcesLoader."
        }

        val baseApk = gameApplicationInfo.sourceDir
        check(!baseApk.isNullOrBlank() && File(baseApk).isFile) {
            "Android did not provide Minecraft's base APK path."
        }

        val apkPaths = buildList {
            add(baseApk!!)
            gameApplicationInfo.splitSourceDirs
                ?.filter { it.isNotBlank() }
                ?.forEach { add(it) }
        }.distinct()

        val loader = ResourcesLoader()
        var loadedBaseApk = false
        apkPaths.forEachIndexed { index, apkPath ->
            try {
                val provider = ParcelFileDescriptor.open(
                    File(apkPath),
                    ParcelFileDescriptor.MODE_READ_ONLY
                ).use { descriptor ->
                    ResourcesProvider.loadFromApk(descriptor)
                }
                loader.addProvider(provider)
                if (index == 0) loadedBaseApk = true
                Log.i(TAG, "Added Minecraft resource provider: $apkPath")
            } catch (error: Throwable) {
                if (index == 0) {
                    throw IllegalStateException(
                        "Ice could not load Minecraft's base resource table: $apkPath",
                        error
                    )
                }
                // Some ABI/config splits contain no resources. The base APK remains required.
                Log.w(TAG, "Skipping Minecraft split without a loadable resource table: $apkPath", error)
            }
        }

        check(loadedBaseApk) {
            "Minecraft's base APK resource table was not loaded."
        }

        // Ice's appcompat resources are package ID 0x80; Minecraft retains 0x7f.
        // The loader makes Minecraft's resources/assets available without replacing
        // the host resource table used by AppCompat.
        hostResources.addLoaders(loader)
        retainedLoader = loader

        Log.i(
            TAG,
            "Merged host and Minecraft resource tables: host package ID=0x80; " +
                "Minecraft package ID=0x7f expected; providers=${loader.providers.size}"
        )
        return hostResources
    }
}
