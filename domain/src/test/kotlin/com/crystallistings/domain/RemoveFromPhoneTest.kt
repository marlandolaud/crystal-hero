package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** Remove from phone: the full-size files go once the listing is on the share; small thumbnails stay. */
class RemoveFromPhoneTest {

    @TempDir
    lateinit var root: File

    private val index = InMemoryListingIndex()
    private val ids = ArrayDeque(listOf("a1b2", "c3d4"))
    private val clock = Clock.fixed(Instant.parse("2026-12-20T15:30:00Z"), ZoneId.of("America/New_York"))
    private val listings by lazy { Listings(root, index, clock, newId = { ids.removeFirst() }) }

    private val folder get() = File(root, "2026/2026-12-20_quartz-necklace_a1b2")
    private val thumbs get() = File(folder, ".thumbs")

    /** Stands in for the app's thumbnailer: writes "thumb of <name>". */
    private val thumbnail: (File, File) -> Unit = { source, into -> into.writeText("thumb of ${source.name}") }

    /** Quartz necklace with a photo, a video and another photo. */
    private fun quartz(): Listing {
        listings.create(ListingForm("Quartz necklace"))
        listings.addPhoto("a1b2", listings.newCapture("a1b2").apply { writeText("photo one") })
        listings.addVideo("a1b2", listings.newCapture("a1b2", Shot.Video).apply { writeText("video") })
        return listings.addPhoto("a1b2", listings.newCapture("a1b2").apply { writeText("photo three") })
    }

    private fun onShare() = listings.markUploaded("a1b2", Instant.parse("2026-12-20T16:00:00Z"))

    @Test
    fun `a listing on the share loses its full-size files and keeps a thumbnail of each`() {
        quartz()
        onShare()

        listings.removeFromPhone("a1b2", thumbnail)

        assertEquals(listOf(".thumbs", "listing.json"), folder.list()!!.sorted())
        assertEquals(listOf("01.jpg.jpg", "02.mp4.jpg", "03.jpg.jpg"), thumbs.list()!!.sorted())
        assertEquals("thumb of 02.mp4", File(thumbs, "02.mp4.jpg").readText())
    }

    @Test
    fun `the listing itself stays, on the share, with its files in order`() {
        quartz()
        val uploaded = onShare()

        val listing = listings.removeFromPhone("a1b2", thumbnail)

        assertEquals(uploaded, listing)
        assertEquals(uploaded, listings.get("a1b2"))
        assertEquals(listOf("01.jpg", "02.mp4", "03.jpg"), index.all().single().photos)
    }

    @Test
    fun `a listing not on the share keeps every file`() {
        quartz()

        assertThrows(IllegalStateException::class.java) { listings.removeFromPhone("a1b2", thumbnail) }

        assertEquals(listOf("01.jpg", "02.mp4", "03.jpg", "listing.json"), folder.list()!!.sorted())
    }

    @Test
    fun `a thumbnail that can't be made is skipped and the file still goes`() {
        quartz()
        onShare()

        listings.removeFromPhone("a1b2") { source, into ->
            into.writeText("half")
            if (source.name == "02.mp4") throw IOException("no frame")
            into.writeText("thumb")
        }

        assertEquals(listOf(".thumbs", "listing.json"), folder.list()!!.sorted())
        assertEquals(listOf("01.jpg.jpg", "03.jpg.jpg"), thumbs.list()!!.sorted())
    }

    @Test
    fun `removing again after it was cut short keeps the thumbnails already made`() {
        quartz()
        onShare()
        listings.removeFromPhone("a1b2", thumbnail)
        // Cut short: one file came back, e.g. a delete that didn't finish.
        File(folder, "03.jpg").writeText("photo three")

        listings.removeFromPhone("a1b2") { source, into -> into.writeText("again ${source.name}") }

        assertEquals("thumb of 01.jpg", File(thumbs, "01.jpg.jpg").readText())
        assertEquals("again 03.jpg", File(thumbs, "03.jpg.jpg").readText())
        assertEquals(listOf(".thumbs", "listing.json"), folder.list()!!.sorted())
    }

    @Test
    fun `full size files are on the phone until removed`() {
        quartz()
        assertTrue(listings.onPhone("a1b2"))
        onShare()
        assertTrue(listings.onPhone("a1b2"))

        listings.removeFromPhone("a1b2", thumbnail)

        assertFalse(listings.onPhone("a1b2"))
    }

    @Test
    fun `a listing without photos has nothing on the phone to remove`() {
        listings.create(ListingForm("Quartz necklace"))

        assertFalse(listings.onPhone("a1b2"))
        assertFalse(listings.onPhone("zzzz"))
    }

    @Test
    fun `previews are the full-size files while on the phone, then the thumbnails`() {
        quartz()
        assertEquals(listings.photoFiles("a1b2"), listings.previewFiles("a1b2"))
        onShare()

        listings.removeFromPhone("a1b2", thumbnail)

        assertEquals(
            listOf(File(thumbs, "01.jpg.jpg"), File(thumbs, "02.mp4.jpg"), File(thumbs, "03.jpg.jpg")),
            listings.previewFiles("a1b2"),
        )
        assertEquals(emptyList<File>(), listings.previewFiles("zzzz"))
    }

    @Test
    fun `listings show the cover's thumbnail once it is removed`() {
        quartz()
        onShare()

        listings.removeFromPhone("a1b2", thumbnail)

        assertEquals(File(thumbs, "01.jpg.jpg"), listings.summaries().single().cover)
    }

    @Test
    fun `a thumbnail is never taken for a listing's photo`() {
        quartz()
        onShare()
        listings.removeFromPhone("a1b2", thumbnail)

        listings.rebuildIndex()

        assertEquals(listOf("Quartz necklace"), index.all().map { it.title })
        assertEquals(listOf("01.jpg", "02.mp4", "03.jpg"), index.all().single().photos)
    }

    @Test
    fun `a photo taken after it went to the share puts it back on the phone, so nothing unsent is removed`() {
        quartz()
        onShare()

        val listing = listings.addPhoto("a1b2", listings.newCapture("a1b2").apply { writeText("photo four") })

        assertEquals(ListingStatus.Draft, listing.status)
        assertEquals(null, listing.uploadedAt)
        assertEquals(ListingStatus.Draft, listings.get("a1b2")!!.status)
        assertThrows(IllegalStateException::class.java) { listings.removeFromPhone("a1b2", thumbnail) }
        assertTrue(File(folder, "04.jpg").exists())
    }

    @Test
    fun `a photo edited after it went to the share puts it back on the phone`() {
        quartz()
        onShare()

        listings.replacePhoto("a1b2", "01.jpg") { it.writeText("cropped") }

        assertEquals(ListingStatus.Draft, listings.get("a1b2")!!.status)
    }

    @Test
    fun `a photo deleted or moved after it went to the share puts it back on the phone`() {
        quartz()
        onShare()
        assertEquals(ListingStatus.Draft, listings.deletePhoto("a1b2", "03.jpg").status)
        onShare()

        assertEquals(ListingStatus.Draft, listings.movePhoto("a1b2", "02.mp4", 0).status)
    }
}
