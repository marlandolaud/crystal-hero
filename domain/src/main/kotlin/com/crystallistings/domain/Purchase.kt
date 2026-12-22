package com.crystallistings.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate

/** Where a bulk purchase was bought: [json] is how purchase.json spells it, [label] how the screens show it. */
enum class Supplier(val json: String, val label: String) {
    Alibaba("alibaba", "Alibaba"),
    Ebay("ebay", "eBay"),
    Other("other", "Other"),
    ;

    companion object {
        /** The supplier purchase.json spells [json]. */
        fun fromJson(json: String): Supplier = entries.first { it.json == json }
    }
}

/** One bulk purchase (a lot), as recorded in its folder's purchase.json. */
data class Purchase(
    val id: String,
    /** A short name like "Quartz points"; may be blank. */
    val name: String,
    val date: LocalDate,
    val supplier: Supplier,
    val itemCost: BigDecimal,
    val shipping: BigDecimal,
    /** Import duties or customs fees. */
    val duties: BigDecimal,
    val salesTax: BigDecimal,
    val pieces: Int,
    val notes: String,
    /** Her own cost per piece, for pieces worth more or less than the even split; null to use the split. */
    val costPerPieceOverride: BigDecimal?,
    /** The receipt image's file name in the purchase's folder; null when there is none. */
    val receipt: String?,
    /** When she logged it: orders purchases bought on the same day. */
    val createdAt: Instant,
) {
    /** What the lot cost in all: item cost, shipping, duties and sales tax. */
    val total: BigDecimal get() = itemCost + shipping + duties + salesTax

    /** The total split evenly over the pieces, to the cent (half up). */
    val evenSplit: BigDecimal get() = evenSplit(total, pieces)

    /** What one piece cost: her own figure if she set one, otherwise the even split. */
    val costPerPiece: BigDecimal get() = costPerPieceOverride ?: evenSplit

    /** "Quartz points, 30 pcs", or just "30 pcs" with no name. */
    val title: String get() {
        val count = if (pieces == 1) "1 pc" else "$pieces pcs"
        return if (name.isEmpty()) count else "$name, $count"
    }
}

internal fun evenSplit(total: BigDecimal, pieces: Int): BigDecimal =
    total.divide(BigDecimal(pieces), 2, RoundingMode.HALF_UP)
