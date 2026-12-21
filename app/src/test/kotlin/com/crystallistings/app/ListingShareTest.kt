package com.crystallistings.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Integration: the share sheet intent for a listing's files, read back through the app's FileProvider. */
@RunWith(AndroidJUnit4::class)
class ListingShareTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val folder = File(context.filesDir, "Crystals/2026-12-21_quartz-point_ab12").apply { mkdirs() }

    @Before
    fun freshProviderRoots() = forgetFileProviderRoots()

    private fun file(name: String, bytes: ByteArray) = File(folder, name).apply { writeBytes(bytes) }

    @Suppress("DEPRECATION")
    private fun streams(intent: Intent): List<Uri> =
        intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()

    @Test
    fun severalFilesAreSentTogetherInDisplayOrder() {
        val files = listOf(file("002.jpg", byteArrayOf(2)), file("001.jpg", byteArrayOf(1)), file("003.mp4", byteArrayOf(3)))

        val intent = listingShareIntent(context, files)

        assertEquals(Intent.ACTION_SEND_MULTIPLE, intent.action)
        assertEquals("*/*", intent.type)
        val bytes = streams(intent).map { uri -> context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }.single() }
        assertEquals(listOf<Byte>(2, 1, 3), bytes)
    }

    @Test
    fun oneFileIsSentOnItsOwn() {
        val photo = file("001.jpg", byteArrayOf(1))

        val intent = listingShareIntent(context, listOf(photo))

        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("image/jpeg", intent.type)
        @Suppress("DEPRECATION")
        val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)!!
        assertEquals("content", uri.scheme)
    }

    @Test
    fun theReceivingAppMayReadTheFiles() {
        val intent = listingShareIntent(context, listOf(file("001.jpg", byteArrayOf(1)), file("002.jpg", byteArrayOf(2))))

        assertTrue((intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        // The grant covers the URIs in the ClipData, which must list every file, in order.
        val clip = intent.clipData!!
        assertEquals(streams(intent), (0 until clip.itemCount).map { clip.getItemAt(it).uri })
    }

    @Test
    fun aVideoIsSharedAsTheOriginalFileByteForByte() {
        val recorded = ByteArray(256 * 1024) { (it * 31 % 251).toByte() }
        val video = file("001.mp4", recorded)

        val intent = listingShareIntent(context, listOf(video))

        @Suppress("DEPRECATION")
        val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)!!
        val shared = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        assertArrayEquals(recorded, shared)
    }

    @Test
    fun theShareSheetOffersTheListingsFiles() {
        val photo = file("001.jpg", byteArrayOf(1))

        val chooser = listingShareChooser(context, listOf(photo))

        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        @Suppress("DEPRECATION")
        val target = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(Intent.ACTION_SEND, target.action)
    }
}
