package com.iceclient.app

import java.io.File

/**
 * Kotlin/JNI boundary for Ice's C++ Android native core.
 *
 * This library currently validates archive metadata only. It is not injected
 * into Minecraft and does not register Bedrock hooks or draw an in-game HUD.
 */
class NativeCore private constructor() {
    companion object {
        private val loaded: Boolean = try {
            System.loadLibrary("ice_core")
            true
        } catch (_: LinkageError) {
            false
        } catch (_: SecurityException) {
            false
        }

        @JvmStatic
        fun isAvailable(): Boolean = loaded

        @JvmStatic
        fun validateArchive(file: File?, maxExpandedBytes: Long, maxEntries: Int): Boolean {
            if (!loaded || file == null || !file.isFile ||
                maxExpandedBytes <= 0L || maxEntries <= 0) {
                return false
            }
            return try {
                nativeValidateArchivePath(file.absolutePath, maxExpandedBytes, maxEntries)
            } catch (_: LinkageError) {
                false
            }
        }

        @JvmStatic
        private external fun nativeValidateArchivePath(
            path: String,
            maxExpandedBytes: Long,
            maxEntries: Int
        ): Boolean
    }
}
