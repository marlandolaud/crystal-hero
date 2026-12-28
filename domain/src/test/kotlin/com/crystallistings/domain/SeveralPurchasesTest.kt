package com.crystallistings.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** A listing made from pieces of any number of bulk purchases, plus an other cost. */
class SeveralPurchasesTest {

    @TempDir
    lateinit var root: File

    private val index = InMemoryListingIndex()
    private val ids = ArrayDeque(listOf("a1b2", "c3d4", "e5f6", "g7h8"))

    /** Piece costs of the purchases on the phone, by purchase id. */
    private val pieceCosts = mutableMapOf(
        "quartz" to BigDecimal("8.00"),
        "chain" to BigDecimal("1.50"),
        "wrap" to BigDecimal("0.20"),
    )
    private var now = Instant.parse("2026-12-20T15:30:00Z")

    private fun listings() = Listings(
        root = root,
        index = index,
        clock = Clock.fixed(now, ZoneId.of("America/New_York")),
        newId = { ids.removeFirst() },
        pieceCost = { pieceCosts[it] },
    )

    private fun form(vararg purchases: PickedPurchase, otherCost: String = "", title: String = "Quartz pendant") =
        ListingForm(title, purchases = purchases.toList(), otherCost = otherCost)

    private fun create(form: ListingForm) = (listings().create(form) as SaveResult.Saved).listing

    private fun update(id: String, form: ListingForm) = (listings().update(id, form) as SaveResult.Saved).listing

    private fun jsonFile() = root.walk().first { it.name == LISTING_JSON }

    private fun listingJson(): JsonObject = Json.parseToJsonElement(jsonFile().readText()).jsonObject

    @Test
    fun `a listing costs the pieces of every purchase it uses, and its other cost`() {
        val listing = create(form(PickedPurchase("quartz"), PickedPurchase("chain"), PickedPurchase("wrap")))
        assertEquals(BigDecimal("9.70"), listing.cost)

        val withOther = update(listing.id, form(PickedPurchase("quartz"), PickedPurchase("chain"), otherCost = "$2.25"))
        assertEquals(BigDecimal("11.75"), withOther.cost)
        assertEquals(BigDecimal("2.25"), withOther.otherCost)
    }

    @Test
    fun `several pieces of a purchase cost as many times its piece cost`() {
        val listing = create(form(PickedPurchase("chain", quantity = 6)))

        assertEquals(listOf(UsedPurchase("chain", 6, BigDecimal("1.50"))), listing.purchases)
        assertEquals(BigDecimal("9.00"), listing.cost)
    }

    @Test
    fun `with nothing given a listing has no cost`() {
        assertEquals(null, create(form()).cost)
    }

    @Test
    fun `an unknown piece cost leaves the whole cost unknown, never a part of it`() {
        val listing = create(form(PickedPurchase("quartz"), PickedPurchase("gone"), otherCost = "2"))

        assertEquals(null, listing.cost)
        assertEquals(BigDecimal("2"), listing.otherCost)
    }

    @Test
    fun `a purchase no longer on the phone keeps the piece cost and quantity the listing had`() {
        val listing = create(form(PickedPurchase("quartz", 2), PickedPurchase("chain")))
        pieceCosts.remove("quartz")
        pieceCosts["chain"] = BigDecimal("1.75")

        val saved = update(listing.id, form(PickedPurchase("quartz", 2), PickedPurchase("chain")))

        assertEquals(
            listOf(UsedPurchase("quartz", 2, BigDecimal("8.00")), UsedPurchase("chain", 1, BigDecimal("1.75"))),
            saved.purchases,
        )
        assertEquals(BigDecimal("17.75"), saved.cost)
    }

    @Test
    fun `listing json records each purchase used, the other cost and the total, and reads back the same`() {
        val listing = create(form(PickedPurchase("quartz"), PickedPurchase("chain", 2), PickedPurchase("gone"), otherCost = "0.5"))

        assertEquals(
            Json.parseToJsonElement(
                """[{"id": "quartz", "quantity": 1, "pieceCost": 8.00}, {"id": "chain", "quantity": 2, "pieceCost": 1.50},
                    {"id": "gone", "quantity": 1, "pieceCost": null}]""",
            ),
            listingJson()["purchases"],
        )
        assertEquals("0.5", listingJson()["otherCost"].toString())
        assertEquals(null, listingJson()["cost"])
        assertEquals(listing, listings().get(listing.id))

        val known = update(listing.id, form(PickedPurchase("quartz"), PickedPurchase("chain", 2), otherCost = "0.5"))
        assertEquals("11.50", listingJson()["cost"].toString())
        assertEquals(known, listings().get(listing.id))
    }

    @Test
    fun `a listing made from nothing has no costs in listing json`() {
        val listing = create(form())

        assertEquals(null, listingJson()["purchases"])
        assertEquals(null, listingJson()["otherCost"])
        assertEquals(null, listingJson()["cost"])
        assertEquals(listing, listings().get(listing.id))
    }

    /** Puts a listing.json on the phone as the app wrote it before a listing could use several purchases. */
    private fun oldListing(extra: String): String {
        val text = """{"id": "a1b2", "title": "Quartz", "description": "", "price": null,
            "createdAt": "2026-12-20T15:30:00Z", "photos": [], "status": "draft"$extra}"""
        File(root, "2026/2026-12-20_quartz_a1b2").apply { mkdirs() }.resolve(LISTING_JSON).writeText(text)
        return text
    }

    @Test
    fun `an old listing linked to a purchase reads as one piece of it at its saved cost, and isn't rewritten`() {
        val text = oldListing(""", "purchase": "quartz", "cost": 7.25""")

        val listing = checkNotNull(listings().get("a1b2"))

        assertEquals(listOf(UsedPurchase("quartz", 1, BigDecimal("7.25"))), listing.purchases)
        assertEquals(null to BigDecimal("7.25"), listing.otherCost to listing.cost)
        assertEquals(text, jsonFile().readText())
    }

    @Test
    fun `an old linked listing with no saved cost still has none`() {
        oldListing(""", "purchase": "quartz"""")

        val listing = checkNotNull(listings().get("a1b2"))

        assertEquals(listOf(UsedPurchase("quartz", 1, null)), listing.purchases)
        assertEquals(null, listing.cost)
    }

    @Test
    fun `an old unlinked listing's cost reads as its other cost`() {
        oldListing(""", "cost": 6.50""")

        val listing = checkNotNull(listings().get("a1b2"))

        assertEquals(emptyList<UsedPurchase>(), listing.purchases)
        assertEquals(BigDecimal("6.50") to BigDecimal("6.50"), listing.otherCost to listing.cost)
    }

    @Test
    fun `an old listing is written in the new form when next saved`() {
        oldListing(""", "purchase": "quartz", "cost": 7.25""")

        update("a1b2", form(PickedPurchase("quartz"), PickedPurchase("chain")))

        assertEquals(null, listingJson()["purchase"])
        assertEquals("9.50", listingJson()["cost"].toString())
        assertEquals(2, (listingJson()["purchases"] as JsonArray).size)
    }

    @Test
    fun `each purchase knows every listing made from it, newest first, with the pieces it uses`() {
        val pendant = create(form(PickedPurchase("quartz"), PickedPurchase("chain")))
        now = now.plusSeconds(60)
        val bracelet = create(form(PickedPurchase("quartz", 6), title = "Beaded bracelet"))
        create(form(otherCost = "3", title = "Geode"))

        assertEquals(
            mapOf(
                "quartz" to listOf(MadeFrom("Beaded bracelet", 6), MadeFrom("Quartz pendant", 1)),
                "chain" to listOf(MadeFrom("Quartz pendant", 1)),
            ),
            listings().madeFrom(),
        )

        update(bracelet.id, form(PickedPurchase("quartz", 4), title = "Beaded bracelet"))
        update(pendant.id, form(PickedPurchase("quartz")))
        assertEquals(
            mapOf("quartz" to listOf(MadeFrom("Beaded bracelet", 4), MadeFrom("Quartz pendant", 1))),
            listings().madeFrom(),
        )

        listings().delete(bracelet.id)
        assertEquals(mapOf("quartz" to listOf(MadeFrom("Quartz pendant", 1))), listings().madeFrom())
    }

    @Test
    fun `a changed piece cost recalculates only the listings using that purchase, sold ones too, and keeps the rest`() {
        val pendant = create(form(PickedPurchase("quartz", 2), PickedPurchase("chain"), otherCost = "1"))
        listings().markSold(pendant.id, SaleForm(date = "2026-12-20", price = "30"))
        val chainOnly = create(form(PickedPurchase("chain"), otherCost = "4", title = "Chain"))

        assertEquals(1, listings().changePieceCost("quartz", BigDecimal("9.25")))

        val changed = checkNotNull(listings().get(pendant.id))
        assertEquals(
            listOf(UsedPurchase("quartz", 2, BigDecimal("9.25")), UsedPurchase("chain", 1, BigDecimal("1.50"))),
            changed.purchases,
        )
        assertEquals(BigDecimal("1") to BigDecimal("21.00"), changed.otherCost to changed.cost)
        assertEquals(changed, index.all().single { it.id == pendant.id })
        assertEquals(chainOnly, listings().get(chainOnly.id))
        // 30.00 - 21.00
        assertEquals("$9.00", listings().moneyTotals(2026).profit)
    }

    @Test
    fun `a piece cost that wasn't known completes the cost once it is`() {
        val listing = create(form(PickedPurchase("gone"), otherCost = "1"))

        assertEquals(1, listings().changePieceCost("gone", BigDecimal("2.50")))

        assertEquals(BigDecimal("3.50"), listings().get(listing.id)?.cost)
    }

    @Test
    fun `profit, cost of items sold and unsold stock all use the total`() {
        val sold = create(form(PickedPurchase("quartz"), PickedPurchase("chain"), PickedPurchase("wrap"), otherCost = "0.30"))
        listings().markSold(sold.id, SaleForm(date = "2026-12-20", price = "30"))
        create(form(PickedPurchase("chain", 2), otherCost = "4", title = "Chain"))

        val totals = listings().moneyTotals(2026)

        assertEquals("$10.00", totals.costOfItemsSold)
        assertEquals("$20.00", totals.profit)
        assertEquals("Unsold stock on hand: $7.00 at cost", totals.unsoldStock)
        val row = yearEndCsv(index.all(), emptyList(), 2026).lines().single { "Quartz pendant" in it }
        assertEquals(true, ",10.00,20.00" in row, row)
    }
}
