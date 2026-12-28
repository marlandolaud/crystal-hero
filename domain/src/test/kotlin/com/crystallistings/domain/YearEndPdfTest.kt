package com.crystallistings.domain

import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
import org.apache.pdfbox.text.PDFTextStripper
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.imageio.ImageIO

/** The year-end PDF summary: the Money screen's totals for the year, the year's purchases, and their receipts. */
class YearEndPdfTest {

    private val zone = ZoneId.of("America/New_York")
    private val today = LocalDate.parse("2026-12-22")

    private fun listing(id: String, cost: String?, sale: Sale? = null) = Listing(
        id = id,
        title = "Listing $id",
        description = "",
        price = null,
        createdAt = Instant.parse("2026-01-05T12:00:00Z"),
        photos = emptyList(),
        status = ListingStatus.Draft,
        otherCost = cost?.let(::BigDecimal),
        sale = sale,
    )

    private fun sale(date: String, platform: Platform, price: String, charged: String = "0", fees: String = "0", paid: String = "0") =
        Sale(LocalDate.parse(date), platform, BigDecimal(price), BigDecimal(charged), BigDecimal(fees), BigDecimal(paid))

    private fun purchase(id: String, date: String, name: String, itemCost: String, receipt: String? = "receipt.jpg") = Purchase(
        id = id,
        name = name,
        date = LocalDate.parse(date),
        supplier = Supplier.Alibaba,
        itemCost = BigDecimal(itemCost),
        shipping = BigDecimal.ZERO,
        duties = BigDecimal.ZERO,
        salesTax = BigDecimal.ZERO,
        pieces = 30,
        notes = "",
        costPerPieceOverride = null,
        receipt = receipt,
        createdAt = Instant.parse("${date}T12:00:00Z"),
    )

    private fun jpeg(width: Int): Jpeg {
        val bytes = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(width, 50, BufferedImage.TYPE_INT_RGB), "jpg", it) }
        return checkNotNull(Jpeg.of(bytes.toByteArray()))
    }

    // The same hand-worked 2026 as MoneyTotalsTest: profit $62.70, gross $104.50, fees + shipping $10.30, cost $31.50.
    private val listings = listOf(
        listing("a", "8.00", sale("2026-11-03", Platform.Depop, "24.00", charged = "5.50", fees = "3.10", paid = "4.20")),
        listing("b", "8.00", sale("2026-12-20", Platform.Depop, "30.00", fees = "3.00")),
        listing("c", "15.50", sale("2026-12-01", Platform.FacebookMarketplace, "45.00")),
        listing("d", "10.00", sale("2025-12-30", Platform.Ebay, "50.00", fees = "6.50")),
        listing("e", "8.00"),
    )

    private val purchases = listOf(
        purchase("p1", "2026-11-28", "Quartz points", "240.00"),
        purchase("p2", "2026-03-02", "Geodes", "180.00", receipt = null),
        purchase("p3", "2025-10-01", "Agate slices", "90.00"),
    )

    private val receipts = mapOf("p1" to jpeg(200), "p3" to jpeg(300))

    private fun pdf(year: Int = 2026, receipt: (Purchase) -> Jpeg? = { receipts[it.id] }) =
        yearEndPdf(listings, purchases, year, today, zone, receipt)

    private fun lines(pdf: ByteArray): List<String> =
        Loader.loadPDF(pdf).use { PDFTextStripper().getText(it) }.lines().map { it.trim() }.filter { it.isNotEmpty() }

    private fun images(pdf: ByteArray): List<Pair<Int, Int>> = Loader.loadPDF(pdf).use { doc ->
        doc.pages.flatMap { page ->
            page.resources.xObjectNames.map { (page.resources.getXObject(it) as PDImageXObject).let { image -> image.width to image.height } }
        }
    }

    @Test
    fun `it is entitled with the year, made today, and is not tax advice`() {
        val lines = lines(pdf())

        assertEquals("Crystal sales: 2026 year-end report", lines[0])
        assertEquals("Made Dec 22, 2026. Record keeping, not tax advice.", lines[1])
        assertEquals("Crystal sales: 2026 year-end report", Loader.loadPDF(pdf()).use { it.documentInformation.title })
    }

    @Test
    fun `its totals are the Money screen's for the year`() {
        val lines = lines(pdf())

        assertTrue(
            lines.containsAll(
                listOf(
                    "Profit, year to date: $62.70",
                    "Gross sales: $104.50",
                    "Fees + shipping: $10.30",
                    "Cost of items sold: $31.50",
                    "Unsold stock on hand: $8.00 at cost",
                ),
            ),
            lines.toString(),
        )
    }

    @Test
    fun `an earlier year's totals are that year's`() {
        val lines = lines(pdf(year = 2025))

        assertTrue(lines.contains("Profit, 2025: $33.50"), lines.toString())
        assertTrue(lines.contains("eBay: $50.00 · 1 sale"), lines.toString())
    }

    @Test
    fun `gross sales are shown per platform, biggest first, as on a 1099-K`() {
        val lines = lines(pdf())

        val heading = lines.indexOf("Gross sales by platform")
        assertEquals(listOf("Depop: $59.50 · 2 sales", "Facebook Marketplace: $45.00 · 1 sale"), lines.subList(heading + 1, heading + 3))
    }

    @Test
    fun `each month with sales has its sales, gross and profit`() {
        val lines = lines(pdf())

        val heading = lines.indexOf("By month")
        assertEquals(
            listOf("November: 1 sale · gross $29.50 · profit $14.20", "December: 2 sales · gross $75.00 · profit $48.50"),
            lines.subList(heading + 1, heading + 3),
        )
    }

    @Test
    fun `a year with no sales says so`() {
        val lines = lines(pdf(year = 2024))

        assertTrue(lines.contains("No sales in 2024 yet."), lines.toString())
        assertFalse(lines.contains("Gross sales by platform"))
        assertFalse(lines.contains("By month"))
    }

    @Test
    fun `sales with no cost are pointed out`() {
        val pdf = yearEndPdf(listOf(listing("a", null, sale("2026-01-02", Platform.Etsy, "10"))), emptyList(), 2026, today, zone) { null }

        assertTrue(lines(pdf).contains("1 sale has no cost on the listing, so profit is too high until one is added."))
    }

    @Test
    fun `the year's bulk purchases are listed, by date, with what they cost in all`() {
        val lines = lines(pdf())

        val heading = lines.indexOf("Bulk purchases")
        assertEquals(
            listOf(
                "2 purchases, $420.00 in all",
                "2026-03-02 · Alibaba · Geodes, 30 pcs · $180.00 · no receipt",
                "2026-11-28 · Alibaba · Quartz points, 30 pcs · $240.00",
            ),
            lines.subList(heading + 1, heading + 4),
        )
    }

    @Test
    fun `a year with no purchases says so`() {
        assertTrue(lines(pdf(year = 2024)).contains("No bulk purchases in 2024."))
    }

    @Test
    fun `one purchase is counted as one`() {
        assertTrue(lines(pdf(year = 2025)).contains("1 purchase, $90.00 in all"))
    }

    @Test
    fun `each receipt from the year is attached on a page of its own, captioned`() {
        val pdf = pdf()

        assertEquals(listOf(200 to 50), images(pdf))
        Loader.loadPDF(pdf).use { doc ->
            val last = PDFTextStripper().apply { startPage = doc.numberOfPages; endPage = doc.numberOfPages }.getText(doc).trim()
            assertEquals("Receipt: 2026-11-28 · Alibaba · Quartz points, 30 pcs · $240.00", last)
        }
    }

    @Test
    fun `receipts are attached in date order`() {
        val both = purchases.map { it.copy(date = it.date.withYear(2026)) }
        val pdf = yearEndPdf(listings, both, 2026, today, zone) { receipts[it.id] }

        // p3 (Oct 1) before p1 (Nov 28).
        assertEquals(listOf(300 to 50, 200 to 50), images(pdf))
    }

    @Test
    fun `a receipt that can't be read is noted, not attached`() {
        val lines = lines(pdf { null })

        assertTrue(lines.contains("2026-11-28 · Alibaba · Quartz points, 30 pcs · $240.00 · receipt couldn't be added"), lines.toString())
        assertEquals(emptyList<Pair<Int, Int>>(), images(pdf { null }))
    }

    @Test
    fun `only purchases with a receipt are asked for one`() {
        val asked = mutableListOf<String>()
        pdf { asked += it.id; receipts[it.id] }

        assertEquals(listOf("p1"), asked)
    }

    @Test
    fun `a purchase with no name is called by its pieces`() {
        val pdf = yearEndPdf(emptyList(), listOf(purchase("p1", "2026-01-02", "", "10", receipt = null)), 2026, today, zone) { null }

        assertTrue(lines(pdf).contains("2026-01-02 · Alibaba · 30 pcs · $10.00 · no receipt"))
    }

    @Test
    fun `the receipt attached is the image it was given`() {
        val receipt = jpeg(64)
        val pdf = yearEndPdf(emptyList(), listOf(purchase("p1", "2026-01-02", "Lot", "10")), 2026, today, zone) { receipt }

        Loader.loadPDF(pdf).use { doc ->
            val page = doc.pages.last()
            val image = page.resources.xObjectNames.single().let { page.resources.getXObject(it) as PDImageXObject }
            assertArrayEquals(receipt.bytes, image.cosObject.createRawInputStream().use { it.readAllBytes() })
        }
    }
}
