package com.iceclient.app

import android.content.Context
import android.content.ContentResolver
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.AssetManager
import android.content.res.Resources
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Presents the installed game's code/resources to its Activity while keeping
 * writable data in Ice's private sandbox. All file operations are constrained
 * to their designated Ice-owned directories.
 */
internal class IceMinecraftActivityContext(
    base: Context,
    private val hostApplication: Context,
    private val gameContext: Context
) : ContextWrapper(base) {
    private val gameFiles: File by lazy {
        File(hostApplication.filesDir, "minecraft-host/files").apply { mkdirs() }
    }
    private val gameCache: File by lazy {
        File(hostApplication.cacheDir, "minecraft-host/cache").apply { mkdirs() }
    }
    private val gameDatabases: File by lazy {
        File(hostApplication.filesDir, "minecraft-host/databases").apply { mkdirs() }
    }
    private val gameDirs: File by lazy {
        File(hostApplication.filesDir, "minecraft-host/dirs").apply { mkdirs() }
    }

    override fun getApplicationContext(): Context = hostApplication
    override fun getPackageName(): String = IceMinecraftRuntime.GAME_PACKAGE
    override fun getApplicationInfo(): ApplicationInfo = hostApplication.applicationInfo
    override fun getContentResolver(): ContentResolver = gameContext.contentResolver
    override fun getClassLoader(): ClassLoader = gameContext.classLoader
    override fun getAssets(): AssetManager = gameContext.assets
    override fun getResources(): Resources = gameContext.resources

    // ContextThemeWrapper creates its Activity Theme from the base Context's
    // Theme. Return the theme created by Minecraft's own package Context so the
    // Activity Theme is initialized with the same Resources/AssetManager.
    override fun getTheme(): Resources.Theme = gameContext.theme

    override fun getPackageCodePath(): String = gameContext.packageCodePath
    override fun getPackageResourcePath(): String = gameContext.packageResourcePath
    // GameActivity resolves the Activity component from the Ice manifest before
    // loading libminecraftpe.so. Use the original Activity base context's manager
    // here; the Application context deliberately exposes Minecraft's PackageManager.
    override fun getPackageManager(): PackageManager = super.getPackageManager()

    override fun getFilesDir(): File = gameFiles
    override fun getCacheDir(): File = gameCache
    override fun getCodeCacheDir(): File = hostApplication.codeCacheDir
    override fun getNoBackupFilesDir(): File = hostApplication.noBackupFilesDir
    override fun getDataDir(): File = hostApplication.dataDir
    override fun getExternalFilesDir(type: String?): File? = hostApplication.getExternalFilesDir(type)
    override fun getExternalCacheDir(): File? = hostApplication.externalCacheDir
    override fun getObbDir(): File? = hostApplication.obbDir

    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
        val safeName = name.replace('/', '_').replace('\\', '_')
        return hostApplication.getSharedPreferences("minecraft_host_$safeName", mode)
    }

    override fun getDatabasePath(name: String): File = safeChild(gameDatabases, name)

    override fun getDir(name: String, mode: Int): File {
        return safeChild(gameDirs, name).apply { mkdirs() }
    }

    override fun openFileInput(name: String): FileInputStream =
        FileInputStream(safeChild(gameFiles, name))

    override fun openFileOutput(name: String, mode: Int): FileOutputStream {
        val output = safeChild(gameFiles, name)
        output.parentFile?.mkdirs()
        return FileOutputStream(output, mode and Context.MODE_APPEND != 0)
    }

    override fun deleteFile(name: String): Boolean = safeChild(gameFiles, name).delete()

    private fun safeChild(parent: File, child: String): File {
        val canonicalParent = parent.canonicalFile
        val candidate = File(canonicalParent, child).canonicalFile
        val parentPrefix = canonicalParent.path + File.separator
        if (candidate.path != canonicalParent.path && !candidate.path.startsWith(parentPrefix)) {
            throw SecurityException("Minecraft tried to access a path outside Ice's private game data.")
        }
        return candidate
    }
}
