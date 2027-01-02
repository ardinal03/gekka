package com.aex.gekka

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import timber.log.Timber
import java.io.IOException

/**
 * Hardened validator for external `content://` URIs received by [ShareEntryActivity]:
 * - Rejects non-`content` schemes and Gekka's own authority.
 * - Resolves MIME strictly via `ContentResolver.getType` (never trusting `Intent.type`).
 * - Verifies readability via `openAssetFileDescriptor`, sniffs magic bytes when MIME is
 *   `null` / `application/octet-stream`, and enforces safe file size & video duration caps.
 */
internal object ShareUriValidator {

    sealed interface ValidationResult {
        data class Valid(val uri: Uri, val isVideo: Boolean) : ValidationResult
        data object Invalid : ValidationResult
    }

    const val MAX_IMAGE_BYTES = 100L * 1024L * 1024L
    const val MAX_VIDEO_BYTES = 2L * 1024L * 1024L * 1024L
    const val MAX_VIDEO_DURATION_MS = 7_200_000L

    fun validate(context: Context, uri: Uri): ValidationResult {
        if (!uri.scheme.equals("content", ignoreCase = true)) {
            return ValidationResult.Invalid
        }
        val authority = uri.authority
        if (!authority.isNullOrBlank() && authority.startsWith(context.packageName, ignoreCase = true)) {
            Timber.w("Rejected share URI targeting internal authority")
            return ValidationResult.Invalid
        }

        val resolver = context.contentResolver
        val afdLength = try {
            resolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
        } catch (e: SecurityException) {
            Timber.w(e, "Share URI is not readable (SecurityException)")
            return ValidationResult.Invalid
        } catch (e: IOException) {
            Timber.w(e, "Share URI is not readable (IOException)")
            return ValidationResult.Invalid
        } catch (e: IllegalArgumentException) {
            Timber.w(e, "Share URI is invalid")
            return ValidationResult.Invalid
        } ?: return ValidationResult.Invalid

        val resolvedMime = try {
            resolver.getType(uri)?.trim()?.lowercase()
        } catch (e: SecurityException) {
            Timber.w(e, "Failed to resolve MIME type for share URI")
            null
        } catch (e: IllegalArgumentException) {
            Timber.w(e, "Invalid URI when resolving MIME type")
            null
        }

        val isVideo: Boolean = when {
            resolvedMime?.startsWith("image/") == true -> false
            resolvedMime?.startsWith("video/") == true -> true
            resolvedMime == null || resolvedMime == "application/octet-stream" -> {
                sniffMediaKind(context, uri) ?: return ValidationResult.Invalid
            }
            else -> return ValidationResult.Invalid
        }

        val sizeBytes = resolveByteSize(context, uri, afdLength)
        val maxBytes = if (isVideo) MAX_VIDEO_BYTES else MAX_IMAGE_BYTES
        if (sizeBytes != null && sizeBytes > maxBytes) {
            Timber.w("Rejected oversized external media (%d bytes)", sizeBytes)
            return ValidationResult.Invalid
        }

        if (isVideo && isVideoDurationExceeded(context, uri)) {
            return ValidationResult.Invalid
        }

        return ValidationResult.Valid(uri = uri, isVideo = isVideo)
    }

    private fun sniffMediaKind(context: Context, uri: Uri): Boolean? {
        val isImage = try {
            context.contentResolver.openInputStream(uri)?.buffered()?.use { stream ->
                stream.mark(16)
                val header = ByteArray(12)
                val read = stream.read(header)
                if (read <= 0 || !hasImageMagicHeader(header, read)) {
                    false
                } else {
                    stream.reset()
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeStream(stream, null, opts)
                    opts.outWidth > 0 && opts.outHeight > 0
                }
            } ?: false
        } catch (e: SecurityException) {
            Timber.w(e, "Failed sniffing image header")
            false
        } catch (e: IOException) {
            Timber.w(e, "I/O error sniffing image header")
            false
        }
        if (isImage) return false

        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
            if (hasVideo.equals("yes", ignoreCase = true)) true else null
        } catch (e: RuntimeException) {
            Timber.w(e, "Failed sniffing video container")
            null
        } finally {
            releaseRetrieverSafely(retriever)
        }
    }

    private fun isVideoDurationExceeded(context: Context, uri: Uri): Boolean {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: return false
            if (durationMs > MAX_VIDEO_DURATION_MS) {
                Timber.w("Rejected overly long external video (%d ms)", durationMs)
                true
            } else {
                false
            }
        } catch (e: RuntimeException) {
            Timber.d(e, "Unable to probe video duration")
            false
        } finally {
            releaseRetrieverSafely(retriever)
        }
    }

    private fun releaseRetrieverSafely(retriever: MediaMetadataRetriever) {
        try {
            retriever.release()
        } catch (e: IOException) {
            Timber.d(e, "Best-effort MediaMetadataRetriever release")
        } catch (e: RuntimeException) {
            Timber.d(e, "Best-effort MediaMetadataRetriever release")
        }
    }

    private fun resolveByteSize(context: Context, uri: Uri, afdLength: Long): Long? {
        val queried = try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else null
            }
        } catch (e: SecurityException) {
            Timber.d(e, "Unable to query OpenableColumns.SIZE")
            null
        } catch (e: IllegalArgumentException) {
            Timber.d(e, "Invalid URI querying OpenableColumns.SIZE")
            null
        }
        return queried?.takeIf { it > 0L } ?: afdLength.takeIf { it > 0L }
    }

    private fun hasImageMagicHeader(header: ByteArray, length: Int): Boolean {
        val isJpeg = length >= 3 &&
            header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()
        val isPng = length >= 8 &&
            header[0] == 0x89.toByte() && header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() && header[3] == 0x47.toByte() &&
            header[4] == 0x0D.toByte() && header[5] == 0x0A.toByte() &&
            header[6] == 0x1A.toByte() && header[7] == 0x0A.toByte()
        val isGif = length >= 4 &&
            header[0] == 0x47.toByte() && header[1] == 0x49.toByte() &&
            header[2] == 0x46.toByte() && header[3] == 0x38.toByte()
        val isWebp = length >= 12 &&
            header[0] == 0x52.toByte() && header[1] == 0x49.toByte() &&
            header[2] == 0x46.toByte() && header[3] == 0x46.toByte() &&
            header[8] == 0x57.toByte() && header[9] == 0x45.toByte() &&
            header[10] == 0x42.toByte() && header[11] == 0x50.toByte()
        val isBmp = length >= 2 && header[0] == 0x42.toByte() && header[1] == 0x4D.toByte()
        val isTiffOrDng = length >= 4 && (
            (header[0] == 0x49.toByte() && header[1] == 0x49.toByte() &&
                header[2] == 0x2A.toByte() && header[3] == 0x00.toByte()) ||
                (header[0] == 0x4D.toByte() && header[1] == 0x4D.toByte() &&
                    header[2] == 0x00.toByte() && header[3] == 0x2A.toByte())
            )
        val isHeifFamily = length >= 12 &&
            header[4] == 'f'.code.toByte() && header[5] == 't'.code.toByte() &&
            header[6] == 'y'.code.toByte() && header[7] == 'p'.code.toByte() &&
            String(header, 8, 4, Charsets.US_ASCII) in HEIF_BRANDS
        return isJpeg || isPng || isGif || isWebp || isBmp || isTiffOrDng || isHeifFamily
    }

    private val HEIF_BRANDS = setOf("heic", "heix", "mif1", "msf1", "avif")
}
