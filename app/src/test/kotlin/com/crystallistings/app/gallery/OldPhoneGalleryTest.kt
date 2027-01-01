package com.crystallistings.app.gallery

import android.content.Context
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

/** Integration: listings' copies in the gallery on Android 8 and 9, which are plain files on shared storage. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [28])
class OldPhoneGalleryTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var store: FakeMediaStore
    private val gallery = MediaStoreGallery(context)
    private val pictures get() = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
    private val own = File(context.filesDir, "own").apply { mkdirs() }
    private val files by lazy { listOf(file("03.jpg", 3, 3), file("01.mp4", 1)) }

    @Before
    fun setUp() {
        store = FakeMediaStore.install()
        pictures.deleteRecursively()
    }

    private fun file(name: String, vararg bytes: Byte) = File(own, name).apply { writeBytes(bytes) }

    /** Every file on shared storage, hidden ones too. */
    private fun paths() = pictures.walk().filter { it.isFile }.map { it.relativeTo(pictures).path }.sorted().toList()

    @Test
    fun theFilesAreCopiedUnchangedInHerOrderAndTheGalleryIsTold() {
        gallery.copy("a1b2", "Quartz", files)

        assertEquals(listOf("Quartz/01.jpg", "Quartz/02.mp4"), paths())
        assertEquals(listOf<Byte>(3, 3), File(pictures, "Quartz/01.jpg").readBytes().toList())
        assertEquals(listOf<Byte>(1), File(pictures, "Quartz/02.mp4").readBytes().toList())
        // Newest first, so photo 1 leads there too.
        assertEquals(paths().map { File(pictures, it).path }, store.told())
        assertTrue(gallery.has("a1b2"))
    }

    @Test
    fun theFirstPhotoIsTheNewest() {
        gallery.copy("a1b2", "Quartz", files)

        assertTrue(File(pictures, "Quartz/01.jpg").lastModified() > File(pictures, "Quartz/02.mp4").lastModified())
    }

    @Test
    fun removingDeletesOnlyTheCopiesAndTheFolderOnceEmpty() {
        gallery.copy("a1b2", "Quartz", files)
        gallery.copy("c3d4", "Amethyst", files)
        File(pictures, "Quartz/hers.jpg").writeBytes(byteArrayOf(7))

        gallery.remove("a1b2")
        gallery.remove("c3d4")

        assertEquals(listOf("Quartz/hers.jpg"), paths())
        assertFalse(gallery.has("a1b2"))
        assertFalse(File(pictures, "Amethyst").exists())
        assertEquals(emptyList<String>(), store.told())
    }

    @Test
    fun aFolderAlreadyThereWithPicturesInItIsLeftAlone() {
        File(pictures, "Quartz").mkdirs()
        File(pictures, "Quartz/01.jpg").writeBytes(byteArrayOf(7))

        gallery.copy("a1b2", "Quartz", files)

        assertEquals(listOf("Quartz (2)/01.jpg", "Quartz (2)/02.mp4", "Quartz/01.jpg"), paths())
    }

    @Test
    fun aCopyThatFailsPartwayLeavesNothing() {
        assertThrows(IOException::class.java) { gallery.copy("a1b2", "Quartz", files + File(own, "gone.jpg")) }

        assertEquals(emptyList<String>(), paths())
        assertEquals(emptyList<String>(), store.told())
        assertFalse(gallery.has("a1b2"))
    }

    @Test
    fun aCopyThatCantBeDeletedSaysSo() {
        gallery.copy("a1b2", "Quartz", files)
        // A folder with something in it, in the copy's place, can't be deleted as a file can.
        File(pictures, "Quartz/01.jpg").delete()
        File(pictures, "Quartz/01.jpg/inside").mkdirs()

        assertThrows(IOException::class.java) { gallery.remove("a1b2") }
        assertTrue(gallery.has("a1b2"))
    }

    @Test
    fun hiddenFilesLeftWhenTheAppWasKilledPartwayGoToo() {
        gallery.copy("a1b2", "Quartz", files)
        File(pictures, "Quartz/.copying-02.mp4").writeBytes(byteArrayOf(1))

        gallery.remove("a1b2")

        assertEquals(emptyList<String>(), paths())
        assertFalse(File(pictures, "Quartz").exists())
    }
}
