package com.crystallistings.app.gallery

import android.content.Context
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

/** Integration: on Android 10 alone, Pictures takes no videos, so a listing's go to Movies. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [29])
class Android10GalleryTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val storage = sharedStorage()
    private lateinit var store: FakeMediaStore
    private val gallery = MediaStoreGallery(context)
    private val files = listOf("01.jpg" to 1, "02.mp4" to 2, "03.jpg" to 3)
        .map { (name, byte) -> File(context.filesDir, name).apply { writeBytes(byteArrayOf(byte.toByte())) } }

    @Before
    fun setUp() {
        store = FakeMediaStore.install()
    }

    private fun paths() = store.shown().map { it.path }

    @Test
    fun photosGoToPicturesAndVideosToMovies() {
        gallery.copy("a1b2", "Quartz", files)

        assertEquals(listOf("Movies/Quartz/02.mp4", "Pictures/Quartz/01.jpg", "Pictures/Quartz/03.jpg"), paths())
    }

    @Test
    fun removingClearsBoth() {
        gallery.copy("a1b2", "Quartz", files)

        gallery.remove("a1b2")

        assertEquals(emptyList<Any>(), store.everything())
        assertFalse(File(storage, "Pictures/Quartz").exists())
        assertFalse(File(storage, "Movies/Quartz").exists())
    }

    @Test
    fun aVideoLeftAloneStillCountsAsACopy() {
        gallery.copy("a1b2", "Quartz", files)
        store.shown().filter { it.path.startsWith("Pictures") }.forEach(store::deleteInGallery)

        assertTrue(gallery.has("a1b2"))
    }

    @Test
    fun aFailedCopyLeavesNothingInEither() {
        store.failWritesFrom = 3

        assertThrows(IOException::class.java) { gallery.copy("a1b2", "Quartz", files) }

        assertEquals(emptyList<Any>(), store.everything())
        assertFalse(File(storage, "Pictures/Quartz").exists())
        assertFalse(File(storage, "Movies/Quartz").exists())
    }

    @Test
    fun aFolderOfHersInMoviesIsKeptOutOfToo() {
        store.addForeign("Movies/Quartz/", "hers.mp4")

        gallery.copy("a1b2", "Quartz", files)

        assertEquals(
            listOf("Movies/Quartz (2)/02.mp4", "Movies/Quartz/hers.mp4", "Pictures/Quartz (2)/01.jpg", "Pictures/Quartz (2)/03.jpg"),
            paths(),
        )
    }
}
