package com.crystallistings.domain

import com.crystallistings.domain.Platform.Depop
import com.crystallistings.domain.Platform.FacebookMarketplace
import com.crystallistings.domain.Platform.Mercari
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.concurrent.thread

/** Posted on: which platforms she says a listing is up for sale on, kept in its listing.json. */
class PostedOnTest {

    @TempDir
    lateinit var root: File

    private val index = InMemoryListingIndex()
    private val now = Instant.parse("2026-12-28T15:30:00Z")
    private val today = LocalDate.parse("2026-12-28")

    /** Runs while a form is being saved, between reading the listing and writing it. */
    private var whileSaving: () -> Unit = {}

    private val listings by lazy {
        Listings(
            root = root,
            index = index,
            clock = Clock.fixed(now, ZoneId.of("America/New_York")),
            pieceCost = {
                whileSaving()
                BigDecimal("8.00")
            },
        )
    }

    private val form = ListingForm(
        "Quartz necklace", "Clear quartz", "24.00", listOf(PickedPurchase("p1q2", 2)), otherCost = "1.50",
    )
    private val saleForm = SaleForm(date = "2026-12-20", platform = Platform.Etsy, price = "24")

    private fun created(form: ListingForm = this.form) = (listings.create(form) as SaveResult.Saved).listing

    /** A listing posted on Depop and Mercari. */
    private fun posted(): Listing {
        val id = created().id
        listings.setPosted(id, Depop, true)
        return listings.setPosted(id, Mercari, true)
    }

    private fun photo(id: String) = listings.addPhoto(id, listings.newCapture(id).apply { writeText("photo") })

    private fun listingJson(): JsonObject =
        Json.parseToJsonElement(root.walk().first { it.name == "listing.json" }.readText()).jsonObject

    @Test
    fun `a new listing is posted nowhere, and its listing json doesn't mention it`() {
        val listing = created()

        assertEquals(emptyList<Platform>(), listing.postedOn)
        assertNull(listingJson()["postedOn"])
        assertEquals(emptyList<Platform>(), listings.get(listing.id)?.postedOn)
    }

    @Test
    fun `one platform is written to listing json and the index, and read back`() {
        val listing = created()

        val saved = listings.setPosted(listing.id, Depop, true)

        assertEquals(listing.copy(postedOn = listOf(Depop)), saved)
        assertEquals("""["depop"]""", listingJson()["postedOn"].toString())
        assertEquals(saved, listings.get(listing.id))
        assertEquals(listOf(saved), index.all())
    }

    @Test
    fun `several are kept as Facebook, Depop, Mercari, whatever order she picks them in`() {
        val id = created().id

        listOf(Mercari, Depop, FacebookMarketplace).forEach { listings.setPosted(id, it, true) }

        assertEquals("""["facebook","depop","mercari"]""", listingJson()["postedOn"].toString())
        assertEquals(listOf(FacebookMarketplace, Depop, Mercari), listings.get(id)?.postedOn)
    }

    @Test
    fun `turning one off leaves the others`() {
        val saved = listings.setPosted(posted().id, Depop, false)

        assertEquals(listOf(Mercari), saved.postedOn)
        assertEquals("""["mercari"]""", listingJson()["postedOn"].toString())
    }

    @Test
    fun `turning the last one off takes it out of listing json`() {
        val id = created().id
        listings.setPosted(id, Depop, true)

        assertEquals(emptyList<Platform>(), listings.setPosted(id, Depop, false).postedOn)
        assertNull(listingJson()["postedOn"])
    }

    @Test
    fun `turning on one that is on already keeps it once`() {
        val listing = posted()

        assertEquals(listing, listings.setPosted(listing.id, Depop, true))
    }

    @Test
    fun `the order in listing json is always the app's, and a platform it doesn't know is passed over`() {
        val text = ListingJson.encode(posted()).replace(Regex("\"postedOn\": \\[[^]]*]"), """"postedOn": ["mercari", "olx", "facebook"]""")

        assertEquals(listOf(FacebookMarketplace, Mercari), ListingJson.decode(text).postedOn)
    }

    @Test
    fun `it changes nothing else about a sold listing on the share`() {
        val id = created().id
        photo(id)
        listings.markUploaded(id, now)
        listings.markSold(id, saleForm)
        val before = listings.get(id)!!

        listings.setPosted(id, FacebookMarketplace, true)

        assertEquals(before.copy(postedOn = listOf(FacebookMarketplace)), listings.get(id))
        assertEquals(ListingStatus.Uploaded, listings.get(id)?.status)
    }

    @Test
    fun `saving the form keeps it, even with a new title`() {
        val id = posted().id

        listings.update(id, form.copy(title = "Quartz pendant"))

        assertEquals(listOf(Depop, Mercari), listings.get(id)?.postedOn)
    }

    @Test
    fun `adding, moving, replacing and deleting photos keep it`() {
        val id = posted().id
        photo(id)
        photo(id)
        listings.movePhoto(id, "02.jpg", 0)
        listings.replacePhoto(id, "01.jpg") { it.writeText("edited") }
        listings.deletePhoto(id, "02.jpg")

        assertEquals(listOf(Depop, Mercari), listings.get(id)?.postedOn)
    }

    @Test
    fun `marking it sold and undoing the sale keep it`() {
        val id = posted().id

        listings.markSold(id, saleForm)
        assertEquals(listOf(Depop, Mercari), listings.get(id)?.postedOn)

        listings.undoSale(id)
        assertEquals(listOf(Depop, Mercari), listings.get(id)?.postedOn)
    }

    @Test
    fun `sending it to the share keeps it, there too, and a rebuild from the share brings it back`() {
        val id = posted().id
        val remote = InMemoryRemoteFiles()

        ShareUpload(listings, Clock.fixed(now, ZoneId.of("UTC"))).send(id, remote)

        assertEquals(listOf(Depop, Mercari), listings.get(id)?.postedOn)
        root.listFiles()!!.forEach { it.deleteRecursively() }
        index.replaceAll(emptyList())
        ShareRebuild(listings).rebuild(remote, thumbnail = { _, _ -> })
        assertEquals(listOf(Depop, Mercari), listings.get(id)?.postedOn)
        assertEquals(listOf(Depop, Mercari), index.all().single().postedOn)
    }

    @Test
    fun `a tap while the form is being saved isn't lost, and nor is the form`() {
        val id = created().id
        var tap: Thread? = null
        whileSaving = {
            tap = thread { listings.setPosted(id, Depop, true) }
            // Long enough for the tap to be saved now, unless it waits for the form as it should.
            tap!!.join(300)
        }

        listings.update(id, form.copy(title = "Quartz pendant", purchases = listOf(PickedPurchase("new"))))
        tap!!.join()

        assertEquals("Quartz pendant", listings.get(id)?.title)
        assertEquals(listOf(Depop), listings.get(id)?.postedOn)
    }

    @Test
    fun `a listing not on the phone can't be posted`() {
        assertThrows<IllegalStateException> { listings.setPosted("zzzz", Depop, true) }
    }

    @Test
    fun `she can say it is posted on Facebook, Depop or Mercari, in that order`() {
        assertEquals(listOf("Facebook", "Depop", "Mercari"), postingPlatforms.map { it.shortLabel })
    }

    @Test
    fun `a listing posted nowhere has no circles on Listings`() {
        created()

        val summary = listings.summaries().single()

        assertEquals(emptyList<Platform>(), summary.postedOn)
        assertNull(summary.postedOnText)
    }

    @Test
    fun `Listings says where a listing is posted, sold or not`() {
        val id = posted().id
        assertEquals(listOf(Depop, Mercari), listings.summaries().single().postedOn)

        listings.markSold(id, saleForm)

        assertEquals(listOf(Depop, Mercari), listings.summaries().single().postedOn)
    }

    @Test
    fun `the circles are lettered F, D and M`() {
        assertEquals(listOf("F", "D", "M"), postingPlatforms.map { it.letter })
    }

    @Test
    fun `one, two and three platforms are said in words`() {
        fun said(vararg platforms: Platform) = ListingSummary("Quartz", postedOn = platforms.toList()).postedOnText

        assertEquals("Posted on Depop", said(Depop))
        assertEquals("Posted on Facebook Marketplace and Mercari", said(FacebookMarketplace, Mercari))
        assertEquals("Posted on Facebook Marketplace, Depop and Mercari", said(FacebookMarketplace, Depop, Mercari))
    }

    @Test
    fun `Mark as sold starts on the one platform it is posted on, and otherwise on Depop`() {
        val listing = created()
        fun startsOn(vararg platforms: Platform) = listing.copy(postedOn = platforms.toList()).saleForm(today).platform

        assertEquals(Depop, startsOn())
        assertEquals(Mercari, startsOn(Mercari))
        assertEquals(FacebookMarketplace, startsOn(FacebookMarketplace))
        assertEquals(Depop, startsOn(FacebookMarketplace, Mercari))
    }

    @Test
    fun `Mark as sold starts from today and the listing's price, if it has one`() {
        assertEquals(SaleForm(date = "2026-12-28", price = "24.00"), created().saleForm(today))
        assertEquals(SaleForm(date = "2026-12-28"), created(ListingForm("Geode")).saleForm(today))
    }

    @Test
    fun `Edit sale starts from the sale as recorded, wherever the listing is posted`() {
        val id = created().id
        listings.setPosted(id, Mercari, true)
        val recorded = SaleForm("2026-12-20", Platform.Etsy, "26.00", "5.50", "3.10", "4.20")
        listings.markSold(id, recorded)

        assertEquals(recorded, listings.get(id)?.saleForm(today))
    }
}
