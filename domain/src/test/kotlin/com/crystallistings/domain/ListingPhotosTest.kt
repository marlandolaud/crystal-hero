package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** Photos taken into a listing: numbered files in its folder, listed in its listing.json. */
class ListingPhotosTest {

    @TempDir
    lateinit var root: File

    private val index = InMemoryListingIndex()
    private val ids = ArrayDeque(listOf("a1b2", "c3d4"))
    private val clock = Clock.fixed(Instant.parse("2026-12-20T15:30:00Z"), ZoneId.of("America/New_York"))

    private fun listings() = Listings(root, index, clock, newId = { ids.removeFirst() })

    private val folder get() = File(root, "2026/2026-12-20_quartz-necklace_a1b2")

    /** What the camera does: writes a JPEG into the file it is handed. */
    private fun shoot(listings: Listings, bytes: String = "jpeg"): Listing {
        val capture = listings.newCapture("a1b2")
        capture.writeText(bytes)
        return listings.addPhoto("a1b2", capture)
    }

    private fun quartz(listings: Listings = listings()) = listings.apply { create(ListingForm("Quartz necklace")) }

    @Test
    fun `a photo is saved as 01 jpg in the listing folder and listed in listing json`() {
        val listings = quartz()

        val listing = shoot(listings, "first shot")

        assertEquals(listOf("01.jpg"), listing.photos)
        assertEquals("first shot", File(folder, "01.jpg").readText())
        assertEquals(listOf("01.jpg"), listings().get("a1b2")!!.photos)
        assertEquals(listOf("01.jpg"), index.all().single().photos)
        assertEquals(listOf("01.jpg", "listing.json"), folder.list()!!.sorted())
    }

    @Test
    fun `each shot is appended under the next number`() {
        val listings = quartz()

        repeat(2) { shoot(listings) }
        val listing = shoot(listings, "third")

        assertEquals(listOf("01.jpg", "02.jpg", "03.jpg"), listing.photos)
        assertEquals("third", File(folder, "03.jpg").readText())
    }

    @Test
    fun `numbers go past 99 without a clash`() {
        val listings = quartz()

        repeat(100) { shoot(listings) }

        assertEquals("99.jpg", listings.get("a1b2")!!.photos[98])
        assertEquals("100.jpg", listings.get("a1b2")!!.photos[99])
    }

    @Test
    fun `a numbered file already in the folder is never overwritten`() {
        val listings = quartz()
        shoot(listings)
        // Left by something else (a later ticket's video, or a photo dropped from the list): keep it.
        File(folder, "02.mp4").writeText("video")
        File(folder, "notes.txt").writeText("not a shot")

        val listing = shoot(listings)

        assertEquals(listOf("01.jpg", "03.jpg"), listing.photos)
        assertEquals("video", File(folder, "02.mp4").readText())
    }

    @Test
    fun `a capture file is hidden and in the listing folder until it is added`() {
        val listings = quartz()

        val capture = listings.newCapture("a1b2")

        assertEquals(folder, capture.parentFile)
        assertEquals(true, capture.name.startsWith("."))
        assertEquals(emptyList<String>(), listings.get("a1b2")!!.photos)
    }

    @Test
    fun `a photo whose listing json can't be written is not left behind as a numbered file`() {
        val listings = quartz()
        val capture = listings.newCapture("a1b2").apply { writeText("shot") }
        // listing.json can't be rewritten: its temp file's name is taken by a folder.
        File(folder, "listing.json.tmp").mkdir()

        assertThrows(Exception::class.java) { listings.addPhoto("a1b2", capture) }

        assertEquals(false, File(folder, "01.jpg").exists())
        assertEquals("shot", capture.readText())
        assertEquals(emptyList<String>(), listings.get("a1b2")!!.photos)
    }

    @Test
    fun `the photo files are listed in display order`() {
        val listings = quartz()
        repeat(2) { shoot(listings) }

        assertEquals(listOf(File(folder, "01.jpg"), File(folder, "02.jpg")), listings.photoFiles("a1b2"))
    }

    @Test
    fun `a listing that isn't on the phone has no photo files`() {
        assertEquals(emptyList<File>(), listings().photoFiles("zzzz"))
    }

    @Test
    fun `listings show the first photo as the cover and the updated count`() {
        val listings = quartz()
        listings.create(ListingForm("Citrine point"))
        repeat(2) { shoot(listings) }

        val summaries = listings.summaries().associateBy { it.title }

        assertEquals(File(folder, "01.jpg"), summaries.getValue("Quartz necklace").cover)
        assertEquals("Dec 20 · 2 photos", summaries.getValue("Quartz necklace").meta)
        assertEquals(null, summaries.getValue("Citrine point").cover)
    }

    @Test
    fun `a listing whose folder is gone has no cover`() {
        val listings = quartz()
        shoot(listings)
        folder.deleteRecursively()

        assertEquals(null, listings.summaries().single().cover)
    }

    @Test
    fun `the camera counts photos and videos the way she'd say them`() {
        assertEquals("0 photos", mediaCount(emptyList()))
        assertEquals("1 photo", mediaCount(listOf("01.jpg")))
        assertEquals("2 photos", mediaCount(listOf("01.jpg", "02.jpg")))
        assertEquals("5 photos, 1 video", mediaCount(listOf("01.jpg", "02.mp4", "03.jpg", "04.jpg", "05.jpg", "06.jpg")))
        assertEquals("1 photo, 2 videos", mediaCount(listOf("01.mp4", "02.jpg", "03.MP4")))
    }

    @Test
    fun `photos are kept after the title is edited`() {
        val listings = quartz()
        shoot(listings)

        listings.update("a1b2", ListingForm("Rose quartz necklace"))
        val capture = listings.newCapture("a1b2").apply { writeText("after rename") }
        listings.addPhoto("a1b2", capture)

        val renamed = File(root, "2026/2026-12-20_rose-quartz-necklace_a1b2")
        assertEquals(listOf("01.jpg", "02.jpg"), listings.get("a1b2")!!.photos)
        assertEquals("after rename", File(renamed, "02.jpg").readText())
    }
}
