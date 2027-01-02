package com.aex.gekka.data.local

import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Crash-safe disk file operations (`fsync` + atomic move, corrupt file quarantine, and orphan
 * `.tmp` cleanup).
 */
internal object AtomicFileWriter {

    fun writeAtomically(target: File, temp: File, content: String) {
        val bytes = content.toByteArray(Charsets.UTF_8)
        temp.parentFile?.mkdirs()
        var succeeded = false
        try {
            FileOutputStream(temp).use { fos ->
                fos.write(bytes)
                fos.flush()
                fos.fd.sync()
            }
            moveAtomically(temp, target)
            succeeded = true
        } finally {
            if (!succeeded) {
                deleteQuietly(temp, "Best-effort temp file cleanup")
            }
        }
    }

    fun moveAtomically(temp: File, target: File) {
        target.parentFile?.mkdirs()
        try {
            Files.move(
                temp.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    fun quarantineCorruptFile(source: File, quarantineTarget: File) {
        if (!source.exists()) return
        try {
            moveAtomically(source, quarantineTarget)
        } catch (e: IOException) {
            Timber.w(e, "Failed to quarantine corrupt file; deleting instead")
            deleteQuietly(source, "Best-effort corrupt file delete")
        } catch (e: SecurityException) {
            Timber.w(e, "Security failure quarantining corrupt file")
        }
    }

    fun cleanupOrphanTempFiles(dir: File) {
        try {
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.endsWith(".tmp")) {
                    file.delete()
                }
            }
        } catch (e: SecurityException) {
            Timber.d(e, "Best-effort orphan temp file cleanup")
        }
    }

    fun deleteQuietly(file: File, message: String) {
        try {
            if (file.exists()) {
                file.delete()
            }
        } catch (e: IOException) {
            Timber.d(e, message)
        } catch (e: SecurityException) {
            Timber.d(e, message)
        }
    }
}
