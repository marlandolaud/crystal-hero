package com.crystallistings.domain

import org.apache.pdfbox.Loader
import org.apache.pdfbox.text.PDFTextStripper
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Mercari counts as a sale's platform everywhere the others do. */
class MercariSaleTest {

    private val today = LocalDate.parse("2026-12-28")
    private val zone = ZoneId.of("America/New_York")

    // 24.00 + 5.50 shipping charged = 29.50 gross.
    private val sold = Listing(
        id = "a1b2",
        title = "Quartz point",
        description = "",
        price = null,
        createdAt = Instant.parse("2026-12-01T12:00:00Z"),
        photos = emptyList(),
        status = ListingStatus.Draft,
        otherCost = BigDecimal("8.00"),
        sale = Sale(
            LocalDate.parse("2026-12-20"),
            Platform.Mercari,
            BigDecimal("24.00"),
            BigDecimal("5.50"),
            BigDecimal("3.10"),
            BigDecimal("4.20"),
        ),
    )

    @Test
    fun `it is spelled mercari in listing json`() {
        assertTrue(ListingJson.encode(sold).contains("\"platform\": \"mercari\""))
        assertEquals(sold, ListingJson.decode(ListingJson.encode(sold)))
    }

    @Test
    fun `Money totals its sales under Mercari`() {
        assertEquals(
            listOf(PlatformTotal("Mercari", "$29.50", "1 sale", share = 1f)),
            moneyTotals(listOf(sold), 2026, today, zone).platforms,
        )
    }

    @Test
    fun `the year-end CSV names Mercari on its sale's row`() {
        assertEquals(
            "Sale,2026-12-20,Quartz point,Mercari,24.00,5.50,29.50,3.10,4.20,7.30,22.20,8.00,14.20,,,,,,,,",
            yearEndCsv(listOf(sold), emptyList(), 2026).split("\r\n")[1],
        )
    }

    @Test
    fun `the year-end PDF totals its sales under Mercari`() {
        val pdf = yearEndPdf(listOf(sold), emptyList(), 2026, today, zone) { null }

        val text = Loader.loadPDF(pdf).use { PDFTextStripper().getText(it) }
        assertTrue(text.lines().any { it.trim() == "Mercari: $29.50 · 1 sale" }, text)
    }
}
