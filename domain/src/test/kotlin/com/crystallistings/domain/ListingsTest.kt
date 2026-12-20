package com.crystallistings.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

class ListingsTest {

    @TempDir
    lateinit var root: File

    private val index = InMemoryListingIndex()
    private var zone = ZoneId.of("America/New_York")
    private var now = Instant.parse("2026-12-20T15:30:00Z")
    private var ids = ArrayDeque(listOf("a1b2", "c3d4", "e5f6", "g7h8"))

    private fun listings() = Listings(
        root = root,
        index = index,
        clock = object : Clock() {
            override fun getZone(): ZoneId = this@ListingsTest.zone
            override fun withZone(zone: ZoneId?): Clock = this
            override fun instant(): Instant = now
        },
        newId = { ids.removeFirst() },
    )

    @Test
    fun `a listing can't be saved without a title`() {
        val result = listings().create(ListingForm(title = "   ", description = "Clear quartz"))

        assertEquals(SaveResult.Invalid(FormErrors(title = "Add a title")), result)
        assertEquals(emptyList<String>(), root.walk().filter { it.isFile }.toList().map { it.name })
        assertEquals(emptyList<Listing>(), index.all())
    }

    @Test
    fun `saving writes the listing as its own folder named by date, slugged title and id`() {
        listings().create(ListingForm(title = "Quartz Necklace!", description = "Clear quartz point", price = "24.50"))

        val folders = root.walk().filter { it.isDirectory && it != root }.map { it.relativeTo(root).path }.toList()
        assertEquals(listOf("2026", "2026/2026-12-20_quartz-necklace_a1b2"), folders.sorted())
    }

    @Test
    fun `listing json holds id, title, description, price, createdAt, no photos and draft status`() {
        listings().create(ListingForm(title = "  Quartz necklace ", description = "Clear quartz point", price = "24.50"))

        val json = File(root, "2026/2026-12-20_quartz-necklace_a1b2/listing.json").readText()
        assertEquals(
            Json.parseToJsonElement(
                """
                {
                  "id": "a1b2",
                  "title": "Quartz necklace",
                  "description": "Clear quartz point",
                  "price": 24.50,
                  "createdAt": "2026-12-20T15:30:00Z",
                  "photos": [],
                  "status": "draft"
                }
                """,
            ),
            Json.parseToJsonElement(json),
        )
    }

    private fun saved(result: SaveResult) = (result as SaveResult.Saved).listing

    @Test
    fun `description and price are optional`() {
        val listing = saved(listings().create(ListingForm(title = "Citrine point")))

        assertEquals("", listing.description)
        assertEquals(null, listing.price)
        val json = Json.parseToJsonElement(File(root, "2026/2026-12-20_citrine-point_a1b2/listing.json").readText())
        assertEquals("null", json.jsonObject["price"].toString())
    }

    @Test
    fun `a price may be typed with a dollar sign and spaces`() {
        val listing = saved(listings().create(ListingForm(title = "Citrine point", price = " $24 ")))

        assertEquals(BigDecimal("24"), listing.price)
    }

    @Test
    fun `a price that isn't an amount of money is rejected`() {
        for (typed in listOf("abc", "-5", "24.505", "1,000", "24.")) {
            val result = listings().create(ListingForm(title = "Citrine point", price = typed))

            assertEquals(SaveResult.Invalid(FormErrors(price = "Enter a price like 24 or 24.50")), result, typed)
        }
        assertEquals(emptyList<File>(), root.listFiles()!!.toList())
    }

    @Test
    fun `a missing title and a bad price are both reported`() {
        val result = listings().create(ListingForm(title = "", price = "abc"))

        assertEquals(SaveResult.Invalid(FormErrors(title = "Add a title", price = "Enter a price like 24 or 24.50")), result)
    }

    private fun folderNames() = root.walk().filter { it.name == "listing.json" }.map { it.parentFile.name }.sorted().toList()

    @Test
    fun `two listings with the same title on the same day never collide`() {
        val listings = listings()
        listings.create(ListingForm(title = "Quartz necklace", description = "first"))
        listings.create(ListingForm(title = "Quartz necklace", description = "second"))

        assertEquals(listOf("2026-12-20_quartz-necklace_a1b2", "2026-12-20_quartz-necklace_c3d4"), folderNames())
    }

    @Test
    fun `a new id already taken by another listing is drawn again`() {
        ids = ArrayDeque(listOf("a1b2", "a1b2", "a1b2", "c3d4"))
        val listings = listings()
        listings.create(ListingForm(title = "Quartz necklace"))

        val second = saved(listings.create(ListingForm(title = "Citrine point")))

        assertEquals("c3d4", second.id)
        assertEquals(listOf("2026-12-20_citrine-point_c3d4", "2026-12-20_quartz-necklace_a1b2"), folderNames())
    }

    @Test
    fun `the folder date is the day in her time zone`() {
        now = Instant.parse("2027-01-01T03:00:00Z") // still Dec 31 in New York

        listings().create(ListingForm(title = "Citrine point"))

        assertEquals(listOf("2026-12-31_citrine-point_a1b2"), folderNames())
        assertEquals(listOf("2026"), root.list()!!.toList())
    }

    @Test
    fun `titles are slugged to plain lowercase words`() {
        val listings = listings()
        listings.create(ListingForm(title = "Améthyste -- Brute (XL)"))
        listings.create(ListingForm(title = "💎 ✨"))

        assertEquals(listOf("2026-12-20_amethyste-brute-xl_a1b2", "2026-12-20_listing_c3d4"), folderNames())
    }

    @Test
    fun `long titles are cut to keep folder names short`() {
        listings().create(ListingForm(title = "Rose quartz heart pendant on a long antique silver chain with clasp"))

        assertEquals(listOf("2026-12-20_rose-quartz-heart-pendant-on-a-long-antique_a1b2"), folderNames())
    }

    @Test
    fun `saved listings are listed newest first with date, photo count and status`() {
        val listings = listings()
        listings.create(ListingForm(title = "Citrine point"))
        now = Instant.parse("2026-12-21T02:00:00Z") // Dec 20, 9 pm in New York
        listings.create(ListingForm(title = "Quartz necklace"))
        now = Instant.parse("2026-12-18T12:00:00Z")
        listings.create(ListingForm(title = "Amethyst cluster"))

        assertEquals(
            listOf(
                ListingSummary("Quartz necklace", id = "c3d4", meta = "Dec 20 · 0 photos", status = "On phone"),
                ListingSummary("Citrine point", id = "a1b2", meta = "Dec 20 · 0 photos", status = "On phone"),
                ListingSummary("Amethyst cluster", id = "e5f6", meta = "Dec 18 · 0 photos", status = "On phone"),
            ),
            listings.summaries(),
        )
    }

    @Test
    fun `photo counts and statuses read naturally`() {
        val base = Listing("x", "One", "", null, now, listOf("01.jpg"), ListingStatus.Draft)
        index.put(base)
        index.put(base.copy(id = "y", title = "Two", createdAt = now.minusSeconds(60), photos = listOf("01.jpg", "02.jpg"), status = ListingStatus.Uploaded))

        assertEquals(
            listOf("One: Dec 20 · 1 photo · On phone", "Two: Dec 20 · 2 photos · On share"),
            listings().summaries().map { "${it.title}: ${it.meta} · ${it.status}" },
        )
    }

    @Test
    fun `a saved listing opens from its folder`() {
        val listings = listings()
        val created = saved(listings.create(ListingForm(title = "Quartz necklace", description = "Clear quartz\npoint", price = "24.50")))

        assertEquals(created, listings().get("a1b2"))
    }

    @Test
    fun `a listing that isn't on the phone doesn't open`() {
        assertEquals(null, listings().get("zzzz"))
    }

    @Test
    fun `editing updates listing json and the index, keeping id, date, photos and status`() {
        val listings = listings()
        val created = saved(listings.create(ListingForm(title = "Quartz necklace", description = "old", price = "24")))
        now = now.plusSeconds(3600)

        val edited = saved(listings.update("a1b2", ListingForm(title = "Quartz necklace", description = "new", price = "")))

        val expected = created.copy(description = "new", price = null)
        assertEquals(expected, edited)
        assertEquals(expected, listings().get("a1b2"))
        assertEquals(listOf(expected), index.all())
    }

    @Test
    fun `editing the title renames the folder and keeps what is in it`() {
        val listings = listings()
        listings.create(ListingForm(title = "Quartz necklace"))
        File(root, "2026/2026-12-20_quartz-necklace_a1b2/01.jpg").writeText("photo")

        listings.update("a1b2", ListingForm(title = "Rose quartz necklace"))

        assertEquals(listOf("2026-12-20_rose-quartz-necklace_a1b2"), folderNames())
        assertEquals("photo", File(root, "2026/2026-12-20_rose-quartz-necklace_a1b2/01.jpg").readText())
        assertEquals("Rose quartz necklace", listings().get("a1b2")!!.title)
        assertEquals(listOf("Rose quartz necklace"), listings.summaries().map { it.title })
    }

    @Test
    fun `an edit without a title is rejected and changes nothing`() {
        val listings = listings()
        val created = saved(listings.create(ListingForm(title = "Quartz necklace")))

        val result = listings.update("a1b2", ListingForm(title = " ", price = "x"))

        assertEquals(SaveResult.Invalid(FormErrors(title = "Add a title", price = "Enter a price like 24 or 24.50")), result)
        assertEquals(created, listings.get("a1b2"))
        assertEquals(listOf(created), index.all())
    }

    @Test
    fun `editing in another time zone keeps the folder's date`() {
        now = Instant.parse("2026-12-21T02:00:00Z") // Dec 20 in New York, Dec 21 in Tokyo
        listings().create(ListingForm(title = "Quartz necklace"))
        zone = ZoneId.of("Asia/Tokyo")

        listings().update("a1b2", ListingForm(title = "Quartz pendant"))

        assertEquals(listOf("2026-12-20_quartz-pendant_a1b2"), folderNames())
    }

    @Test
    fun `the index is rebuilt from the folders on the phone`() {
        val listings = listings()
        val quartz = saved(listings.create(ListingForm(title = "Quartz necklace", price = "24.50")))
        val citrine = saved(listings.create(ListingForm(title = "Citrine point")))
        index.replaceAll(listOf(quartz.copy(id = "gone", title = "Stale entry")))

        listings.rebuildIndex()

        assertEquals(setOf(quartz, citrine), index.all().toSet())
    }

    @Test
    fun `rebuilding skips folders that aren't complete listings`() {
        val listings = listings()
        val quartz = saved(listings.create(ListingForm(title = "Quartz necklace")))
        File(root, "2026/2026-12-20_half-written_zzzz").mkdirs()
        File(root, "2026/2026-12-20_broken_yyyy").mkdirs()
        File(root, "2026/2026-12-20_broken_yyyy/listing.json").writeText("{ not json")
        File(root, "2026/notes.txt").writeText("not a folder")
        File(root, "readme.txt").writeText("not a year")

        listings.rebuildIndex()

        assertEquals(listOf(quartz), index.all())
    }

    @Test
    fun `an empty index is rebuilt on opening, a filled one is left alone`() {
        val quartz = saved(listings().create(ListingForm(title = "Quartz necklace")))
        index.replaceAll(emptyList())

        listings().rebuildIndexIfEmpty()
        assertEquals(listOf(quartz), index.all())

        val other = quartz.copy(id = "only", title = "Only entry")
        index.replaceAll(listOf(other))
        listings().rebuildIndexIfEmpty()
        assertEquals(listOf(other), index.all())
    }

    @Test
    fun `ids are short lowercase letters and digits, different for each listing`() {
        val listings = Listings(root, index, Clock.system(zone))

        val made = (1..50).map { saved(listings.create(ListingForm(title = "Quartz"))).id }

        made.forEach { assertTrue(Regex("[a-z0-9]{4}").matches(it), it) }
        assertEquals(50, made.toSet().size)
        assertTrue(made.joinToString("").toSet().size > 20, "ids use the whole alphabet")
    }

    @Test
    fun `a slug may fill all 48 characters`() {
        // "rose-quartz-heart-pendant-on-an-antique-silver" is 46; "-xy" brings it to exactly 49, "-x" to 48.
        val listings = listings()
        listings.create(ListingForm(title = "Rose quartz heart pendant on an antique silver x"))
        listings.create(ListingForm(title = "Rose quartz heart pendant on an antique silver xy"))

        assertEquals(
            listOf(
                "2026-12-20_rose-quartz-heart-pendant-on-an-antique-silver-x_a1b2",
                "2026-12-20_rose-quartz-heart-pendant-on-an-antique-silver_c3d4",
            ),
            folderNames(),
        )
    }

    @Test
    fun `listing json is laid out one field per line so it reads well on a laptop`() {
        listings().create(ListingForm(title = "Quartz necklace"))

        val lines = File(root, "2026/2026-12-20_quartz-necklace_a1b2/listing.json").readLines()
        assertEquals("{", lines.first())
        assertTrue(lines.contains("    \"title\": \"Quartz necklace\","), lines.toString())
    }

    @Test
    fun `createdAt is kept to the second`() {
        now = Instant.parse("2026-12-20T15:30:07.123456Z")

        val listing = saved(listings().create(ListingForm(title = "Quartz necklace")))

        assertEquals(Instant.parse("2026-12-20T15:30:07Z"), listing.createdAt)
    }
}
