package com.crystallistings.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val CSV_COLUMNS = listOf(
    "Type", "Date", "Item", "Platform or supplier",
    "Sale price", "Shipping charged", "Gross sales", "Platform fees", "Shipping paid", "Fees + shipping", "Net payout",
    "Cost", "Profit",
    "Item cost", "Purchase shipping", "Duties", "Sales tax", "Pieces", "Purchase total", "Cost per piece",
    "Notes",
)

/** Money as the CSV has it: two places, a plain minus sign, no dollar sign or grouping, so a spreadsheet can add it. */
private fun plain(amount: BigDecimal): String = amount.setScale(2, RoundingMode.HALF_UP).toPlainString()

/**
 * Text as a CSV cell: quoted if it holds a comma, quote or line break, with its quotes doubled. Text a spreadsheet
 * would take for a formula (starting =, +, -, @ or a tab) is kept as text with a leading apostrophe.
 */
private fun cell(text: String): String {
    val safe = if (text.isNotEmpty() && text[0] in "=+-@\t\r") "'$text" else text
    return if (safe.any { it in ",\"\r\n" }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
}

/** The purchases bought in [year], by date, then by when she logged them. */
private fun boughtIn(purchases: List<Purchase>, year: Int): List<Purchase> =
    purchases.filter { it.date.year == year }.sortedWith(compareBy<Purchase> { it.date }.thenBy { it.createdAt })

/**
 * The year-end CSV for [year]: a row for every sale dated that year, by date, then every purchase bought that year, by
 * date and then when she logged it. A sale's figures are the Money screen's (see [moneyTotals]): gross sales are price
 * plus shipping charged, and a sale with no cost counts it as nothing, which its notes say.
 */
fun yearEndCsv(listings: List<Listing>, purchases: List<Purchase>, year: Int): String {
    val sales = listings.filter { it.sale?.date?.year == year }
        .sortedWith(compareBy<Listing> { it.sale!!.date }.thenBy { it.title })
        .map { listing ->
            val sale = listing.sale!!
            val cost = listing.cost ?: BigDecimal.ZERO
            listOf(
                "Sale", sale.date.toString(), cell(listing.title), cell(sale.platform.label),
                plain(sale.price), plain(sale.shippingCharged), plain(sale.price + sale.shippingCharged),
                plain(sale.fees), plain(sale.shippingPaid), plain(sale.fees + sale.shippingPaid), plain(sale.netPayout),
                listing.cost?.let(::plain).orEmpty(), plain(sale.netPayout - cost),
                "", "", "", "", "", "", "",
                if (listing.cost == null) "No cost on the listing; counted as 0.00" else "",
            )
        }
    val bought = boughtIn(purchases, year)
        .map { purchase ->
            listOf(
                "Purchase", purchase.date.toString(), cell(purchase.name), cell(purchase.supplier.label),
                "", "", "", "", "", "", "", "", "",
                plain(purchase.itemCost), plain(purchase.shipping), plain(purchase.duties), plain(purchase.salesTax),
                purchase.pieces.toString(), plain(purchase.total), plain(purchase.costPerPiece),
                cell(purchase.notes),
            )
        }
    return (listOf(CSV_COLUMNS) + sales + bought).joinToString("") { it.joinToString(",") + "\r\n" }
}

private val madeDate = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)

/** A purchase as the PDF lists it: 2026-11-28 · Alibaba · Quartz points, 30 pcs · $240.00. */
private fun describe(purchase: Purchase) =
    "${purchase.date} · ${purchase.supplier.label} · ${purchase.title} · ${dollars(purchase.total)}"

/**
 * The year-end PDF summary for [year], made [today]: the Money screen's totals for that year (see [moneyTotals]) with
 * gross sales per platform and by month, then the purchases bought that year, by date. Each purchase's receipt, as
 * [receipt] gives it, is attached on a page of its own; one it can't give (null) is noted instead.
 */
fun yearEndPdf(
    listings: List<Listing>,
    purchases: List<Purchase>,
    year: Int,
    today: LocalDate,
    zone: ZoneId,
    receipt: (Purchase) -> Jpeg?,
): ByteArray {
    val title = "Crystal sales: $year year-end report"
    val totals = moneyTotals(listings, year, today, zone)
    val blocks = mutableListOf<PdfBlock>(
        PdfBlock.Heading(title),
        PdfBlock.Line("Made ${madeDate.format(today)}. Record keeping, not tax advice."),
        PdfBlock.Gap,
        PdfBlock.Heading("Totals"),
        PdfBlock.Line("${totals.heading}: ${totals.profit}"),
        PdfBlock.Line("Gross sales: ${totals.grossSales}"),
        PdfBlock.Line("Fees + shipping: ${totals.feesAndShipping}"),
        PdfBlock.Line("Cost of items sold: ${totals.costOfItemsSold}"),
        PdfBlock.Line(totals.unsoldStock),
    )
    totals.missingCost?.let { blocks += PdfBlock.Line(it) }
    blocks += PdfBlock.Gap
    val noSales = totals.noSales
    if (noSales != null) {
        blocks += PdfBlock.Line(noSales)
    } else {
        blocks += PdfBlock.Heading("Gross sales by platform")
        totals.platforms.forEach { blocks += PdfBlock.Line("${it.platform}: ${it.gross} · ${it.sales}") }
        blocks += PdfBlock.Gap
        blocks += PdfBlock.Heading("By month")
        totals.months.forEach { blocks += PdfBlock.Line("${it.month}: ${it.sales} · gross ${it.gross} · profit ${it.profit}") }
    }
    blocks += PdfBlock.Gap
    blocks += PdfBlock.Heading("Bulk purchases")
    val bought = boughtIn(purchases, year)
    if (bought.isEmpty()) {
        blocks += PdfBlock.Line("No bulk purchases in $year.")
    } else {
        val count = if (bought.size == 1) "1 purchase" else "${bought.size} purchases"
        blocks += PdfBlock.Line("$count, ${dollars(bought.fold(BigDecimal.ZERO) { sum, it -> sum + it.total })} in all")
    }
    val pictures = mutableListOf<PdfBlock.Picture>()
    bought.forEach { purchase ->
        val image = purchase.receipt?.let { receipt(purchase) }
        val note = when {
            purchase.receipt == null -> " · no receipt"
            image == null -> " · receipt couldn't be added"
            else -> ""
        }
        blocks += PdfBlock.Line(describe(purchase) + note)
        if (image != null) pictures += PdfBlock.Picture("Receipt: ${describe(purchase)}", image)
    }
    return simplePdf(title, blocks + pictures)
}
