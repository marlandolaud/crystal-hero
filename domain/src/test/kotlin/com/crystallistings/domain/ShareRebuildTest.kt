package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** On a new or reset phone, the listings on the share come back from their listing.json files. */
class ShareRebuildTest {

    @TempDir
    lateinit var root: File

    private val index = InMemoryListingIndex()
    private val remote = InMemoryRemoteFiles()
    private val clock = Clock.fixed(Instant.parse("2026-12-20T15:30:00Z"), ZoneId.of("America/New_York"))
    private val listings by lazy { Listings(root, index, clock) }
    private val rebuild by lazy { ShareRebuild(listings) }

    /** Thumbnails made by saying which file they are of. */
    private val thumbnail: (File, File) -> Unit = { source, into -> into.writeText("thumb of ${source.readText()}") }

    private fun onShare(folder: String, json: String, vararg files: Pair<String, String>) {
        remote.files["$folder/listing.json"] = json.trimIndent().encodeToByteArray()
        files.forEach { (name, bytes) -> remote.files["$folder/$name"] = bytes.encodeToByteArray() }
    }

    private fun amethystOnShare() = onShare(
        "2026/2026-12-18_amethyst-cluster_e5f6",
        """
        {"id": "e5f6", "title": "Amethyst cluster", "description": "Deep purple", "price": 35,
         "createdAt": "2026-12-18T17:00:00Z", "photos": ["01.jpg", "02.mp4"], "status": "uploaded",
         "uploadedAt": "2026-12-19T10:00:00Z"}
        """,
        "01.jpg" to "amethyst photo",
        "02.mp4" to "amethyst video",
    )

    @Test
    fun `a listing on the share comes back to the listings, on share`() {
        amethystOnShare()

        rebuild.rebuild(remote, thumbnail)

        val summary = listings.summaries().single()
        assertEquals("Amethyst cluster", summary.title)
        assertEquals("Dec 18 · 1 photo, 1 video", summary.meta)
        assertEquals("On share", summary.status)
    }

    @Test
    fun `each file's thumbnail is made from the share's copy, and the full-size copy isn't kept`() {
        amethystOnShare()

        rebuild.rebuild(remote, thumbnail)

        val previews = listings.previewFiles("e5f6")
        assertEquals(listOf("thumb of amethyst photo", "thumb of amethyst video"), previews.map { it.readText() })
        assertEquals(listOf("01.jpg", "02.mp4"), listings.missingFromPhone("e5f6"))
        assertEquals(
            listOf(".thumbs", "listing.json"),
            File(root, "2026/2026-12-18_amethyst-cluster_e5f6").list()!!.sorted(),
        )
    }

    @Test
    fun `a folder with no listing json is skipped as incomplete, and counted`() {
        amethystOnShare()
        remote.files["2025/2025-11-02_half-sent_x9y8/01.jpg"] = "photo".encodeToByteArray()

        val result = rebuild.rebuild(remote, thumbnail)

        assertEquals(RebuildResult(added = 1, incomplete = 1), result)
        assertEquals(listOf("Amethyst cluster"), listings.summaries().map { it.title })
        assertEquals(listOf("2026"), root.list()!!.toList())
    }

    @Test
    fun `run again, a listing already on the phone is left as it is, with nothing fetched`() {
        amethystOnShare()
        rebuild.rebuild(remote, thumbnail)
        remote.calls.clear()

        val again = rebuild.rebuild(remote, thumbnail)

        assertEquals(RebuildResult(added = 0, incomplete = 0), again)
        assertEquals(1, listings.summaries().size)
        assertEquals(emptyList<String>(), remote.calls.filter { it.startsWith("read") })
    }

    @Test
    fun `a listing made on this phone and since sent keeps its full-size files`() {
        val made = (listings.create(ListingForm("Quartz necklace")) as SaveResult.Saved).listing
        listings.addPhoto(made.id, listings.newCapture(made.id).apply { writeText("necklace photo") })
        ShareUpload(listings, clock).send(made.id, remote)

        val result = rebuild.rebuild(remote, thumbnail)

        assertEquals(RebuildResult(added = 0, incomplete = 0), result)
        assertEquals("necklace photo", listings.photoFiles(made.id).single().readText())
    }

    @Test
    fun `a listing whose files stop coming down partway isn't kept, so trying again brings it back`() {
        amethystOnShare()
        remote.failReadOf = "2026/2026-12-18_amethyst-cluster_e5f6/02.mp4"

        assertThrows<IOException> { rebuild.rebuild(remote, thumbnail) }

        assertEquals(emptyList<ListingSummary>(), listings.summaries())
        assertEquals(null, listings.get("e5f6"))
        remote.failReadOf = null
        assertEquals(RebuildResult(added = 1, incomplete = 0), rebuild.rebuild(remote, thumbnail))
        assertEquals(listOf("thumb of amethyst photo", "thumb of amethyst video"), listings.previewFiles("e5f6").map { it.readText() })
    }

    @Test
    fun `a folder whose listing json can't be read is skipped as incomplete`() {
        amethystOnShare()
        onShare("2026/2026-12-19_garbled_g4r8", "{\"id\": \"g4r8\", \"title\":")

        val result = rebuild.rebuild(remote, thumbnail)

        assertEquals(RebuildResult(added = 1, incomplete = 1), result)
        assertEquals(listOf("2026-12-18_amethyst-cluster_e5f6"), File(root, "2026").list()!!.toList())
    }

    @Test
    fun `a listing json put on the share by hand as a draft still comes back on share, to be downloaded`() {
        onShare(
            "2026/2026-12-10_smoky-quartz_s4q2",
            """
            {"id": "s4q2", "title": "Smoky quartz", "description": "", "price": null,
             "createdAt": "2026-12-10T17:00:00Z", "photos": ["01.jpg"], "status": "draft"}
            """,
            "01.jpg" to "smoky photo",
        )

        rebuild.rebuild(remote, thumbnail)

        assertEquals(ListingStatus.Uploaded, listings.get("s4q2")!!.status)
        ShareDownload(listings).download("s4q2", remote)
        assertEquals("smoky photo", listings.photoFiles("s4q2").single().readText())
    }

    @Test
    fun `progress counts the share's listing folders from none to all, skipped ones included`() {
        amethystOnShare()
        remote.files["2025/2025-11-02_half-sent_x9y8/01.jpg"] = "photo".encodeToByteArray()
        val progress = mutableListOf<Pair<Int, Int>>()

        rebuild.rebuild(remote, thumbnail) { done, total -> progress += done to total }

        assertEquals(listOf(0 to 2, 1 to 2, 2 to 2), progress)
    }

    @Test
    fun `only year folders hold listings, so Reports and Purchases are neither read nor counted`() {
        amethystOnShare()
        remote.files["Reports/2026/sales.csv"] = "csv".encodeToByteArray()
        remote.files["Purchases/2026-11-01_mixed-lot/purchase.json"] = "{}".encodeToByteArray()

        val result = rebuild.rebuild(remote, thumbnail)

        assertEquals(RebuildResult(added = 1, incomplete = 0), result)
    }

    @Test
    fun `a file missing from the share leaves only its thumbnail out, and the rebuild goes on`() {
        amethystOnShare()
        remote.files.remove("2026/2026-12-18_amethyst-cluster_e5f6/01.jpg")
        onShare(
            "2026/2026-12-19_citrine-point_c1t1",
            """
            {"id": "c1t1", "title": "Citrine point", "description": "", "price": null,
             "createdAt": "2026-12-19T17:00:00Z", "photos": ["01.jpg"], "status": "uploaded"}
            """,
            "01.jpg" to "citrine photo",
        )

        val result = rebuild.rebuild(remote, thumbnail)

        assertEquals(RebuildResult(added = 2, incomplete = 0), result)
        assertEquals(listOf("01.jpg", "02.mp4"), listings.get("e5f6")!!.photos)
        assertEquals(listOf(false, true), listings.previewFiles("e5f6").map { it.isFile })
        assertEquals("thumb of citrine photo", listings.previewFiles("c1t1").single().readText())
    }

    @Test
    fun `a listing json naming a file outside its folder is skipped as incomplete, with nothing written`() {
        onShare(
            "2026/2026-12-19_odd_0dd1",
            """
            {"id": "0dd1", "title": "Odd", "description": "", "price": null,
             "createdAt": "2026-12-19T17:00:00Z", "photos": ["../../escaped.jpg"], "status": "uploaded"}
            """,
        )
        remote.files["escaped.jpg"] = "x".encodeToByteArray()

        val result = rebuild.rebuild(remote, thumbnail)

        assertEquals(RebuildResult(added = 0, incomplete = 1), result)
        assertEquals(emptyList<String>(), root.walkTopDown().filter { it.isFile }.map { it.name }.toList())
    }

    @Test
    fun `a listing json naming a hidden file, such as the folder above, is skipped as incomplete`() {
        onShare(
            "2026/2026-12-19_odd_0dd1",
            """
            {"id": "0dd1", "title": "Odd", "description": "", "price": null,
             "createdAt": "2026-12-19T17:00:00Z", "photos": [".."], "status": "uploaded"}
            """,
        )

        assertEquals(RebuildResult(added = 0, incomplete = 1), rebuild.rebuild(remote, thumbnail))
    }
}
