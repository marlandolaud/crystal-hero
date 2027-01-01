package com.crystallistings.app.gallery

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.GalleryFolderUnusable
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

/** Integration: listings' copies in a folder she picked, through a simulated documents provider, on every Android version. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [28, 29, 35])
class PickedFolderGalleryTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val storage = sharedStorage()
    private val shop = File(storage, "For sale").apply { mkdirs() }
    private val own = File(context.filesDir, "own").apply { mkdirs() }
    private lateinit var phone: FakePhoneStorage
    private lateinit var store: FakeMediaStore
    private var picked: String? = FakePhoneStorage.tree("For sale").toString()
    private val scanned = mutableListOf<String>()
    private var gallery = newGallery()

    private fun newGallery() = MediaStoreGallery(context, { picked }, { files -> scanned += files.map { it.relativeTo(storage).path } })

    /** In her order, which isn't the order of their names. */
    private val files by lazy { listOf(file("03.jpg", 3, 3), file("01.mp4", 1), file("02.jpg", 2, 2, 2)) }

    @Before
    fun setUp() {
        phone = FakePhoneStorage.install()
        store = FakeMediaStore.install()
    }

    private fun file(name: String, vararg bytes: Byte) = File(own, name).apply { writeBytes(bytes) }

    private fun putHers(path: String) = File(storage, path).apply { parentFile!!.mkdirs() }.writeBytes(byteArrayOf(7))

    @Test
    fun photosAndVideosGoTogetherUnchangedNamedInHerOrder() {
        gallery.copy("a1b2", "Quartz", files)

        assertEquals(listOf("For sale/Quartz/01.jpg", "For sale/Quartz/02.mp4", "For sale/Quartz/03.jpg"), storage.allFiles())
        assertEquals(listOf<Byte>(3, 3), File(shop, "Quartz/01.jpg").readBytes().toList())
        assertEquals(listOf<Byte>(1), File(shop, "Quartz/02.mp4").readBytes().toList())
        assertEquals(listOf<Byte>(2, 2, 2), File(shop, "Quartz/03.jpg").readBytes().toList())
        assertTrue(files.all { it.isFile })
    }

    @Test
    fun galleriesAreToldOfThemThePhotoSheWantsFirstLastSoItIsNewest() {
        gallery.copy("a1b2", "Quartz", files)

        assertEquals(listOf("For sale/Quartz/03.jpg", "For sale/Quartz/02.mp4", "For sale/Quartz/01.jpg"), scanned)
    }

    @Test
    fun everyFileHasAHiddenNameUntilAllAreWhole() {
        val seen = mutableListOf<List<String>>()
        phone.onWrite = { seen += storage.allFiles().filter { !File(it).name.startsWith(".") } }

        gallery.copy("a1b2", "Quartz", files)

        assertEquals(List(3) { emptyList<String>() }, seen)
    }

    @Test
    fun theWholeOfThePhonesStorageCanBeTheFolder() {
        picked = FakePhoneStorage.tree("").toString()

        gallery.copy("a1b2", "Quartz", files.take(1))

        assertEquals(listOf("Quartz/01.jpg"), storage.allFiles())
        gallery.remove("a1b2")
        assertEquals(emptyList<String>(), storage.allFiles())
    }

    @Test
    fun itKnowsWhichListingsHaveCopiesEvenAfterTheAppRestarts() {
        assertFalse(gallery.has("a1b2"))
        gallery.copy("a1b2", "Quartz", files)

        assertTrue(newGallery().has("a1b2"))
        assertFalse(newGallery().has("c3d4"))
    }

    @Test
    fun removingDeletesThisListingsCopiesAndNothingElse() {
        gallery.copy("a1b2", "Quartz", files)
        gallery.copy("c3d4", "Amethyst", files.take(1))
        putHers("For sale/Quartz/hers.jpg")

        gallery.remove("a1b2")

        assertEquals(listOf("For sale/Amethyst/01.jpg", "For sale/Quartz/hers.jpg"), storage.allFiles())
        assertFalse(gallery.has("a1b2"))
        assertTrue(gallery.has("c3d4"))
    }

    @Test
    fun anEmptiedFolderGoesTooButNotTheOneShePicked() {
        gallery.copy("a1b2", "Quartz", files)

        gallery.remove("a1b2")

        assertFalse(File(shop, "Quartz").exists())
        assertTrue(shop.exists())
    }

    @Test
    fun aFolderAlreadyThereIsLeftAlone() {
        putHers("For sale/Quartz/01.jpg")

        gallery.copy("a1b2", "Quartz", files.take(1))

        assertEquals(listOf("For sale/Quartz (2)/01.jpg", "For sale/Quartz/01.jpg"), storage.allFiles())
        assertEquals(listOf<Byte>(7), File(shop, "Quartz/01.jpg").readBytes().toList())
    }

    @Test
    fun twoListingsNeverShareAFolder() {
        gallery.copy("a1b2", "Quartz", files.take(1))
        gallery.copy("c3d4", "Quartz", files.take(1))

        assertEquals(listOf("For sale/Quartz (2)/01.jpg", "For sale/Quartz/01.jpg"), storage.allFiles())
    }

    @Test
    fun aCopyThatFailsPartwayLeavesNothing() {
        phone.failWritesFrom = 3

        val why = assertThrows(IOException::class.java) { gallery.copy("a1b2", "Quartz", files) }

        assertFalse(why is GalleryFolderUnusable)
        assertEquals(emptyList<String>(), storage.allFiles())
        assertFalse(File(shop, "Quartz").exists())
        assertFalse(gallery.has("a1b2"))
    }

    @Test
    fun ifTheyCantAllBeShownNoneAre() {
        phone.failRenames = true

        assertThrows(Exception::class.java) { gallery.copy("a1b2", "Quartz", files) }

        assertEquals(emptyList<String>(), storage.allFiles())
        assertFalse(gallery.has("a1b2"))
    }

    @Test
    fun aRemovalThatFailsSaysSoAndCanBeTriedAgain() {
        gallery.copy("a1b2", "Quartz", files)
        phone.failDeletes = true

        assertThrows(IOException::class.java) { gallery.remove("a1b2") }
        assertTrue(gallery.has("a1b2"))

        phone.failDeletes = false
        gallery.remove("a1b2")
        assertEquals(emptyList<String>(), storage.allFiles())
    }

    /** Copies Quartz until the third file, when the app is killed: an Error, which nothing in the app catches. */
    private fun killedWhileCopying() {
        var writes = 0
        phone.onWrite = { if (++writes == 3) throw ThreadDeath() }
        assertThrows(ThreadDeath::class.java) { gallery.copy("a1b2", "Quartz", files) }
        phone.onWrite = {}
        assertEquals(3, storage.allFiles().size)
        gallery = newGallery()
    }

    @Test
    fun copyingAgainAfterTheAppWasKilledPartwayLeavesNoHalfWrittenFiles() {
        killedWhileCopying()
        assertFalse(gallery.has("a1b2"))

        gallery.copy("a1b2", "Clear quartz", files.take(1))

        assertEquals(listOf("For sale/Clear quartz/01.jpg"), storage.allFiles())
        assertFalse(File(shop, "Quartz").exists())
    }

    @Test
    fun removingAfterTheAppWasKilledPartwayLeavesNoHalfWrittenFiles() {
        killedWhileCopying()

        gallery.remove("a1b2")

        assertEquals(emptyList<String>(), storage.allFiles())
    }

    private fun assertUnusable(copy: () -> Unit) {
        val why = assertThrows(GalleryFolderUnusable::class.java) { copy() }
        assertEquals("Your gallery folder can't be used any more. Pick another in Settings.", why.message)
    }

    @Test
    fun ifThePickedFolderIsGoneNothingIsCopiedAnywhere() {
        shop.delete()

        assertUnusable { gallery.copy("a1b2", "Quartz", files) }

        assertEquals(emptyList<String>(), storage.allFiles())
        assertEquals(emptyList<Any>(), store.everything())
        assertFalse(gallery.has("a1b2"))
    }

    @Test
    fun ifTheAppMayNoLongerWriteThereNothingIsCopiedAnywhere() {
        phone.denied = true

        assertUnusable { gallery.copy("a1b2", "Quartz", files) }

        assertEquals(emptyList<String>(), storage.allFiles())
        assertEquals(emptyList<Any>(), store.everything())
    }

    @Test
    fun copiesShePutSomewhereElseBeforeAreStillFoundAndRemoved() {
        gallery.copy("a1b2", "Quartz", files)
        picked = null

        assertTrue(gallery.has("a1b2"))
        gallery.remove("a1b2")

        assertEquals(emptyList<String>(), storage.allFiles())
        gallery.copy("a1b2", "Quartz", files.take(1))
        assertEquals(listOf("Pictures/Quartz/01.jpg"), storage.allFiles())
    }

    @Test
    fun copiesInPicturesAreStillRemovedOnceSheHasPickedAFolder() {
        picked = null
        gallery.copy("a1b2", "Quartz", files.take(1))
        picked = FakePhoneStorage.tree("For sale").toString()

        gallery.remove("a1b2")
        gallery.copy("a1b2", "Quartz", files.take(1))

        assertEquals(listOf("For sale/Quartz/01.jpg"), storage.allFiles())
    }

    @Test
    fun ifTheFolderWasDeletedWithItsCopiesTheListingHasNoneAndRemovingStillWorks() {
        gallery.copy("a1b2", "Quartz", files)
        File(shop, "Quartz").listFiles()!!.forEach { it.delete() }
        File(shop, "Quartz").delete()
        shop.delete()

        assertFalse(gallery.has("a1b2"))
        gallery.remove("a1b2")
        picked = null
        gallery.copy("a1b2", "Quartz", files.take(1))

        assertEquals(listOf("Pictures/Quartz/01.jpg"), storage.allFiles())
    }

    @Test
    fun withAccessTakenAwayCopiesStillThereAreNotForgotten() {
        gallery.copy("a1b2", "Quartz", files)
        phone.denied = true

        assertTrue(gallery.has("a1b2"))
        assertThrows(IOException::class.java) { gallery.remove("a1b2") }

        phone.denied = false
        gallery.remove("a1b2")
        assertEquals(emptyList<String>(), storage.allFiles())
    }
}
