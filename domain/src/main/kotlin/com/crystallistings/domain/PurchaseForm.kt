package com.crystallistings.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale

/** What she typed on the Add purchase form, before it is checked. */
data class PurchaseForm(
    val name: String = "",
    /** The day bought, year first: 2026-11-28. */
    val date: String = "",
    val supplier: Supplier = Supplier.Alibaba,
    val itemCost: String = "",
    val shipping: String = "",
    val duties: String = "",
    val salesTax: String = "",
    val pieces: String = "",
    val notes: String = "",
    /** Her own cost per piece; blank to split the total evenly. */
    val costPerPiece: String = "",
) {
    companion object {
        /** The form filled in with saved [purchase], to edit it: every amount as it was typed. */
        fun of(purchase: Purchase) = PurchaseForm(
            name = purchase.name,
            date = purchase.date.toString(),
            supplier = purchase.supplier,
            itemCost = purchase.itemCost.toPlainString(),
            shipping = purchase.shipping.toPlainString(),
            duties = purchase.duties.toPlainString(),
            salesTax = purchase.salesTax.toPlainString(),
            pieces = purchase.pieces.toString(),
            notes = purchase.notes,
            costPerPiece = purchase.costPerPieceOverride?.toPlainString().orEmpty(),
        )
    }
}

/** Why the Add purchase form can't be saved, per field; null means the field is fine. */
data class PurchaseErrors(
    val date: String? = null,
    val itemCost: String? = null,
    val shipping: String? = null,
    val duties: String? = null,
    val salesTax: String? = null,
    val pieces: String? = null,
    val costPerPiece: String? = null,
)

/** A purchase form that passed its checks. */
internal data class CheckedPurchase(
    val name: String,
    val date: LocalDate,
    val supplier: Supplier,
    val itemCost: BigDecimal,
    val shipping: BigDecimal,
    val duties: BigDecimal,
    val salesTax: BigDecimal,
    val pieces: Int,
    val notes: String,
    val costPerPieceOverride: BigDecimal?,
)

/** What the form shows while she types: the purchase total and the even split, once they can be worked out. */
data class PurchaseFigures(val total: String?, val evenSplit: String?)

private const val AMOUNT = "Enter an amount like 12 or 12.50"
private val wholeNumber = Regex("\\d{1,6}")
private val isoDate = DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT)

/** [typed] as an amount: blank is null, a plain amount like 24 or $24.50 its value, anything else an error. */
internal fun amount(typed: String): Result<BigDecimal?> {
    val text = typed.trim().removePrefix("$").trim()
    return when {
        text.isEmpty() -> Result.success(null)
        money.matches(text) -> Result.success(text.toBigDecimal())
        else -> Result.failure(IllegalArgumentException(AMOUNT))
    }
}

private fun pieces(typed: String): Int? =
    typed.trim().takeIf(wholeNumber::matches)?.toInt()?.takeIf { it >= 1 }

internal fun date(typed: String): LocalDate? =
    try {
        LocalDate.parse(typed.trim(), isoDate)
    } catch (e: DateTimeParseException) {
        null
    }

/** Checks [form]: a date, the item cost and how many pieces are needed; any other amount must be plain money. */
internal fun checkPurchase(form: PurchaseForm): Pair<CheckedPurchase?, PurchaseErrors> {
    val itemCost = amount(form.itemCost)
    val shipping = amount(form.shipping)
    val duties = amount(form.duties)
    val salesTax = amount(form.salesTax)
    val override = amount(form.costPerPiece)
    val pieces = pieces(form.pieces)
    val date = date(form.date)
    val errors = PurchaseErrors(
        date = if (date == null) "Enter a date like 2026-11-28" else null,
        itemCost = if (itemCost.getOrNull() == null) "Enter what the pieces cost, like 180 or 180.50" else null,
        shipping = shipping.exceptionOrNull()?.message,
        duties = duties.exceptionOrNull()?.message,
        salesTax = salesTax.exceptionOrNull()?.message,
        pieces = if (pieces == null) "Enter how many pieces, like 30" else null,
        costPerPiece = override.exceptionOrNull()?.message,
    )
    if (errors != PurchaseErrors()) return null to errors
    return CheckedPurchase(
        name = form.name.trim(),
        date = date!!,
        supplier = form.supplier,
        itemCost = itemCost.getOrThrow()!!,
        shipping = shipping.getOrThrow() ?: BigDecimal.ZERO,
        duties = duties.getOrThrow() ?: BigDecimal.ZERO,
        salesTax = salesTax.getOrThrow() ?: BigDecimal.ZERO,
        pieces = pieces!!,
        notes = form.notes.trim(),
        costPerPieceOverride = override.getOrThrow(),
    ) to errors
}

/** The total and even split for what [form] holds so far: each null until it can be worked out. */
fun purchaseFigures(form: PurchaseForm): PurchaseFigures {
    val total = totalOf(form)
    val split = evenSplitOf(form)
    return PurchaseFigures(total = total?.let(::dollars), evenSplit = split?.let(::dollars))
}

/** The purchase total [form] holds so far; null until it can be worked out. */
private fun totalOf(form: PurchaseForm): BigDecimal? {
    val itemCost = amount(form.itemCost).getOrNull() ?: return null
    val others = listOf(form.shipping, form.duties, form.salesTax).map(::amount)
    if (others.any { it.isFailure }) return null
    return others.fold(itemCost) { sum, it -> sum + (it.getOrThrow() ?: BigDecimal.ZERO) }
}

/** The total [form] holds so far split evenly over its pieces; null until both can be worked out. */
private fun evenSplitOf(form: PurchaseForm): BigDecimal? {
    val total = totalOf(form) ?: return null
    val pieces = pieces(form.pieces) ?: return null
    return evenSplit(total, pieces)
}

/** What one piece costs by [form] so far: her own figure if she typed one, else the even split; null until known. */
private fun pieceCostOf(form: PurchaseForm): BigDecimal? {
    val hers = amount(form.costPerPiece)
    return if (hers.isFailure) null else hers.getOrThrow() ?: evenSplitOf(form)
}

/**
 * The line above Save on Edit purchase while [form]'s piece cost isn't [saved]'s: "Saving updates the cost of 3
 * listings, 2 of them sold", for the [listings] made from it, [sold] of them sold. Null with none, or while the piece
 * cost is unchanged or can't be worked out.
 */
fun pieceCostNotice(form: PurchaseForm, saved: Purchase, listings: Int, sold: Int): String? {
    val cost = pieceCostOf(form) ?: return null
    if (listings == 0 || cost.compareTo(saved.costPerPiece) == 0) return null
    val updates = "Saving updates the cost of " + if (listings == 1) "1 listing" else "$listings listings"
    return when {
        sold == 0 -> updates
        listings == 1 -> "$updates, which has sold"
        else -> "$updates, $sold of them sold"
    }
}

/** "3 listings are made from this purchase" (or "1 listing is"); null for none. */
fun madeFromPurchase(listings: Int): String? = when (listings) {
    0 -> null
    1 -> "1 listing is made from this purchase"
    else -> "$listings listings are made from this purchase"
}

/** "7 pieces are used in 2 listings", or as [madeFromPurchase] says it when each uses one; null for no listings. */
fun piecesUsed(listings: Int, pieces: Int): String? = when {
    pieces == listings -> madeFromPurchase(listings)
    listings == 1 -> "$pieces pieces are used in 1 listing"
    else -> "$pieces pieces are used in $listings listings"
}

/** [amount] as the screens show money: $1,284.50. */
fun dollars(amount: BigDecimal): String =
    "$" + DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US)).format(amount.setScale(2, RoundingMode.HALF_UP))
