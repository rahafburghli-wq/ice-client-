package com.iceclient.app

import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

/**
 * Levi gxcore stores libmaesdk.so in an embedded ZIP entry after its ELF payload.
 * This locates the ZIP central directory and extracts only the requested entry.
 */
internal object GxCoreLibraryBundle {
    private const val END_HEADER_SIZE = 22
    private const val END_SIGNATURE = 0x06054b50
    private const val CENTRAL_HEADER_SIZE = 46
    private const val CENTRAL_SIGNATURE = 0x02014b50
    private const val LOCAL_HEADER_SIZE = 30

    fun extract(bundle: File, fileName: String, output: File) {
        val entryName = "lib/$fileName"
        FileInputStream(bundle).use { input ->
            input.channel.position(findEntryOffset(input.channel, entryName))
            ZipInputStream(input.buffered()).use { zip ->
                val entry = zip.nextEntry
                    ?: throw ZipException("Missing $entryName in gxcore runtime bundle")
                if (entry.name != entryName || entry.size <= 0L) {
                    throw ZipException("Invalid $entryName entry in gxcore runtime bundle")
                }
                output.parentFile?.mkdirs()
                val copied = output.outputStream().use { zip.copyTo(it, 256 * 1024) }
                if (copied != entry.size) {
                    throw ZipException("Incomplete $fileName in gxcore runtime bundle ($copied/${entry.size})")
                }
            }
        }
        if (!output.setReadable(true, true)) {
            throw ZipException("Could not make extracted $fileName readable")
        }
        output.setReadOnly()
    }

    private fun findEntryOffset(channel: FileChannel, name: String): Long {
        val endOffset = channel.size() - END_HEADER_SIZE
        if (endOffset < 0) throw ZipException("Missing ZIP directory in gxcore runtime bundle")
        val end = channel.readAt(endOffset, END_HEADER_SIZE)
        if (end.getInt(0) != END_SIGNATURE || end.getShort(20).toInt() and 0xffff != 0) {
            throw ZipException("Invalid ZIP footer in gxcore runtime bundle")
        }
        val directoryStart = end.getInt(16).toLong() and 0xffffffffL
        val directorySize = end.getInt(12).toLong() and 0xffffffffL
        if (directoryStart + directorySize != endOffset) {
            throw ZipException("Invalid ZIP directory offsets in gxcore runtime bundle")
        }

        val expectedName = name.toByteArray(Charsets.UTF_8)
        var offset = directoryStart
        while (offset < endOffset) {
            if (endOffset - offset < CENTRAL_HEADER_SIZE) {
                throw ZipException("Incomplete gxcore ZIP directory")
            }
            val header = channel.readAt(offset, CENTRAL_HEADER_SIZE)
            if (header.getInt(0) != CENTRAL_SIGNATURE) {
                throw ZipException("Invalid gxcore ZIP directory entry")
            }
            val nameLength = header.getShort(28).toInt() and 0xffff
            val nameOffset = offset + CENTRAL_HEADER_SIZE
            offset = nameOffset +
                nameLength +
                (header.getShort(30).toInt() and 0xffff) +
                (header.getShort(32).toInt() and 0xffff)
            if (offset > endOffset) throw ZipException("Incomplete gxcore ZIP entry")
            if (nameLength == expectedName.size &&
                channel.readAt(nameOffset, nameLength).array().contentEquals(expectedName)
            ) {
                val localOffset = header.getInt(42).toLong() and 0xffffffffL
                if (localOffset + LOCAL_HEADER_SIZE > directoryStart) {
                    throw ZipException("Invalid local ZIP offset for $name")
                }
                return localOffset
            }
        }
        throw ZipException("$name is missing from gxcore runtime bundle")
    }

    private fun FileChannel.readAt(offset: Long, size: Int): ByteBuffer {
        val buffer = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
        var current = offset
        while (buffer.hasRemaining()) {
            val count = read(buffer, current)
            if (count <= 0) throw EOFException("Incomplete gxcore runtime bundle")
            current += count
        }
        buffer.flip()
        return buffer
    }
}
