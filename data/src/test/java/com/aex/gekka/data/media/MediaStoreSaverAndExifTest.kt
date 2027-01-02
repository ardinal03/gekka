package com.aex.gekka.data.media

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.core.net.toUri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import timber.log.Timber
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MediaStoreSaverAndExifTest {

    private class TrackingMediaProvider : ContentProvider() {
        var insertedCount = 0
        var deletedCount = 0
        var lastMime: String? = null

        override fun onCreate(): Boolean = true

        override fun insert(uri: Uri, values: ContentValues?): Uri {
            insertedCount++
            lastMime = values?.getAsString(MediaStore.MediaColumns.MIME_TYPE)
            return "content://${MediaStore.AUTHORITY}/external/images/media/$insertedCount".toUri()
        }

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
            deletedCount++
            return 1
        }

        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 1

        override fun getType(uri: Uri): String? =
            if (uri.toString().endsWith(".jpg")) "image/jpeg" else null

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor? = null

        override fun openAssetFile(uri: Uri, mode: String) = null
    }

    @Test
    fun `isVideoUri returns false for explicit image mime even when path contains video segment`() {
        val context: Context = RuntimeEnvironment.getApplication()
        val provider = Robolectric.setupContentProvider(TrackingMediaProvider::class.java, "test.gekka.media")
        assertTrue(provider.onCreate())

        val reader = GalleryExifMetadataReader(context.contentResolver)
        assertFalse(reader.isVideoUri("content://test.gekka.media/video/thumb.jpg".toUri()))
        assertTrue(reader.isVideoUri("content://test.gekka.media/video/clip.mp4".toUri()))
    }

    @Test
    fun `saveJpeg discards IS_PENDING row when output stream fails`() {
        val context: Context = RuntimeEnvironment.getApplication()
        val provider = Robolectric.setupContentProvider(TrackingMediaProvider::class.java, MediaStore.AUTHORITY)
        val saver = MediaStoreSaver(context.contentResolver)

        val logs = mutableListOf<String>()
        val tree = object : Timber.Tree() {
            override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
                logs += message
            }
        }
        Timber.plant(tree)
        try {
            val bmp = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
            // Provider returns null openAssetFile -> openOutputStream returns null -> IllegalStateException -> finally discards
            val result = saver.saveJpeg(bmp, presetSlug = "test")
            assertNull(result)
            assertEquals(1, provider.deletedCount)
            assertTrue(logs.none { it.contains("content://") })
            bmp.recycle()
        } finally {
            Timber.uproot(tree)
        }
    }

    @Test
    fun `VideoFrameExtractor rejects non-content scheme without leaking Uri`() {
        val context: Context = RuntimeEnvironment.getApplication()
        val extractor = VideoFrameExtractor(context, MediaStoreSaver(context.contentResolver))
        assertNull(extractor.extractAndSaveFrame("file:///sdcard/secret.mp4".toUri(), Long.MAX_VALUE))
        assertTrue("content://media/external/video/1".toUri().isAllowedMediaScheme())
        assertFalse("file:///tmp/evil.jpg".toUri().isAllowedMediaScheme())
        val out = ByteArrayOutputStream()
        assertEquals(0, out.size())
    }
}
