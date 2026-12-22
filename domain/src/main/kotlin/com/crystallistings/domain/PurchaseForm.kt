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
)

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
    val itemCost = amount(form.itemCost).getOrNull()
    val others = listOf(form.shipping, form.duties, form.salesTax).map(::amount)
    val total = if (itemCost == null || others.any { it.isFailure }) {
        null
    } else {
        others.fold(itemCost) { sum, it -> sum + (it.getOrThrow() ?: BigDecimal.ZERO) }
    }
    val pieces = pieces(form.pieces)
    return PurchaseFigures(
        total = total?.let(::dollars),
        evenSplit = if (total != null && pieces != null) dollars(evenSplit(total, pieces)) else null,
    )
}

/** [amount] as the screens show money: $1,284.50. */
fun dollars(amount: BigDecimal): String =
    "$" + DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US)).format(amount.setScale(2, RoundingMode.HALF_UP))
