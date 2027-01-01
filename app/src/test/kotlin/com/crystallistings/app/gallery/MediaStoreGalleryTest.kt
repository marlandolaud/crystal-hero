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
import java.io.File
import java.io.IOException

/** Integration: listings' copies in the gallery on Android 10 and later, against a simulated MediaStore. */
@RunWith(AndroidJUnit4::class)
class MediaStoreGalleryTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var store: FakeMediaStore
    private lateinit var gallery: MediaStoreGallery
    private val own = File(context.filesDir, "own").apply { mkdirs() }

    /** In her order, which isn't the order of their names. */
    private val files by lazy { listOf(file("03.jpg", 3, 3), file("01.mp4", 1), file("02.jpg", 2, 2, 2)) }

    @Before
    fun setUp() {
        store = FakeMediaStore.install()
        gallery = MediaStoreGallery(context)
    }

    private fun file(name: String, vararg bytes: Byte) = File(own, name).apply { writeBytes(bytes) }

    private fun paths() = store.shown().map { it.path }

    @Test
    fun everyPhotoAndVideoIsCopiedUnchangedNamedInHerOrder() {
        gallery.copy("a1b2", "2026-12-27 Quartz", files)

        assertEquals(
            listOf(
                Triple("Pictures/2026-12-27 Quartz/01.jpg", "image/jpeg", listOf<Byte>(3, 3)),
                Triple("Pictures/2026-12-27 Quartz/02.mp4", "video/mp4", listOf<Byte>(1)),
                Triple("Pictures/2026-12-27 Quartz/03.jpg", "image/jpeg", listOf<Byte>(2, 2, 2)),
            ),
            store.shown().map { Triple(it.path, it.type, it.bytes) },
        )
        assertTrue(files.all { it.isFile })
    }

    @Test
    fun theFirstPhotoIsTheNewestForPickersThatShowTheNewestFirst() {
        gallery.copy("a1b2", "Quartz", files)

        assertEquals(paths(), store.shown().sortedByDescending { it.id }.map { it.path })
    }

    @Test
    fun nothingShowsInOtherAppsUntilEveryFileIsWhole() {
        val seen = mutableListOf<Int>()
        store.onWrite = { seen += store.shown().size }

        gallery.copy("a1b2", "Quartz", files)

        assertEquals(listOf(0, 0, 0), seen)
    }

    @Test
    fun itKnowsWhichListingsHaveCopiesEvenAfterTheAppRestarts() {
        assertFalse(gallery.has("a1b2"))
        gallery.copy("a1b2", "Quartz", files)

        val restarted = MediaStoreGallery(context)
        assertTrue(restarted.has("a1b2"))
        assertFalse(restarted.has("c3d4"))
    }

    @Test
    fun copyingAgainWhileTheCopiesAreThereAddsNothing() {
        gallery.copy("a1b2", "Quartz", files)

        gallery.copy("a1b2", "Quartz renamed", files)

        assertEquals(3, store.everything().size)
    }

    @Test
    fun removingDeletesThisListingsCopiesAndNothingElse() {
        gallery.copy("a1b2", "Quartz", files)
        gallery.copy("c3d4", "Amethyst", files.take(1))
        store.addForeign("Pictures/Quartz/", "hers.jpg")

        gallery.remove("a1b2")

        assertEquals(listOf("Pictures/Amethyst/01.jpg", "Pictures/Quartz/hers.jpg"), paths())
        assertFalse(gallery.has("a1b2"))
        assertTrue(gallery.has("c3d4"))
        assertTrue(files.all { it.isFile })
    }

    @Test
    fun removingFromAListingWithNoCopiesDoesNothing() {
        store.addForeign("Pictures/Quartz/", "hers.jpg")

        gallery.remove("a1b2")

        assertEquals(1, store.shown().size)
    }

    @Test
    fun anEmptiedFolderGoesToo() {
        gallery.copy("a1b2", "Quartz", files)

        gallery.remove("a1b2")

        assertFalse(File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Quartz").exists())
    }

    @Test
    fun onceSheHasDeletedAllTheCopiesInHerGalleryAppThereAreNoneAndTheyCanBeCopiedAgain() {
        gallery.copy("a1b2", "Quartz", files)
        store.shown().forEach(store::deleteInGallery)

        assertFalse(gallery.has("a1b2"))
        gallery.copy("a1b2", "Quartz", files)

        assertEquals("Pictures/Quartz/01.jpg", paths().first())
    }

    @Test
    fun whenSheHasDeletedSomeRemovingClearsTheRest() {
        gallery.copy("a1b2", "Quartz", files)
        store.deleteInGallery(store.shown().first())

        assertTrue(gallery.has("a1b2"))
        gallery.remove("a1b2")

        assertEquals(emptyList<String>(), paths())
    }

    @Test
    fun twoListingsNeverShareAFolder() {
        gallery.copy("a1b2", "Quartz", files.take(1))
        gallery.copy("c3d4", "Quartz", files.take(1))

        assertEquals(listOf("Pictures/Quartz (2)/01.jpg", "Pictures/Quartz/01.jpg"), paths())
        gallery.remove("a1b2")
        assertEquals(listOf("Pictures/Quartz (2)/01.jpg"), paths())
    }

    @Test
    fun aRemovedListingsFolderNameIsFreeAgain() {
        gallery.copy("a1b2", "Quartz", files.take(1))
        gallery.remove("a1b2")

        gallery.copy("c3d4", "Quartz", files.take(1))

        assertEquals(listOf("Pictures/Quartz/01.jpg"), paths())
    }

    @Test
    fun aCopyThatFailsPartwayLeavesNothing() {
        store.failWritesFrom = 3

        assertThrows(IOException::class.java) { gallery.copy("a1b2", "Quartz", files) }

        assertEquals(emptyList<Any>(), store.everything())
        assertFalse(gallery.has("a1b2"))
    }

    @Test
    fun ifTheCopiesCantAllBeShownNoneAre() {
        store.failPublishing = true

        assertThrows(IOException::class.java) { gallery.copy("a1b2", "Quartz", files) }

        assertEquals(emptyList<Any>(), store.everything())
        assertFalse(gallery.has("a1b2"))
    }

    @Test
    fun aCopyThatFailsAndCantBeTakenBackCanStillBeRemovedLater() {
        store.failPublishing = true
        store.failDeletes = true
        assertThrows(IOException::class.java) { gallery.copy("a1b2", "Quartz", files) }
        assertTrue(gallery.has("a1b2"))

        store.failDeletes = false
        gallery.remove("a1b2")

        assertEquals(emptyList<String>(), paths())
    }

    @Test
    fun aRemovalThatFailsSaysSoAndCanBeTriedAgain() {
        gallery.copy("a1b2", "Quartz", files)
        store.failDeletes = true

        assertThrows(IOException::class.java) { gallery.remove("a1b2") }
        assertTrue(gallery.has("a1b2"))

        store.failDeletes = false
        gallery.remove("a1b2")
        assertEquals(emptyList<String>(), paths())
    }

    /** Copies Quartz until the third file, when the app is killed: an Error, which nothing in the app catches. */
    private fun killedWhileCopying() {
        var writes = 0
        store.onWrite = { if (++writes == 3) throw ThreadDeath() }
        assertThrows(ThreadDeath::class.java) { gallery.copy("a1b2", "Quartz", files) }
        store.onWrite = {}
        assertEquals(3, store.everything().size)
        gallery = MediaStoreGallery(context)
    }

    @Test
    fun copyingAgainAfterTheAppWasKilledPartwayLeavesNoHalfWrittenFiles() {
        killedWhileCopying()
        assertFalse(gallery.has("a1b2"))

        // Under a new name, as when she has changed the description since.
        gallery.copy("a1b2", "Clear quartz", files)

        assertEquals(paths(), store.everything().map { it.path })
        assertEquals("Pictures/Clear quartz/01.jpg", paths().first())
    }

    @Test
    fun removingAfterTheAppWasKilledPartwayLeavesNoHalfWrittenFiles() {
        killedWhileCopying()

        gallery.remove("a1b2")

        assertEquals(emptyList<Any>(), store.everything())
    }
}
