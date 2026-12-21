package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** Repost: the full-size files of a listing that left the phone come back from the share. */
class ShareDownloadTest {

    @TempDir
    lateinit var root: File

    private val index = InMemoryListingIndex()
    private val remote = InMemoryRemoteFiles()
    private val clock = Clock.fixed(Instant.parse("2026-12-20T15:30:00Z"), ZoneId.of("America/New_York"))
    private val listings by lazy { Listings(root, index, clock, newId = { "a1b2" }) }
    private val download by lazy { ShareDownload(listings) }

    private val shareFolder = "2026/2026-12-20_quartz-necklace_a1b2"
    private val folder get() = File(root, shareFolder)

    /** Quartz necklace with a photo and a video, sent to the share, then removed from the phone. */
    private fun onShareOnly() {
        listings.create(ListingForm("Quartz necklace"))
        listings.addPhoto("a1b2", listings.newCapture("a1b2").apply { writeText("photo one") })
        listings.addVideo("a1b2", listings.newCapture("a1b2", Shot.Video).apply { writeText("a video") })
        ShareUpload(listings, clock).send("a1b2", remote)
        listings.removeFromPhone("a1b2") { source, into -> into.writeText("thumb of ${source.name}") }
    }

    @Test
    fun `each full-size file comes back into the listing's folder with its bytes from the share`() {
        onShareOnly()

        download.download("a1b2", remote)

        assertEquals("photo one", File(folder, "01.jpg").readText())
        assertEquals("a video", File(folder, "02.mp4").readText())
    }

    @Test
    fun `a file that comes down a different size than the share has it isn't kept`() {
        onShareOnly()
        remote.shortReads += "$shareFolder/02.mp4"

        val failure = assertThrows<DownloadCheckFailed> { download.download("a1b2", remote) }

        assertEquals("02.mp4 came down as 6 bytes, not 7", failure.message)
        assertFalse(File(folder, "02.mp4").exists())
        assertEquals(listOf(".thumbs", "01.jpg", "listing.json"), folder.list()!!.sorted())
    }

    @Test
    fun `a file the share doesn't have says so, and nothing is put back for it`() {
        onShareOnly()
        remote.files.remove("$shareFolder/01.jpg")

        val failure = assertThrows<DownloadCheckFailed> { download.download("a1b2", remote) }

        assertEquals("01.jpg isn't on the share", failure.message)
        assertEquals(listOf(".thumbs", "listing.json"), folder.list()!!.sorted())
    }

    @Test
    fun `only the files not on the phone come down, and progress counts them from none to all`() {
        onShareOnly()
        File(folder, "01.jpg").writeText("photo one")
        remote.calls.clear()
        val progress = mutableListOf<Pair<Int, Int>>()

        download.download("a1b2", remote) { done, total -> progress += done to total }

        assertEquals(listOf("size $shareFolder/02.mp4", "read $shareFolder/02.mp4"), remote.calls)
        assertEquals(listOf(0 to 1, 1 to 1), progress)
    }

    @Test
    fun `a dropped connection leaves no part of the file it was on, and keeps the ones already back`() {
        onShareOnly()
        remote.failReadOf = "$shareFolder/02.mp4"

        assertThrows<IOException> { download.download("a1b2", remote) }

        assertEquals(listOf(".thumbs", "01.jpg", "listing.json"), folder.list()!!.sorted())
    }

    @Test
    fun `a share that can't be reached says so`() {
        onShareOnly()
        remote.unreachable = true

        assertThrows<ShareUnreachable> { download.download("a1b2", remote) }
    }

    @Test
    fun `the listing stays on the share, as it was, with its files back on the phone`() {
        onShareOnly()
        val before = listings.get("a1b2")

        download.download("a1b2", remote)

        assertEquals(before, listings.get("a1b2"))
        assertEquals(ListingStatus.Uploaded, index.all().single().status)
        assertEquals(emptyList<String>(), listings.missingFromPhone("a1b2"))
    }

    @Test
    fun `a listing that isn't on the share isn't looked for there`() {
        onShareOnly()
        listings.movePhoto("a1b2", "02.mp4", 0)
        remote.calls.clear()

        assertThrows<IllegalStateException> { download.download("a1b2", remote) }

        assertEquals(emptyList<String>(), remote.calls)
    }

    @Test
    fun `a share that can't be reached is told in plain words, with what to check`() {
        assertEquals(
            "Couldn't reach the share. Check you're on home Wi-Fi, then try again.",
            whyNoDownload(ShareUnreachable("Server not found")),
        )
    }

    @Test
    fun `a refused login says why`() {
        assertEquals("Couldn't download: Wrong username or password", whyNoDownload(ShareRefused("Wrong username or password")))
    }

    @Test
    fun `any other failure gives its reason, or says the photos couldn't be downloaded`() {
        assertEquals("Couldn't download: 01.jpg isn't on the share", whyNoDownload(DownloadCheckFailed("01.jpg isn't on the share")))
        assertEquals("Couldn't download the photos", whyNoDownload(IOException()))
    }
}
