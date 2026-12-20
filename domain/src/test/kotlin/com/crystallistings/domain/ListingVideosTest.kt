package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** Videos recorded into a listing: numbered MP4s among its photos, stored exactly as the camera wrote them. */
class ListingVideosTest {

    @TempDir
    lateinit var root: File

    private val index = InMemoryListingIndex()
    private val clock = Clock.fixed(Instant.parse("2026-12-20T15:30:00Z"), ZoneId.of("America/New_York"))
    private val listings by lazy { Listings(root, index, clock, newId = { "a1b2" }).apply { create(ListingForm("Quartz necklace")) } }
    private val folder get() = File(root, "2026/2026-12-20_quartz-necklace_a1b2")

    private fun shoot() = listings.addPhoto("a1b2", listings.newCapture("a1b2").apply { writeText("jpeg") })

    private fun record(bytes: ByteArray = byteArrayOf(0, 0, 0, 24, 'f'.code.toByte())): Listing {
        val capture = listings.newCapture("a1b2", Shot.Video)
        capture.writeBytes(bytes)
        return listings.addVideo("a1b2", capture)
    }

    @Test
    fun `a video is stored byte for byte as the next numbered mp4 and listed in listing json`() {
        shoot()
        val recorded = ByteArray(4096) { (it * 7).toByte() }

        val listing = record(recorded)

        assertEquals(listOf("01.jpg", "02.mp4"), listing.photos)
        assertEquals(recorded.toList(), File(folder, "02.mp4").readBytes().toList())
        assertEquals(listOf("01.jpg", "02.mp4"), listings.get("a1b2")!!.photos)
        assertEquals(listOf("01.jpg", "02.mp4"), index.all().single().photos)
        assertEquals(listOf("01.jpg", "02.mp4", "listing.json"), folder.list()!!.sorted())
    }

    @Test
    fun `photos after a video carry on the numbering`() {
        record()

        val listing = shoot()

        assertEquals(listOf("01.mp4", "02.jpg"), listing.photos)
    }

    @Test
    fun `a video capture is a hidden mp4 in the listing folder`() {
        val capture = listings.newCapture("a1b2", Shot.Video)

        assertEquals(folder, capture.parentFile)
        assertEquals(true, capture.name.startsWith(".capture-"))
        assertEquals(true, capture.name.endsWith(".mp4"))
    }

    @Test
    fun `a photo capture is a hidden jpg`() {
        assertEquals(true, listings.newCapture("a1b2", Shot.Photo).name.endsWith(".jpg"))
    }

    @Test
    fun `the camera counts the video`() {
        shoot()
        record()

        assertEquals("Dec 20 · 1 photo, 1 video", listings.summaries().single().meta)
    }

    @Test
    fun `a video whose listing json can't be written is not left behind as a numbered file`() {
        val capture = listings.newCapture("a1b2", Shot.Video).apply { writeText("clip") }
        File(folder, "listing.json.tmp").mkdir()

        assertThrows(Exception::class.java) { listings.addVideo("a1b2", capture) }

        assertEquals(false, File(folder, "01.mp4").exists())
        assertEquals("clip", capture.readText())
    }
}
