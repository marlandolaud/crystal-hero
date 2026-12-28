package com.crystallistings.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** What a listing cost her: pieces of bulk purchases, and an other cost. */
class ListingCostTest {

    @TempDir
    lateinit var root: File

    private val index = InMemoryListingIndex()
    private val ids = ArrayDeque(listOf("a1b2", "c3d4", "e5f6"))

    /** Piece costs of the purchases on the phone, by purchase id. */
    private val pieceCosts = mutableMapOf("p1q2" to BigDecimal("8.00"), "r3s4" to BigDecimal("15.50"))

    private var now = Instant.parse("2026-12-20T15:30:00Z")

    private fun listings() = Listings(
        root = root,
        index = index,
        clock = Clock.fixed(now, ZoneId.of("America/New_York")),
        newId = { ids.removeFirst() },
        pieceCost = { pieceCosts[it] },
    )

    private fun saved(result: SaveResult) = (result as SaveResult.Saved).listing

    private fun listingJson() =
        Json.parseToJsonElement(root.walk().first { it.name == "listing.json" }.readText()).jsonObject

    @Test
    fun `a listing from a bulk purchase is linked to it and costs one of its pieces`() {
        val listing = saved(listings().create(ListingForm("Quartz necklace", purchases = listOf(PickedPurchase("p1q2")))))

        assertEquals(listOf(UsedPurchase("p1q2", 1, BigDecimal("8.00"))), listing.purchases)
        assertEquals(BigDecimal("8.00"), listing.cost)
        assertEquals("\"p1q2\"", listingJson().getValue("purchases").jsonArray.single().jsonObject["id"].toString())
        assertEquals("8.00", listingJson()["cost"].toString())
        assertEquals(listing, listings().get("a1b2"))
        assertEquals(listOf(listing), index.all())
    }

    @Test
    fun `a listing not from a bulk purchase costs what she typed`() {
        val listing = saved(listings().create(ListingForm("Amethyst ring", otherCost = " $ 6.5 ")))

        assertEquals(emptyList<UsedPurchase>(), listing.purchases)
        assertEquals(BigDecimal("6.5"), listing.cost)
        assertEquals(null, listingJson()["purchases"])
        assertEquals("6.5", listingJson()["cost"].toString())
    }

    @Test
    fun `a cost may be left blank`() {
        val listing = saved(listings().create(ListingForm("Amethyst ring", otherCost = "  ")))

        assertEquals(null, listing.cost)
        assertEquals(null, listingJson()["cost"])
    }

    @Test
    fun `a typed cost that isn't an amount of money is rejected, with the other errors`() {
        val result = listings().create(ListingForm(" ", price = "lots", otherCost = "6.555"))

        assertEquals(
            SaveResult.Invalid(
                FormErrors(
                    title = "Add a title",
                    price = "Enter a price like 24 or 24.50",
                    otherCost = "Enter a cost like 8 or 8.50",
                ),
            ),
            result,
        )
    }

    @Test
    fun `an other cost is added to that of a listing's purchase, and must be money`() {
        val listing = saved(listings().create(ListingForm("Quartz necklace", purchases = listOf(PickedPurchase("r3s4")), otherCost = "2")))
        assertEquals(BigDecimal("17.50"), listing.cost)

        val refused = listings().create(ListingForm("Quartz necklace", purchases = listOf(PickedPurchase("r3s4")), otherCost = "not money"))
        assertEquals(SaveResult.Invalid(FormErrors(otherCost = "Enter a cost like 8 or 8.50")), refused)
    }

    @Test
    fun `editing a listing can move it to another purchase, then to a cost she typed, and keeps it in listing json`() {
        listings().create(ListingForm("Quartz necklace", purchases = listOf(PickedPurchase("p1q2"))))

        val moved = saved(listings().update("a1b2", ListingForm("Quartz necklace", purchases = listOf(PickedPurchase("r3s4")))))
        assertEquals("r3s4" to BigDecimal("15.50"), moved.purchases.single().id to moved.cost)
        assertEquals("15.50", listingJson()["cost"].toString())

        val typed = saved(listings().update("a1b2", ListingForm("Quartz necklace", otherCost = "3")))
        assertEquals(emptyList<UsedPurchase>() to BigDecimal("3"), typed.purchases to typed.cost)
        assertEquals(null, listingJson()["purchases"])
        assertEquals(typed, listings().get("a1b2"))
        assertEquals(listOf(typed), index.all())
    }

    @Test
    fun `a listing linked to a purchase that isn't on the phone keeps the cost it had`() {
        listings().create(ListingForm("Quartz necklace", purchases = listOf(PickedPurchase("p1q2"))))
        pieceCosts.clear()

        val edited = saved(listings().update("a1b2", ListingForm("Quartz pendant", purchases = listOf(PickedPurchase("p1q2")))))

        assertEquals("p1q2" to BigDecimal("8.00"), edited.purchases.single().id to edited.cost)
    }

    @Test
    fun `a listing moved to a purchase that isn't on the phone has no cost`() {
        listings().create(ListingForm("Quartz necklace", purchases = listOf(PickedPurchase("p1q2"))))

        val edited = saved(listings().update("a1b2", ListingForm("Quartz necklace", purchases = listOf(PickedPurchase("gone")))))

        assertEquals("gone" to null, edited.purchases.single().id to edited.cost)
    }

    @Test
    fun `a listing saved before it could have a cost opens with none`() {
        File(root, "2026/2026-12-20_quartz_a1b2").mkdirs()
        File(root, "2026/2026-12-20_quartz_a1b2/listing.json").writeText(
            """{"id": "a1b2", "title": "Quartz", "description": "", "price": null,
               "createdAt": "2026-12-20T15:30:00Z", "photos": [], "status": "draft"}""",
        )

        val listing = listings().get("a1b2")!!

        assertEquals(emptyList<UsedPurchase>() to null, listing.purchases to listing.cost)
    }

    @Test
    fun `the listings made from each purchase are known by purchase, newest first`() {
        listings().create(ListingForm("Quartz necklace", purchases = listOf(PickedPurchase("p1q2"))))
        now = now.plusSeconds(60)
        listings().create(ListingForm("Amethyst ring", otherCost = "6"))
        now = now.plusSeconds(60)
        listings().create(ListingForm("Quartz pendant", purchases = listOf(PickedPurchase("p1q2"))))

        assertEquals(mapOf("p1q2" to listOf(MadeFrom("Quartz pendant"), MadeFrom("Quartz necklace"))), listings().madeFrom())

        listings().update("a1b2", ListingForm("Quartz necklace", purchases = listOf(PickedPurchase("r3s4"))))
        assertEquals(
            mapOf("p1q2" to listOf(MadeFrom("Quartz pendant")), "r3s4" to listOf(MadeFrom("Quartz necklace"))),
            listings().madeFrom(),
        )
    }
}
