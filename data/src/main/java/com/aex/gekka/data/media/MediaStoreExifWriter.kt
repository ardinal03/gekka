package com.aex.gekka.data.media

import android.content.ContentResolver
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import com.aex.gekka.domain.model.GekkaConstants
import timber.log.Timber
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Writes non-GPS camera EXIF tags into committed MediaStore JPEG files and strips all GPS tags
 * to uphold Gekka's zero-location privacy invariant.
 */
internal class MediaStoreExifWriter(private val contentResolver: ContentResolver) {

    fun writeSafeNonGpsExif(
        uri: Uri,
        exifMetadata: SafeExifMetadata?,
        timestampMs: Long
    ) {
        try {
            contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                val exif = ExifInterface(pfd.fileDescriptor)
                val fallbackDate = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(Date(timestampMs))
                exif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
                exif.setAttribute(ExifInterface.TAG_SOFTWARE, GekkaConstants.Brand.APP_NAME)
                exif.setAttribute(ExifInterface.TAG_MAKE, exifMetadata?.make ?: Build.MANUFACTURER)
                exif.setAttribute(ExifInterface.TAG_MODEL, exifMetadata?.model ?: Build.MODEL)
                exif.setAttribute(ExifInterface.TAG_DATETIME, exifMetadata?.dateTimeOriginal ?: fallbackDate)
                exif.setAttribute(
                    ExifInterface.TAG_DATETIME_ORIGINAL,
                    exifMetadata?.dateTimeOriginal ?: fallbackDate
                )
                exif.setAttribute(
                    ExifInterface.TAG_DATETIME_DIGITIZED,
                    exifMetadata?.dateTimeOriginal ?: fallbackDate
                )
                exifMetadata?.exposureTime?.let { exif.setAttribute(ExifInterface.TAG_EXPOSURE_TIME, it) }
                exifMetadata?.fNumber?.let { exif.setAttribute(ExifInterface.TAG_F_NUMBER, it) }
                exifMetadata?.isoSpeed?.let { exif.setAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, it) }
                exifMetadata?.focalLength?.let { exif.setAttribute(ExifInterface.TAG_FOCAL_LENGTH, it) }
                exifMetadata?.focalLength35mm?.let { exif.setAttribute(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, it) }
                exifMetadata?.whiteBalance?.let { exif.setAttribute(ExifInterface.TAG_WHITE_BALANCE, it) }
                exifMetadata?.flash?.let { exif.setAttribute(ExifInterface.TAG_FLASH, it) }
                // Guarantee zero GPS location metadata on every saved file (privacy invariant).
                GPS_EXIF_TAGS.forEach { tag -> exif.setAttribute(tag, null) }
                exif.saveAttributes()
            }
        } catch (e: IOException) {
            Timber.d(e, "Best-effort EXIF preservation skipped for %s", uri)
        } catch (e: SecurityException) {
            Timber.d(e, "Best-effort EXIF preservation skipped for %s", uri)
        } catch (e: IllegalArgumentException) {
            Timber.d(e, "Best-effort EXIF preservation skipped for %s", uri)
        } catch (e: UnsupportedOperationException) {
            Timber.d(e, "Best-effort EXIF preservation skipped for %s", uri)
        }
    }

    private companion object {
        private val GPS_EXIF_TAGS = arrayOf(
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_GPS_ALTITUDE_REF,
            ExifInterface.TAG_GPS_TIMESTAMP,
            ExifInterface.TAG_GPS_DATESTAMP,
            ExifInterface.TAG_GPS_PROCESSING_METHOD,
            ExifInterface.TAG_GPS_AREA_INFORMATION
        )
    }
}
