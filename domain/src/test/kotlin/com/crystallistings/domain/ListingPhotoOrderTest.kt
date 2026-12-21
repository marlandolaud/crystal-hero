package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** Reordering and deleting a listing's photos and videos: listing.json's order is the one everything uses. */
class ListingPhotoOrderTest {

    @TempDir
    lateinit var root: File

    private val index = InMemoryListingIndex()
    private val clock = Clock.fixed(Instant.parse("2026-12-20T15:30:00Z"), ZoneId.of("America/New_York"))

    private fun listings() = Listings(root, index, clock, newId = { "a1b2" })

    private val folder get() = File(root, "2026/2026-12-20_quartz-necklace_a1b2")

    /** Quartz necklace with 01.jpg, 02.jpg, 03.mp4 and 04.jpg, each file holding its own name. */
    private fun quartz(): Listings = listings().apply {
        create(ListingForm("Quartz necklace"))
        listOf(Shot.Photo, Shot.Photo, Shot.Video, Shot.Photo).forEachIndexed { i, shot ->
            val capture = newCapture("a1b2", shot)
            capture.writeText("%02d.%s".format(i + 1, shot.extension))
            if (shot == Shot.Photo) addPhoto("a1b2", capture) else addVideo("a1b2", capture)
        }
    }

    private fun Listings.photos() = get("a1b2")!!.photos

    @Test
    fun `moving a photo changes the order in listing json and the index, not the file names`() {
        val listings = quartz()

        val listing = listings.movePhoto("a1b2", "04.jpg", 1)

        val order = listOf("01.jpg", "04.jpg", "02.jpg", "03.mp4")
        assertEquals(order, listing.photos)
        assertEquals(order, listings().photos())
        assertEquals(order, index.all().single().photos)
        assertEquals("04.jpg", File(folder, "04.jpg").readText())
        assertEquals("01.jpg", File(folder, "01.jpg").readText())
    }

    @Test
    fun `a photo can be moved to the front or the end`() {
        val listings = quartz()

        assertEquals(listOf("03.mp4", "01.jpg", "02.jpg", "04.jpg"), listings.movePhoto("a1b2", "03.mp4", 0).photos)
        assertEquals(listOf("01.jpg", "02.jpg", "04.jpg", "03.mp4"), listings.movePhoto("a1b2", "03.mp4", 3).photos)
    }

    @Test
    fun `moving a photo to where it already is changes nothing`() {
        val listings = quartz()

        assertEquals(listOf("01.jpg", "02.jpg", "03.mp4", "04.jpg"), listings.movePhoto("a1b2", "02.jpg", 1).photos)
    }

    @Test
    fun `a photo can't be moved past either end`() {
        val listings = quartz()

        assertThrows(IllegalArgumentException::class.java) { listings.movePhoto("a1b2", "01.jpg", 4) }
        assertThrows(IllegalArgumentException::class.java) { listings.movePhoto("a1b2", "01.jpg", -1) }
        assertEquals(listOf("01.jpg", "02.jpg", "03.mp4", "04.jpg"), listings.photos())
    }

    @Test
    fun `a file that isn't one of the listing's photos can't be moved`() {
        val listings = quartz()

        assertThrows(IllegalArgumentException::class.java) { listings.movePhoto("a1b2", "09.jpg", 0) }
    }

    @Test
    fun `the cover on Listings follows the first photo in the new order`() {
        val listings = quartz()

        listings.movePhoto("a1b2", "03.mp4", 0)

        assertEquals(File(folder, "03.mp4"), listings.summaries().single().cover)
    }

    @Test
    fun `deleting a photo removes it from listing json, the index and the folder`() {
        val listings = quartz()

        val listing = listings.deletePhoto("a1b2", "02.jpg")

        val left = listOf("01.jpg", "03.mp4", "04.jpg")
        assertEquals(left, listing.photos)
        assertEquals(left, listings().photos())
        assertEquals(left, index.all().single().photos)
        assertEquals(listOf("01.jpg", "03.mp4", "04.jpg", "listing.json"), folder.list()!!.sorted())
        assertEquals("Dec 20 · 2 photos, 1 video", listings.summaries().single().meta)
    }

    @Test
    fun `a video is deleted the same way`() {
        val listings = quartz()

        assertEquals(listOf("01.jpg", "02.jpg", "04.jpg"), listings.deletePhoto("a1b2", "03.mp4").photos)
        assertEquals(false, File(folder, "03.mp4").exists())
    }

    @Test
    fun `deleting the first photo makes the next one the cover, and deleting them all leaves none`() {
        val listings = quartz()

        listings.deletePhoto("a1b2", "01.jpg")
        assertEquals(File(folder, "02.jpg"), listings.summaries().single().cover)

        listOf("02.jpg", "03.mp4", "04.jpg").forEach { listings.deletePhoto("a1b2", it) }
        assertEquals(null, listings.summaries().single().cover)
        assertEquals(listOf("listing.json"), folder.list()!!.toList())
    }

    @Test
    fun `a file that isn't one of the listing's photos is not deleted`() {
        val listings = quartz()
        File(folder, "09.jpg").writeText("not listed")

        assertThrows(IllegalArgumentException::class.java) { listings.deletePhoto("a1b2", "09.jpg") }
        assertThrows(IllegalArgumentException::class.java) { listings.deletePhoto("a1b2", "listing.json") }

        assertEquals("not listed", File(folder, "09.jpg").readText())
        assertEquals(true, File(folder, "listing.json").isFile)
    }

    @Test
    fun `a photo whose file is already gone is still taken off the listing`() {
        val listings = quartz()
        File(folder, "02.jpg").delete()

        assertEquals(listOf("01.jpg", "03.mp4", "04.jpg"), listings.deletePhoto("a1b2", "02.jpg").photos)
    }

    @Test
    fun `a photo is kept if listing json can't be rewritten`() {
        val listings = quartz()
        // listing.json can't be rewritten: its temp file's name is taken by a folder.
        File(folder, "listing.json.tmp").mkdir()

        assertThrows(Exception::class.java) { listings.deletePhoto("a1b2", "02.jpg") }

        assertEquals("02.jpg", File(folder, "02.jpg").readText())
        assertEquals(listOf("01.jpg", "02.jpg", "03.mp4", "04.jpg"), listings.photos())
    }

    @Test
    fun `a listing that isn't on the phone has no photos to move or delete`() {
        val listings = quartz()

        assertThrows(IllegalStateException::class.java) { listings.movePhoto("zzzz", "01.jpg", 0) }
        assertThrows(IllegalStateException::class.java) { listings.deletePhoto("zzzz", "01.jpg") }
    }

    @Test
    fun `an item is moved within a list by taking it out and putting it back at its new position`() {
        val list = listOf("a", "b", "c", "d")

        assertEquals(listOf("c", "a", "b", "d"), list.moved("c", 0))
        assertEquals(listOf("b", "c", "d", "a"), list.moved("a", 3))
        assertEquals(listOf("a", "c", "b", "d"), list.moved("b", 2))
        assertEquals(list, list.moved("b", 1))
    }

    @Test
    fun `a deleted photo leaves nothing behind in the folder, hidden or not`() {
        val listings = quartz()

        listings.deletePhoto("a1b2", "01.jpg")

        assertEquals(listOf("02.jpg", "03.mp4", "04.jpg", "listing.json"), folder.list()!!.sorted())
    }

    @Test
    fun `a photo whose listing json can't be rewritten keeps its own name`() {
        val listings = quartz()
        File(folder, "listing.json.tmp").mkdir()

        assertThrows(Exception::class.java) { listings.deletePhoto("a1b2", "02.jpg") }

        assertEquals(listOf("01.jpg", "02.jpg", "03.mp4", "04.jpg", "listing.json", "listing.json.tmp"), folder.list()!!.sorted())
    }
}
