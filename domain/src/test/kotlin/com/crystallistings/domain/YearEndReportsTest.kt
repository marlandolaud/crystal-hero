package com.crystallistings.domain

import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
import org.apache.pdfbox.text.PDFTextStripper
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import javax.imageio.ImageIO

/** Integration: year-end reports made from real listing and purchase folders, kept on the phone, and sent to the share. */
class YearEndReportsTest {

    @TempDir
    lateinit var phone: File

    private val clock = Clock.fixed(Instant.parse("2026-12-22T15:00:00Z"), ZoneId.of("America/New_York"))
    private val index = InMemoryListingIndex()
    private val remote = InMemoryRemoteFiles()

    private val purchases by lazy { Purchases(File(phone, "Purchases"), clock) }
    private val listings by lazy { Listings(File(phone, "Crystals"), index, clock, pieceCost = { purchases.get(it)?.costPerPiece }) }
    private val reportsRoot by lazy { File(phone, "Reports") }
    private val reports by lazy { YearEndReports(reportsRoot, listings, purchases, clock) }

    private fun image(format: String, width: Int = 40): ByteArray =
        ByteArrayOutputStream().also { ImageIO.write(BufferedImage(width, 30, BufferedImage.TYPE_INT_RGB), format, it) }.toByteArray()

    private fun buy(name: String, receipt: ByteArray? = null, extension: String = "jpg"): String {
        val form = PurchaseForm(name = name, date = "2026-11-28", itemCost = "240", pieces = "30")
        val saved = purchases.add(form, receipt?.let { bytes -> Receipt(extension) { it.writeBytes(bytes) } })
        return (saved as PurchaseResult.Saved).purchase.id
    }

    private fun sell(title: String, purchaseId: String?, price: String) {
        val id = (listings.create(ListingForm(title, purchases = listOfNotNull(purchaseId?.let { PickedPurchase(it) }))) as SaveResult.Saved).listing.id
        listings.markSold(id, SaleForm("2026-12-01", Platform.Depop, price))
    }

    private fun pdfText(file: File) = Loader.loadPDF(file).use { PDFTextStripper().getText(it) }

    private fun pdfImages(file: File): List<ByteArray> = Loader.loadPDF(file).use { doc ->
        doc.pages.flatMap { page ->
            page.resources.xObjectNames.map {
                (page.resources.getXObject(it) as PDImageXObject).cosObject.createRawInputStream().use { s -> s.readAllBytes() }
            }
        }
    }

    @Test
    fun `a report is a CSV and a PDF, kept on the phone in the year's folder`() {
        val files = reports.make(2026)

        assertEquals(
            listOf(File(reportsRoot, "2026/2026-sales-and-purchases.csv"), File(reportsRoot, "2026/2026-summary.pdf")),
            files,
        )
        assertTrue(files.all { it.isFile })
    }

    @Test
    fun `the CSV has the year's sales and purchases from the listing and purchase folders`() {
        val lot = buy("Quartz points")
        sell("Quartz point", lot, "24")

        val csv = reports.make(2026)[0].readText()

        assertTrue(csv.contains("\r\nSale,2026-12-01,Quartz point,Depop,24.00,0.00,24.00,0.00,0.00,0.00,24.00,8.00,16.00,"), csv)
        assertTrue(csv.contains("\r\nPurchase,2026-11-28,Quartz points,Alibaba,"), csv)
    }

    @Test
    fun `the PDF has the year's totals and the receipt kept with each purchase`() {
        val receipt = image("jpg")
        val lot = buy("Quartz points", receipt)
        sell("Quartz point", lot, "24")

        val pdf = reports.make(2026)[1]

        assertTrue(pdfText(pdf).contains("Profit, year to date: $16.00"), pdfText(pdf))
        assertArrayEquals(receipt, pdfImages(pdf).single())
    }

    @Test
    fun `a receipt that isn't a JPEG is turned into one by the converter it is given`() {
        val png = image("png", width = 77)
        buy("Quartz points", png, extension = "png")
        val converted = image("jpg", width = 77)
        val seen = mutableListOf<String>()
        val reports = YearEndReports(reportsRoot, listings, purchases, clock) { file ->
            seen += file.name
            Jpeg.of(if (file.readBytes().contentEquals(png)) converted else file.readBytes())
        }

        val pdf = reports.make(2026)[1]

        assertEquals(listOf("receipt.png"), seen)
        assertArrayEquals(converted, pdfImages(pdf).single())
    }

    @Test
    fun `with no converter a receipt that isn't a JPEG is noted instead`() {
        buy("Quartz points", image("png"), extension = "png")

        val pdf = reports.make(2026)[1]

        assertTrue(pdfText(pdf).contains("receipt couldn't be added"))
        assertEquals(0, pdfImages(pdf).size)
    }

    @Test
    fun `a receipt that can't be read is noted, and the report still made`() {
        buy("Quartz points", image("jpg"))
        val reports = YearEndReports(reportsRoot, listings, purchases, clock) { throw IOException("unreadable") }

        val pdf = reports.make(2026)[1]

        assertTrue(pdfText(pdf).contains("receipt couldn't be added"))
    }

    @Test
    fun `a receipt that has gone from its folder is noted`() {
        buy("Quartz points", image("jpg"))
        File(phone, "Purchases").walk().filter { it.name == "receipt.jpg" }.forEach { it.delete() }

        assertTrue(pdfText(reports.make(2026)[1]).contains("receipt couldn't be added"))
    }

    @Test
    fun `making it again replaces the year's files with what is there now`() {
        reports.make(2026)
        sell("Geode", null, "45")

        val csv = reports.make(2026)[0].readText()

        assertTrue(csv.contains("Geode"))
        assertEquals(setOf("2026-sales-and-purchases.csv", "2026-summary.pdf"), File(reportsRoot, "2026").list()!!.toSet())
    }

    @Test
    fun `each year's report is kept apart`() {
        reports.make(2025)
        reports.make(2026)

        assertEquals(listOf("2025-sales-and-purchases.csv", "2025-summary.pdf"), reports.files(2025).map { it.name })
        assertEquals(listOf("2026-sales-and-purchases.csv", "2026-summary.pdf"), reports.files(2026).map { it.name })
    }

    @Test
    fun `a year with no report made has no files`() {
        assertEquals(emptyList<File>(), reports.files(2026))
    }

    @Test
    fun `sending puts both files in Reports under the year on the share, as they are on the phone`() {
        val made = reports.make(2026)

        reports.send(2026, remote)

        assertEquals(setOf("Reports/2026/2026-sales-and-purchases.csv", "Reports/2026/2026-summary.pdf"), remote.files.keys)
        assertArrayEquals(made[0].readBytes(), remote.files.getValue("Reports/2026/2026-sales-and-purchases.csv"))
        assertArrayEquals(made[1].readBytes(), remote.files.getValue("Reports/2026/2026-summary.pdf"))
        assertTrue("makeFolders Reports/2026" in remote.calls)
    }

    @Test
    fun `each file goes up as a part, renamed once all of it is there`() {
        reports.make(2026)

        reports.send(2026, remote)

        assertTrue(
            remote.calls.containsAll(
                listOf(
                    "write Reports/2026/2026-summary.pdf.part",
                    "rename Reports/2026/2026-summary.pdf.part Reports/2026/2026-summary.pdf",
                ),
            ),
        )
    }

    @Test
    fun `a file that lands short is deleted and the send fails, leaving the report on the phone`() {
        val made = reports.make(2026)
        remote.shortWrites += "Reports/2026/2026-summary.pdf.part"

        assertThrows<UploadCheckFailed> { reports.send(2026, remote) }

        assertFalse("Reports/2026/2026-summary.pdf.part" in remote.files)
        assertFalse("Reports/2026/2026-summary.pdf" in remote.files)
        assertTrue(made.all { it.isFile })
    }

    @Test
    fun `when the share can't be reached the send fails and the report stays on the phone`() {
        val made = reports.make(2026)
        remote.unreachable = true

        assertThrows<ShareUnreachable> { reports.send(2026, remote) }

        assertTrue(made.all { it.isFile })
    }

    @Test
    fun `a year with no report made can't be sent`() {
        assertThrows<IOException> { reports.send(2026, remote) }

        assertEquals(emptyMap<String, ByteArray>(), remote.files)
    }
}
