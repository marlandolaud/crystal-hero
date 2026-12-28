package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** Purchases and the listings made from them: pieces left, and what each purchase has given. */
class PurchaseLinksTest {

    @TempDir
    lateinit var root: File

    private val ids = ArrayDeque(listOf("p1q2", "r3s4"))

    private fun purchases() = Purchases(
        root = root,
        clock = Clock.fixed(Instant.parse("2026-12-21T15:30:00Z"), ZoneId.of("America/New_York")),
        newId = { ids.removeFirst() },
    )

    private val quartz = PurchaseForm(
        name = "Quartz points",
        date = "2026-11-28",
        supplier = Supplier.Alibaba,
        itemCost = "240",
        pieces = "30",
    )

    private val amethyst = PurchaseForm(date = "2025-10-14", supplier = Supplier.Ebay, itemCost = "77.50", pieces = "5")

    private fun made(vararg titles: String) = titles.map { MadeFrom(it) }

    @Test
    fun `each listing made from a purchase takes one of its pieces, and Money lists them under it`() {
        purchases().add(quartz)
        purchases().add(amethyst)

        val summaries = purchases().summaries(mapOf("p1q2" to made("Quartz pendant", "Quartz necklace")))

        assertEquals("Alibaba · Nov 28 · $8.00 each · 28 left", summaries[0].meta)
        assertEquals(listOf("Quartz pendant", "Quartz necklace"), summaries[0].madeFrom)
        assertEquals("eBay · Oct 14, 2025 · $15.50 each · 5 left", summaries[1].meta)
        assertEquals(emptyList<String>(), summaries[1].madeFrom)
    }

    @Test
    fun `pieces left never goes below none`() {
        purchases().add(quartz.copy(pieces = "1"))

        val meta = purchases().summaries(mapOf("p1q2" to made("Quartz pendant", "Quartz necklace"))).single().meta

        assertEquals("Alibaba · Nov 28 · $240.00 each · 0 left", meta)
    }

    @Test
    fun `the listing screen offers each purchase newest first, with supplier, date, pieces left and piece cost`() {
        purchases().add(quartz)
        purchases().add(amethyst)

        assertEquals(
            listOf(
                PurchaseChoice("p1q2", "Quartz points, 30 pcs", "Quartz points, 30 pcs · Alibaba · Nov 28 (22 left)", BigDecimal("8.00"), 22),
                PurchaseChoice("r3s4", "5 pcs", "5 pcs · eBay · Oct 14, 2025 (5 left)", BigDecimal("15.50"), 5),
            ),
            purchases().choices(mapOf("p1q2" to List(8) { MadeFrom("Quartz $it") })),
        )
    }

    @Test
    fun `a purchase with no pieces left isn't offered, one with a piece left is`() {
        purchases().add(quartz.copy(pieces = "2"))
        purchases().add(amethyst)

        val offered = purchases().choices(
            mapOf("p1q2" to made("Quartz pendant", "Quartz necklace"), "r3s4" to List(4) { MadeFrom("Amethyst $it") }),
        )

        assertEquals(listOf(PurchaseChoice("r3s4", "5 pcs", "5 pcs · eBay · Oct 14, 2025 (1 left)", BigDecimal("15.50"), 1)), offered)
    }

    @Test
    fun `the purchase the open listing is made from is still offered, though its pieces are the last`() {
        purchases().add(quartz.copy(pieces = "2"))
        purchases().add(amethyst.copy(pieces = "1"))
        val madeFrom = mapOf("p1q2" to made("Quartz pendant", "Quartz necklace"), "r3s4" to made("Amethyst ring"))

        val offered = purchases().choices(madeFrom, openListing = listOf(UsedPurchase("p1q2", 1, BigDecimal("120.00"))))

        assertEquals(
            listOf(PurchaseChoice("p1q2", "Quartz points, 2 pcs", "Quartz points, 2 pcs · Alibaba · Nov 28 (1 left)", BigDecimal("120.00"), 1)),
            offered,
        )
    }

    @Test
    fun `more listings linked than pieces counts as none left`() {
        purchases().add(quartz.copy(pieces = "1"))

        assertEquals(
            emptyList<PurchaseChoice>(),
            purchases().choices(mapOf("p1q2" to made("Quartz pendant", "Quartz necklace"))),
        )
    }

    @Test
    fun `a purchase opens by its id, for the piece cost of a listing made from it`() {
        purchases().add(quartz.copy(costPerPiece = "9.25"))

        assertEquals(BigDecimal("9.25"), purchases().get("p1q2")?.costPerPiece)
        assertEquals(null, purchases().get("nope"))
    }

    @Test
    fun `every piece a listing uses counts, and Money names the listing once with how many`() {
        purchases().add(quartz)

        val summary = purchases().summaries(mapOf("p1q2" to listOf(MadeFrom("Beaded bracelet", 6), MadeFrom("Quartz pendant")))).single()

        assertEquals("Alibaba · Nov 28 · $8.00 each · 23 left", summary.meta)
        assertEquals(listOf("Beaded bracelet ×6", "Quartz pendant"), summary.listed)
        // The quantity is only shown: searching for it doesn't find the purchase.
        assertEquals(listOf(summary), listOf(summary).matching("bracelet"))
        assertEquals(emptyList<PurchaseSummary>(), listOf(summary).matching("6"))
    }

    @Test
    fun `one listing can use a purchase up, and more pieces than it has is still none left`() {
        purchases().add(quartz.copy(pieces = "6"))

        assertEquals(emptyList<PurchaseChoice>(), purchases().choices(mapOf("p1q2" to listOf(MadeFrom("Beaded bracelet", 6)))))
        assertEquals(
            "Alibaba · Nov 28 · $40.00 each · 0 left",
            purchases().summaries(mapOf("p1q2" to listOf(MadeFrom("Beaded bracelet", 7)))).single().meta,
        )
    }

    @Test
    fun `the open listing can use the pieces left and those it already has, of each of its purchases`() {
        purchases().add(quartz.copy(pieces = "10"))
        purchases().add(amethyst)
        val madeFrom = mapOf(
            "p1q2" to listOf(MadeFrom("Beaded bracelet", 6), MadeFrom("Quartz pendant", 3)),
            "r3s4" to listOf(MadeFrom("Beaded bracelet", 5)),
        )

        val offered = purchases().choices(
            madeFrom,
            openListing = listOf(UsedPurchase("p1q2", 6, null), UsedPurchase("r3s4", 5, null), UsedPurchase("gone", 1, null)),
        )

        assertEquals(listOf("p1q2" to 7, "r3s4" to 5), offered.map { it.id to it.available })
    }

    @Test
    fun `fewer pieces than listings use is refused by pieces, not by listings`() {
        purchases().add(quartz)

        fun refused(pieces: String, vararg made: MadeFrom) =
            (purchases().update("p1q2", quartz.copy(pieces = pieces), madeFrom = made.toList()) as PurchaseResult.Invalid).errors.pieces

        assertEquals(
            "7 pieces are used in 2 listings, so it needs at least 7 pieces",
            refused("6", MadeFrom("Beaded bracelet", 6), MadeFrom("Quartz pendant")),
        )
        assertEquals("6 pieces are used in 1 listing, so it needs at least 6 pieces", refused("5", MadeFrom("Beaded bracelet", 6)))
        val enough = purchases().update("p1q2", quartz.copy(pieces = "6"), madeFrom = listOf(MadeFrom("Beaded bracelet", 6)))
        assertEquals(6, (enough as PurchaseResult.Saved).purchase.pieces)
    }
}
