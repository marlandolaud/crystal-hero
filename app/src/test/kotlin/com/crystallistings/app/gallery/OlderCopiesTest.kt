package com.crystallistings.app.gallery

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** Integration: copies version 0.2.0 made in DCIM, its record of them naming no place, once copies go to Pictures. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [28, 35])
class OlderCopiesTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val storage = sharedStorage()
    private val photo = File(context.filesDir, "01.jpg").apply { writeBytes(byteArrayOf(1, 2)) }
    private val gallery = MediaStoreGallery(context)

    @Before
    fun setUp() {
        val store = FakeMediaStore.install()
        store.addOwn("DCIM/Quartz/", "01.jpg")
        store.addOwn("DCIM/Quartz/", "02.mp4")
        context.getSharedPreferences("gallery", Context.MODE_PRIVATE).edit().putString("a1b2", "Quartz\n01.jpg\n02.mp4").commit()
    }

    @Test
    fun theyAreStillKnownAndCanBeRemoved() {
        assertTrue(gallery.has("a1b2"))

        gallery.remove("a1b2")

        assertFalse(gallery.has("a1b2"))
        assertEquals(emptyList<String>(), storage.allFiles())
        assertFalse(File(storage, "DCIM/Quartz").exists())
    }

    @Test
    fun copyingWhileTheyAreThereAddsNothing() {
        gallery.copy("a1b2", "Quartz", listOf(photo))

        assertEquals(listOf("DCIM/Quartz/01.jpg", "DCIM/Quartz/02.mp4"), storage.allFiles())
    }

    @Test
    fun onceRemovedCopyingAgainGoesToPictures() {
        gallery.remove("a1b2")

        gallery.copy("a1b2", "Quartz", listOf(photo))

        assertEquals(listOf("Pictures/Quartz/01.jpg"), storage.allFiles())
        assertTrue(MediaStoreGallery(context).has("a1b2"))
    }
}
