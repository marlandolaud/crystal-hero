package com.crystallistings.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/**
 * One platform's line on the Money screen: its gross sales (as on a 1099-K), how many [sales], and its [share] of
 * the year's gross sales, from 0 to 1, to three places.
 */
data class PlatformTotal(val platform: String, val gross: String, val sales: String, val share: Float)

/** One month's line on the Money screen: how many [sales], their gross, and the profit they made. */
data class MonthTotal(val month: String, val sales: String, val gross: String, val profit: String)

/**
 * The top of the Money screen for [year]: what her sales that year brought in, and the stock still unsold.
 *
 * Gross sales are sale price plus shipping charged to the buyer, as a platform's Form 1099-K reports them, before
 * fees and shipping. Fees + shipping are the platform fees and the shipping she paid. So profit, gross sales less
 * fees and shipping less the cost of items sold, adds up the profit of each sale.
 */
data class MoneyTotals(
    val year: Int,
    /** "Profit, year to date" for this year; "Profit, 2025" for an earlier one. */
    val heading: String,
    val profit: String,
    /** Whether [profit] is a loss, below nothing. */
    val loss: Boolean,
    val grossSales: String,
    val feesAndShipping: String,
    val costOfItemsSold: String,
    /** The cost of the listings unsold at the end of [year] (today, for this year), as a sentence. */
    val unsoldStock: String,
    /** Gross sales per platform, biggest first. */
    val platforms: List<PlatformTotal>,
    /** The months she sold in, in order. */
    val months: List<MonthTotal>,
    /** Says how many sales have no cost, which leaves profit too high; null when every sale has one. */
    val missingCost: String?,
    /** Says there were no sales in [year]; null when there were. */
    val noSales: String?,
)

/** A sale's sums: what it grossed, what fees and shipping took, and what the listing cost (none when not given). */
private class Sold(val sale: Sale, cost: BigDecimal?) {
    val gross: BigDecimal = sale.price + sale.shippingCharged
    val feesAndShipping: BigDecimal = sale.fees + sale.shippingPaid
    val cost: BigDecimal = cost ?: BigDecimal.ZERO
    val profit: BigDecimal get() = gross - feesAndShipping - cost
}

private fun List<Sold>.sum(of: (Sold) -> BigDecimal): BigDecimal = fold(BigDecimal.ZERO) { total, sold -> total + of(sold) }

private fun salesCount(count: Int) = if (count == 1) "1 sale" else "$count sales"

/**
 * The Money screen's totals for [year] from every listing she has: the sales dated that year, and the cost of the
 * listings made by the year's end (by [today], for this year) and not sold by then. Days are counted in [zone].
 */
fun moneyTotals(listings: List<Listing>, year: Int, today: LocalDate, zone: ZoneId): MoneyTotals {
    val sold = listings.mapNotNull { listing -> listing.sale?.takeIf { it.date.year == year }?.let { Sold(it, listing.cost) } }
    val gross = sold.sum(Sold::gross)
    val profit = sold.sum(Sold::profit)
    fun shareOf(amount: BigDecimal) =
        if (gross.signum() == 0) 0f else amount.divide(gross, 3, RoundingMode.HALF_UP).toFloat()
    val platforms = sold.groupBy { it.sale.platform }.entries
        .sortedWith(compareByDescending<Map.Entry<Platform, List<Sold>>> { (_, sales) -> sales.sum(Sold::gross) }.thenBy { it.key })
        .map { (platform, sales) ->
            val platformGross = sales.sum(Sold::gross)
            PlatformTotal(platform.label, dollars(platformGross), salesCount(sales.size), shareOf(platformGross))
        }
    val months = sold.groupBy { it.sale.date.month }.toSortedMap().map { (month, sales) ->
        MonthTotal(
            month.getDisplayName(TextStyle.FULL, Locale.ENGLISH),
            salesCount(sales.size),
            dollars(sales.sum(Sold::gross)),
            signedDollars(sales.sum(Sold::profit)),
        )
    }
    val missing = listings.count { it.cost == null && it.sale?.date?.year == year }
    return MoneyTotals(
        year = year,
        heading = if (year == today.year) "Profit, year to date" else "Profit, $year",
        profit = signedDollars(profit),
        loss = profit.signum() < 0,
        grossSales = dollars(gross),
        feesAndShipping = dollars(sold.sum(Sold::feesAndShipping)),
        costOfItemsSold = dollars(sold.sum(Sold::cost)),
        unsoldStock = unsoldStock(listings, year, today, zone),
        platforms = platforms,
        months = months,
        missingCost = when (missing) {
            0 -> null
            1 -> "1 sale has no cost on the listing, so profit is too high until one is added."
            else -> "$missing sales have no cost on the listing, so profit is too high until one is added."
        },
        noSales = if (sold.isEmpty()) "No sales in $year yet." else null,
    )
}

/** The cost of the listings she had made by the end of [year] (by [today], for this year) and not sold by then. */
private fun unsoldStock(listings: List<Listing>, year: Int, today: LocalDate, zone: ZoneId): String {
    val thisYear = year == today.year
    val end = if (thisYear) today else LocalDate.of(year, Month.DECEMBER, 31)
    val value = listings
        .filter { it.createdAt.atZone(zone).toLocalDate() <= end && (it.sale == null || it.sale.date > end) }
        .mapNotNull { it.cost }
        .fold(BigDecimal.ZERO, BigDecimal::add)
    val whenHeld = if (thisYear) "on hand" else "at the end of $year"
    return "Unsold stock $whenHeld: ${dollars(value)} at cost"
}

/**
 * The years the Money screen offers: this year, and every year she made a listing, a sale or a bulk purchase in
 * ([purchases]), newest first, so each can have its year-end report.
 */
fun moneyYears(listings: List<Listing>, today: LocalDate, zone: ZoneId, purchases: List<Purchase> = emptyList()): List<Int> =
    (listings.flatMap { listOfNotNull(it.createdAt.atZone(zone).year, it.sale?.date?.year) } + purchases.map { it.date.year } + today.year)
        .distinct()
        .sortedDescending()
