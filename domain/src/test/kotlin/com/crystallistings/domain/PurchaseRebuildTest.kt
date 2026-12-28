package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** On a new or reset phone, Rebuild from share brings back the bulk purchases too, and the listings made from them. */
class PurchaseRebuildTest {

    @TempDir
    lateinit var phone: File

    private val remote = InMemoryRemoteFiles()
    private val clock = Clock.fixed(Instant.parse("2026-12-21T15:30:00Z"), ZoneId.of("America/New_York"))
    private val purchases by lazy { Purchases(File(phone, "Purchases"), clock) }
    private val listings by lazy {
        Listings(File(phone, "Crystals"), InMemoryListingIndex(), clock, pieceCost = { purchases.get(it)?.costPerPiece })
    }
    private val rebuild by lazy { ShareRebuild(listings, purchases) }

    private val thumbnail: (File, File) -> Unit = { source, into -> into.writeText("thumb of ${source.readText()}") }

    private val quartzFolder = "Purchases/2026-11-28_quartz-points_p1q2"

    private fun quartzJson(id: String = "p1q2", receipt: String = "\"receipt.jpg\"") = """
        {"id": "$id", "name": "Quartz points", "date": "2026-11-28", "supplier": "alibaba", "itemCost": 180,
         "shipping": 35.50, "duties": 0, "salesTax": 0, "pieces": 30, "notes": "Order 1234",
         "costPerPieceOverride": 9.00, "receipt": $receipt, "createdAt": "2026-11-28T20:00:00Z"}
    """.trimIndent()

    private fun quartzOnShare(receipt: String? = "receipt bytes") {
        remote.files["$quartzFolder/purchase.json"] = quartzJson().encodeToByteArray()
        if (receipt != null) remote.files["$quartzFolder/receipt.jpg"] = receipt.encodeToByteArray()
    }

    private fun listingMadeFromQuartz() {
        remote.files["2026/2026-12-01_quartz-point_a1b2/listing.json"] = """
            {"id": "a1b2", "title": "Quartz point", "description": "", "price": 24,
             "createdAt": "2026-12-01T17:00:00Z", "photos": [], "status": "uploaded", "purchase": "p1q2", "cost": 9.00}
        """.trimIndent().encodeToByteArray()
    }

    @Test
    fun `a purchase on the share comes back, every field as it was, with its receipt`() {
        quartzOnShare()

        rebuild.rebuild(remote, thumbnail)

        val quartz = checkNotNull(purchases.get("p1q2"))
        assertEquals(PurchaseJson.decode(quartzJson()), quartz)
        assertEquals(BigDecimal("9.00"), quartz.costPerPieceOverride)
        assertEquals("receipt bytes", purchases.receiptFile(quartz)?.readText())
    }

    @Test
    fun `a listing made from a purchase comes back linked to it`() {
        quartzOnShare()
        listingMadeFromQuartz()

        rebuild.rebuild(remote, thumbnail)

        val summary = purchases.summaries(listings.madeFrom()).single()
        assertEquals(listOf("Quartz point"), summary.madeFrom)
        assertEquals("Alibaba · Nov 28 · $9.00 each · 29 left", summary.meta)
    }

    @Test
    fun `a listing made from several purchases comes back linked to each, beside one in the old form`() {
        quartzOnShare()
        listingMadeFromQuartz()
        remote.files["2026/2026-12-02_bracelet_c3d4/listing.json"] = """
            {"id": "c3d4", "title": "Bracelet", "description": "", "price": 24, "createdAt": "2026-12-02T17:00:00Z",
             "photos": [], "status": "uploaded", "otherCost": 1.00, "cost": 57.00,
             "purchases": [{"id": "p1q2", "quantity": 6, "pieceCost": 9.00}, {"id": "x9y8", "quantity": 1, "pieceCost": 2.00}]}
        """.trimIndent().encodeToByteArray()

        rebuild.rebuild(remote, thumbnail)

        assertEquals(
            mapOf("p1q2" to listOf(MadeFrom("Bracelet", 6), MadeFrom("Quartz point")), "x9y8" to listOf(MadeFrom("Bracelet"))),
            listings.madeFrom(),
        )
        assertEquals("Alibaba · Nov 28 · $9.00 each · 23 left", purchases.summaries(listings.madeFrom()).single().meta)
        assertEquals(BigDecimal("57.00"), listings.get("c3d4")?.cost)
    }

    @Test
    fun `what came back is counted apart from listings`() {
        quartzOnShare()
        listingMadeFromQuartz()

        assertEquals(RebuildResult(added = 1, incomplete = 0, purchases = 1), rebuild.rebuild(remote, thumbnail))
    }

    @Test
    fun `progress counts the purchase folders with the listing folders`() {
        quartzOnShare()
        listingMadeFromQuartz()
        val heard = mutableListOf<Pair<Int, Int>>()

        rebuild.rebuild(remote, thumbnail) { done, total -> heard += done to total }

        assertEquals(listOf(0 to 2, 1 to 2, 2 to 2), heard)
    }

    @Test
    fun `a purchase already on the phone is left as it is, never fetched again`() {
        purchases.add(PurchaseForm(name = "Mine", date = "2026-11-28", itemCost = "10", pieces = "2"))
        val mine = purchases.all().single()
        remote.files["Purchases/2026-11-28_mine_${mine.id}/purchase.json"] =
            quartzJson(id = mine.id).encodeToByteArray()

        val result = rebuild.rebuild(remote, thumbnail)

        assertEquals(RebuildResult(added = 0, incomplete = 0, purchases = 0), result)
        assertEquals(listOf(mine), purchases.all())
        assertEquals(emptyList<String>(), remote.calls.filter { it.startsWith("read ") })
    }

    @Test
    fun `a purchase folder without purchase json never finished sending, so it is skipped and counted`() {
        remote.files["$quartzFolder/receipt.jpg"] = "receipt bytes".encodeToByteArray()

        val result = rebuild.rebuild(remote, thumbnail)

        assertEquals(RebuildResult(added = 0, incomplete = 1, purchases = 0), result)
        assertEquals(emptyList<Purchase>(), purchases.all())
    }

    @Test
    fun `a purchase json that can't be read is skipped as incomplete`() {
        remote.files["$quartzFolder/purchase.json"] = "{not json".encodeToByteArray()

        assertEquals(RebuildResult(added = 0, incomplete = 1, purchases = 0), rebuild.rebuild(remote, thumbnail))
        assertEquals(emptyList<Purchase>(), purchases.all())
    }

    @Test
    fun `a receipt named outside its folder is skipped as incomplete`() {
        remote.files["$quartzFolder/purchase.json"] = quartzJson(receipt = "\"../../secret.jpg\"").encodeToByteArray()
        val hidden = "Purchases/2026-11-29_lot_h1d3/purchase.json"
        remote.files[hidden] = quartzJson(id = "h1d3", receipt = "\".receipt.jpg\"").encodeToByteArray()

        assertEquals(RebuildResult(added = 0, incomplete = 2, purchases = 0), rebuild.rebuild(remote, thumbnail))
        assertEquals(emptyList<Purchase>(), purchases.all())
    }

    @Test
    fun `a hidden purchase folder on the share isn't read`() {
        remote.files["Purchases/.adding-2026-11-28_quartz-points_p1q2/purchase.json"] = quartzJson().encodeToByteArray()

        assertEquals(RebuildResult(added = 0, incomplete = 0, purchases = 0), rebuild.rebuild(remote, thumbnail))
    }

    @Test
    fun `a receipt missing from the share leaves the purchase without one on the phone`() {
        quartzOnShare(receipt = null)

        rebuild.rebuild(remote, thumbnail)

        val quartz = checkNotNull(purchases.get("p1q2"))
        assertNull(purchases.receiptFile(quartz))
    }

    @Test
    fun `a purchase with no receipt comes back with only purchase json`() {
        remote.files["$quartzFolder/purchase.json"] = quartzJson(receipt = "null").encodeToByteArray()

        rebuild.rebuild(remote, thumbnail)

        assertEquals(listOf("purchase.json"), File(phone, quartzFolder).list()!!.toList())
    }

    @Test
    fun `a purchase coming back when the share fails isn't kept, and the next try brings it back`() {
        quartzOnShare()
        remote.failReadOf = "$quartzFolder/receipt.jpg"

        assertThrows<IOException> { rebuild.rebuild(remote, thumbnail) }

        assertEquals(emptyList<String>(), File(phone, "Purchases").list().orEmpty().toList())
        remote.failReadOf = null
        rebuild.rebuild(remote, thumbnail)
        assertEquals("receipt bytes", purchases.receiptFile(checkNotNull(purchases.get("p1q2")))?.readText())
    }

    @Test
    fun `with no purchases on the share, only listings come back`() {
        listingMadeFromQuartz()

        assertEquals(RebuildResult(added = 1, incomplete = 0, purchases = 0), rebuild.rebuild(remote, thumbnail))
    }
}
