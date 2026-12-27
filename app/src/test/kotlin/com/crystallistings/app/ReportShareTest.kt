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

/** Integration: the share sheet for a year-end report's files, read back through the app's FileProvider. */
@RunWith(AndroidJUnit4::class)
class ReportShareTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before
    fun freshProviderRoots() = forgetFileProviderRoots()

    private fun file(path: String, bytes: ByteArray) =
        File(context.filesDir, path).apply { parentFile!!.mkdirs() }.apply { writeBytes(bytes) }

    private val csv by lazy { file("Reports/2026/2026-sales.csv", ByteArray(40_000) { (it * 31 % 251).toByte() }) }
    private val pdf by lazy { file("Reports/2026/2026-summary.pdf", byteArrayOf(3, 1)) }

    /** What the share sheet for [files] hands the app she picks. */
    @Suppress("DEPRECATION")
    private fun sent(vararg files: File): Intent {
        val chooser = reportShareChooser(context, files.toList())
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        return chooser.getParcelableExtra(Intent.EXTRA_INTENT)!!
    }

    @Suppress("DEPRECATION")
    private fun streams(intent: Intent): List<Uri> =
        intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()

    @Test
    fun theFilesAreSentTogetherInOrderByteForByte() {
        val intent = sent(csv, pdf)

        assertEquals(Intent.ACTION_SEND_MULTIPLE, intent.action)
        assertEquals("*/*", intent.type)
        assertEquals(listOf("content", "content"), streams(intent).map { it.scheme })
        val bytes = streams(intent).map { uri -> context.contentResolver.openInputStream(uri)!!.use { it.readBytes() } }
        assertArrayEquals(csv.readBytes(), bytes[0])
        assertArrayEquals(pdf.readBytes(), bytes[1])
    }

    @Test
    fun theReceivingAppMayReadTheFiles() {
        val intent = sent(csv, pdf)

        assertTrue((intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        // The grant covers the URIs in the ClipData, which must list every file, in order.
        val clip = intent.clipData!!
        assertEquals(streams(intent), (0 until clip.itemCount).map { clip.getItemAt(it).uri })
    }
}
