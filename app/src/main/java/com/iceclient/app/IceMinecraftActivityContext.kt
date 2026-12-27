package com.iceclient.app

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.res.AssetManager
import android.content.res.Resources
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Presents the installed game's package resources/classes to its Activity while keeping
 * writable data inside Ice's private sandbox. This deliberately does not access the
 * installed game's private /data/user/<id>/<package> directory.
 */
internal class IceMinecraftActivityContext(
    base: Context,
    private val hostApplication: Context,
    private val gameApplicationInfo: ApplicationInfo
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
    private val gameInfo: ApplicationInfo by lazy {
        ApplicationInfo(gameApplicationInfo).apply {
            dataDir = hostApplication.applicationInfo.dataDir
            deviceProtectedDataDir = hostApplication.applicationInfo.deviceProtectedDataDir
            credentialProtectedDataDir = hostApplication.applicationInfo.credentialProtectedDataDir
            uid = hostApplication.applicationInfo.uid
        }
    }

    override fun getApplicationContext(): Context = hostApplication
    override fun getApplicationInfo(): ApplicationInfo = gameInfo
    override fun getPackageName(): String = IceMinecraftRuntime.GAME_PACKAGE
    override fun getClassLoader(): ClassLoader = baseContext.classLoader
    override fun getAssets(): AssetManager = baseContext.assets
    override fun getResources(): Resources = baseContext.resources
    override fun getPackageCodePath(): String = baseContext.packageCodePath
    override fun getPackageResourcePath(): String = baseContext.packageResourcePath
    override fun getPackageManager() = hostApplication.packageManager

    override fun getFilesDir(): File = gameFiles
    override fun getCacheDir(): File = gameCache
    override fun getCodeCacheDir(): File = hostApplication.codeCacheDir
    override fun getNoBackupFilesDir(): File = hostApplication.noBackupFilesDir
    override fun getDataDir(): File = hostApplication.dataDir
    override fun getExternalFilesDir(type: String?): File? = hostApplication.getExternalFilesDir(type)
    override fun getExternalCacheDir(): File? = hostApplication.externalCacheDir
    override fun getObbDir(): File? = hostApplication.obbDir

    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
        return hostApplication.getSharedPreferences("minecraft_host_$name", mode)
    }

    override fun getDatabasePath(name: String): File {
        val safeName = name.replace('/', '_').replace('\\', '_')
        return File(gameDatabases, safeName)
    }

    override fun getDir(name: String, mode: Int): File {
        return File(hostApplication.filesDir, "minecraft-host/dirs/${name.replace('/', '_')}").apply {
            mkdirs()
            setReadable(true, true)
            if (mode and Context.MODE_PRIVATE != 0) setWritable(true, true)
        }
    }

    override fun openFileInput(name: String): FileInputStream = FileInputStream(File(gameFiles, name))

    override fun openFileOutput(name: String, mode: Int): FileOutputStream {
        val output = File(gameFiles, name)
        output.parentFile?.mkdirs()
        return FileOutputStream(output, mode and Context.MODE_APPEND != 0)
    }

    override fun deleteFile(name: String): Boolean = File(gameFiles, name).delete()
}
