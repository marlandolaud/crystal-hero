package com.crystallistings.domain

import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** Send to share: a listing's folder copied to the share, file by file, with listing.json last. */
class ShareUploadTest {

    @TempDir
    lateinit var root: File

    private val index = InMemoryListingIndex()
    private val remote = InMemoryRemoteFiles()
    private val created = Instant.parse("2026-12-20T15:30:00Z")
    private var now = Instant.parse("2026-12-21T09:15:00Z")
    private val clock = object : Clock() {
        override fun getZone(): ZoneId = ZoneId.of("America/New_York")
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = now
    }

    private val listings by lazy {
        val atCreation = Clock.fixed(created, clock.zone)
        Listings(root, index, atCreation, newId = { "a1b2" }).apply { create(ListingForm("Quartz necklace", "Clear quartz")) }
        Listings(root, index, clock, newId = { error("no new listings") })
    }

    private val upload by lazy { ShareUpload(listings, clock) }

    private val folder = "2026/2026-12-20_quartz-necklace_a1b2"

    /** Adds a photo or video with these bytes to the listing, as the camera would. */
    private fun shoot(bytes: String, shot: Shot = Shot.Photo) {
        val capture = listings.newCapture("a1b2", shot)
        capture.writeText(bytes)
        if (shot == Shot.Photo) listings.addPhoto("a1b2", capture) else listings.addVideo("a1b2", capture)
    }

    @Test
    fun `every file lands in the listing's folder under its year, with its own name and bytes`() {
        shoot("first photo")
        shoot("a video", Shot.Video)

        upload.send("a1b2", remote)

        assertEquals("first photo", remote.text("$folder/01.jpg"))
        assertEquals("a video", remote.text("$folder/02.mp4"))
        assertEquals(setOf("$folder/01.jpg", "$folder/02.mp4", "$folder/listing.json"), remote.files.keys)
    }

    @Test
    fun `listing json on the share says uploaded, and when`() {
        shoot("first photo")

        upload.send("a1b2", remote)

        assertEquals(
            Json.parseToJsonElement(
                """
                {
                  "id": "a1b2",
                  "title": "Quartz necklace",
                  "description": "Clear quartz",
                  "price": null,
                  "createdAt": "2026-12-20T15:30:00Z",
                  "photos": ["01.jpg"],
                  "status": "uploaded",
                  "uploadedAt": "2026-12-21T09:15:00Z"
                }
                """,
            ),
            Json.parseToJsonElement(remote.text("$folder/listing.json")),
        )
    }

    @Test
    fun `listing json is the last file to land, so a folder without it is known to be incomplete`() {
        shoot("first photo")
        shoot("second photo")

        upload.send("a1b2", remote)

        val landed = remote.calls.filter { it.startsWith("rename") || it.startsWith("write") }.last()
        assertEquals(true, landed.endsWith("$folder/listing.json"), landed)
    }

    @Test
    fun `each file is written as a part file and renamed once it is all there`() {
        shoot("first photo")

        upload.send("a1b2", remote)

        assertEquals(
            listOf(
                "write $folder/01.jpg.part",
                "rename $folder/01.jpg.part $folder/01.jpg",
                "write $folder/listing.json.part",
                "rename $folder/listing.json.part $folder/listing.json",
            ),
            remote.calls.filter { it.startsWith("write") || it.startsWith("rename") },
        )
    }

    @Test
    fun `each part file's size on the share is checked against the phone's before it is renamed`() {
        shoot("first photo")

        upload.send("a1b2", remote)

        val calls = remote.calls
        assertEquals(calls.indexOf("size $folder/01.jpg.part") + 1, calls.indexOf("rename $folder/01.jpg.part $folder/01.jpg"))
        assertEquals(
            calls.indexOf("size $folder/listing.json.part") + 1,
            calls.indexOf("rename $folder/listing.json.part $folder/listing.json"),
        )
    }

    @Test
    fun `a file that lands the wrong size stops the upload and is deleted`() {
        shoot("first photo")
        shoot("second photo")
        remote.shortWrites += "$folder/02.jpg.part"

        val failure = assertThrows<UploadCheckFailed> { upload.send("a1b2", remote) }

        assertEquals("02.jpg is 11 bytes on the share, not 12", failure.message)
        assertEquals(setOf("$folder/01.jpg"), remote.files.keys)
        assertEquals(ListingStatus.Draft, listings.get("a1b2")!!.status)
        assertEquals("On phone", listings.summaries().single().status)
    }

    @Test
    fun `a listing json that arrives the wrong size isn't kept either`() {
        shoot("first photo")
        remote.shortWrites += "$folder/listing.json.part"

        assertThrows<UploadCheckFailed> { upload.send("a1b2", remote) }

        assertEquals(setOf("$folder/01.jpg"), remote.files.keys)
        assertEquals(ListingStatus.Draft, listings.get("a1b2")!!.status)
    }

    @Test
    fun `sent again after an interruption, files already there whole are kept and the rest sent`() {
        shoot("first photo")
        shoot("second photo")
        remote.failWriteTo = "$folder/02.jpg.part"
        assertThrows<java.io.IOException> { upload.send("a1b2", remote) }
        remote.failWriteTo = null
        remote.calls.clear()

        upload.send("a1b2", remote)

        assertEquals(listOf("write $folder/02.jpg.part", "write $folder/listing.json.part"), remote.calls.filter { it.startsWith("write") })
        assertEquals(setOf("$folder/01.jpg", "$folder/02.jpg", "$folder/listing.json"), remote.files.keys)
        assertEquals("second photo", remote.text("$folder/02.jpg"))
    }

    @Test
    fun `a file on the share that isn't the phone's size is sent again`() {
        shoot("first photo")
        remote.makeFolders(folder)
        remote.files["$folder/01.jpg"] = "first".encodeToByteArray()

        upload.send("a1b2", remote)

        assertEquals("first photo", remote.text("$folder/01.jpg"))
    }

    @Test
    fun `listing json is always written again, even when one the same size is there`() {
        shoot("first photo")
        upload.send("a1b2", remote)
        remote.calls.clear()

        upload.send("a1b2", remote)

        assertEquals(listOf("write $folder/listing.json.part"), remote.calls.filter { it.startsWith("write") })
    }

    @Test
    fun `with the server out of reach nothing changes on the phone`() {
        shoot("first photo")
        remote.unreachable = true

        assertThrows<ShareUnreachable> { upload.send("a1b2", remote) }

        assertEquals(ListingStatus.Draft, listings.get("a1b2")!!.status)
    }

    @Test
    fun `progress counts the photos and videos sent, from none to all`() {
        shoot("first photo")
        shoot("a video", Shot.Video)
        val progress = mutableListOf<Pair<Int, Int>>()

        upload.send("a1b2", remote) { done, total -> progress += done to total }

        assertEquals(listOf(0 to 2, 1 to 2, 2 to 2), progress)
    }

    @Test
    fun `files already on the share count as sent`() {
        shoot("first photo")
        shoot("second photo")
        remote.failWriteTo = "$folder/02.jpg.part"
        assertThrows<java.io.IOException> { upload.send("a1b2", remote) }
        remote.failWriteTo = null
        val progress = mutableListOf<Pair<Int, Int>>()

        upload.send("a1b2", remote) { done, total -> progress += done to total }

        assertEquals(listOf(0 to 2, 1 to 2, 2 to 2), progress)
    }

    @Test
    fun `once sent, the listing on the phone is on share, with when it was uploaded`() {
        shoot("first photo")

        upload.send("a1b2", remote)

        val listing = listings.get("a1b2")!!
        assertEquals(ListingStatus.Uploaded, listing.status)
        assertEquals(now, listing.uploadedAt)
        assertEquals(listing, index.all().single())
        assertEquals("On share", listings.summaries().single().status)
    }
}
