package com.aex.gekka

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ProviderInfo
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.net.Uri
import android.os.BadParcelableException
import android.os.CancellationSignal
import android.os.Parcel
import android.os.ParcelFileDescriptor
import android.os.Parcelable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShareEntryActivityTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `ShareUriValidator rejects file scheme, own authority, and non-media MIME`() {
        val context = RuntimeEnvironment.getApplication()
        assertEquals(
            ShareUriValidator.ValidationResult.Invalid,
            ShareUriValidator.validate(context, Uri.parse("file:///etc/passwd"))
        )
        assertEquals(
            ShareUriValidator.ValidationResult.Invalid,
            ShareUriValidator.validate(context, Uri.parse("content://${context.packageName}.provider/1"))
        )

        val pdfFile = tempFolder.newFile("sample.pdf").apply { writeText("%PDF-1.4") }
        val pdfUri = Uri.parse("content://external.gallery/doc/1")
        registerFakeProvider(
            context = context,
            authority = "external.gallery",
            entries = mapOf(pdfUri to ("application/pdf" to pdfFile))
        )
        assertEquals(
            ShareUriValidator.ValidationResult.Invalid,
            ShareUriValidator.validate(context, pdfUri)
        )
    }

    @Test
    fun `ShareUriValidator accepts valid image content URI and sniffs image when MIME is octet-stream`() {
        val context = RuntimeEnvironment.getApplication()
        val pngBytes = ByteArrayOutputStream().use { out ->
            ImageIO.write(BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB), "png", out)
            out.toByteArray()
        }
        val imgFile = tempFolder.newFile("sample.png").apply { writeBytes(pngBytes) }

        val jpegUri = Uri.parse("content://external.gallery.valid/images/1")
        val sniffUri = Uri.parse("content://external.gallery.valid/blob/2")
        val nonMediaUri = Uri.parse("content://external.gallery.valid/blob/3")
        val pdfFile = tempFolder.newFile("fake.bin").apply { writeText("%PDF-1.4") }
        registerFakeProvider(
            context = context,
            authority = "external.gallery.valid",
            entries = mapOf(
                jpegUri to ("image/jpeg" to imgFile),
                sniffUri to ("application/octet-stream" to imgFile),
                nonMediaUri to ("application/octet-stream" to pdfFile)
            )
        )

        val validJpeg = ShareUriValidator.validate(context, jpegUri)
        assertTrue(validJpeg is ShareUriValidator.ValidationResult.Valid)
        assertFalse((validJpeg as ShareUriValidator.ValidationResult.Valid).isVideo)

        val sniffed = ShareUriValidator.validate(context, sniffUri)
        assertTrue(sniffed is ShareUriValidator.ValidationResult.Valid)
        assertFalse((sniffed as ShareUriValidator.ValidationResult.Valid).isVideo)

        assertEquals(
            ShareUriValidator.ValidationResult.Invalid,
            ShareUriValidator.validate(context, nonMediaUri)
        )
    }

    @Test
    fun `ShareEntryActivity survives malformed EXTRA_STREAM and missing URI`() {
        val badIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, ThrowingParcelable())
        }
        val controller = Robolectric.buildActivity(ShareEntryActivity::class.java, badIntent).setup()
        assertTrue(controller.get().isFinishing)

        val emptyController = Robolectric.buildActivity(ShareEntryActivity::class.java, Intent()).setup()
        assertTrue(emptyController.get().isFinishing)
    }

    private fun registerFakeProvider(
        context: Context,
        authority: String,
        entries: Map<Uri, Pair<String, File>>
    ) {
        val provider = FakeMediaProvider(entries)
        val info = ProviderInfo().apply {
            this.authority = authority
            this.exported = true
        }
        provider.attachInfo(context, info)
        ShadowContentResolver.registerProviderInternal(authority, provider)
    }

    private class FakeMediaProvider(
        private val entries: Map<Uri, Pair<String, File>>
    ) : ContentProvider() {
        override fun onCreate(): Boolean = true
        override fun getType(uri: Uri): String? = entries[uri]?.first
        override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
            val file = entries[uri]?.second ?: return null
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            return AssetFileDescriptor(pfd, 0L, file.length())
        }
        override fun openAssetFile(
            uri: Uri,
            mode: String,
            signal: CancellationSignal?
        ): AssetFileDescriptor? = openAssetFile(uri, mode)
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
            val file = entries[uri]?.second ?: return null
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }
        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?
        ): Int = 0
    }

    private class ThrowingParcelable : Parcelable {
        override fun describeContents(): Int = 0
        override fun writeToParcel(dest: Parcel, flags: Int) = Unit

        companion object {
            @JvmField
            @Suppress("unused")
            val CREATOR: Parcelable.Creator<ThrowingParcelable> = object : Parcelable.Creator<ThrowingParcelable> {
                override fun createFromParcel(source: Parcel): ThrowingParcelable {
                    throw BadParcelableException("corrupt parcel")
                }

                override fun newArray(size: Int): Array<ThrowingParcelable?> = arrayOfNulls(size)
            }
        }
    }
}
