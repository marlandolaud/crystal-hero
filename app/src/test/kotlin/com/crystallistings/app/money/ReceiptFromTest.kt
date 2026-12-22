package com.crystallistings.app.money

import android.net.Uri
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.app.forgetFileProviderRoots
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException

/** Integration: reading the receipt she picked through Android's content resolver. */
@RunWith(AndroidJUnit4::class)
class ReceiptFromTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val resolver get() = context.contentResolver

    @Before
    fun freshProviderRoots() = forgetFileProviderRoots()

    private fun copied(uri: Uri): Pair<String, String> {
        val receipt = receiptFrom(resolver, uri)
        val into = File(context.cacheDir, "into").apply { delete() }
        receipt.write(into)
        return receipt.extension to into.readText()
    }

    @Test
    fun aPickedImageIsCopiedUnchangedAndNamedByItsType() {
        val shot = File(context.filesDir, "Crystals/screenshot.png").apply { parentFile!!.mkdirs(); writeText("png bytes") }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", shot)

        assertEquals("png" to "png bytes", copied(uri))
    }

    @Test
    fun anImageOfUnknownTypeIsKeptAsJpeg() {
        val shot = File(context.cacheDir, "photo").apply { writeText("bytes") }

        assertEquals("jpg" to "bytes", copied(Uri.fromFile(shot)))
    }

    @Test
    fun theExtensionIsLowercase() {
        val shot = File(context.cacheDir, "IMG_1234.JPEG").apply { writeText("bytes") }

        assertEquals("jpeg", copied(Uri.fromFile(shot)).first)
    }

    @Test
    fun aReceiptThatIsGoneCantBeRead() {
        val receipt = receiptFrom(resolver, Uri.fromFile(File(context.cacheDir, "gone.png")))

        assertThrows(IOException::class.java) { receipt.write(File(context.cacheDir, "into")) }
    }
}
