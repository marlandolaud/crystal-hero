package com.crystallistings.domain

import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Where she sells, and a listing sold: [json] is how listing.json spells it, [label] how the screens show it. */
enum class Platform(val json: String, val label: String) {
    Depop("depop", "Depop"),
    FacebookMarketplace("facebook", "Facebook Marketplace"),
    Ebay("ebay", "eBay"),
    Etsy("etsy", "Etsy"),
    Mercari("mercari", "Mercari"),
    Other("other", "Other"),
    ;

    companion object {
        /** The platform listing.json spells [json]. */
        fun fromJson(json: String): Platform = entries.first { it.json == json }
    }
}

/** A listing's sale, as recorded in its listing.json's `sale` object. */
data class Sale(
    val date: LocalDate,
    val platform: Platform,
    val price: BigDecimal,
    /** What the buyer paid her for shipping. */
    val shippingCharged: BigDecimal,
    /** What the platform kept. */
    val fees: BigDecimal,
    /** What she paid to ship it. */
    val shippingPaid: BigDecimal,
) {
    /** What she was paid: sale price + shipping charged − platform fees − shipping paid. */
    val netPayout: BigDecimal get() = price + shippingCharged - fees - shippingPaid

    /** Net payout less what the listing [cost] her; null when the listing has no cost. */
    fun profit(cost: BigDecimal?): BigDecimal? = cost?.let { netPayout - it }
}

/** What she typed on the Mark as sold form, before it is checked. Blank amounts other than the price count as none. */
data class SaleForm(
    /** The day sold, year first: 2026-12-21. */
    val date: String = "",
    val platform: Platform = Platform.Depop,
    val price: String = "",
    val shippingCharged: String = "",
    val fees: String = "",
    val shippingPaid: String = "",
)

/**
 * The sale form as it opens for this listing: its sale as recorded, once sold; otherwise [today], the listing's price,
 * and the platform it is posted on, or Depop unless that is exactly one.
 */
fun Listing.saleForm(today: LocalDate): SaleForm = if (sale != null) {
    SaleForm(
        date = sale.date.toString(),
        platform = sale.platform,
        price = sale.price.toPlainString(),
        shippingCharged = sale.shippingCharged.toPlainString(),
        fees = sale.fees.toPlainString(),
        shippingPaid = sale.shippingPaid.toPlainString(),
    )
} else {
    SaleForm(
        date = today.toString(),
        platform = postedOn.singleOrNull() ?: Platform.Depop,
        price = price?.toPlainString().orEmpty(),
    )
}

/** What the Mark as sold form shows while she types: net payout and profit, once they can be worked out. */
data class SaleFigures(val netPayout: String?, val profit: String?)

/** The form's amounts, all money, none blank but the price: null while any isn't an amount, or there's no price. */
private fun amounts(form: SaleForm): List<BigDecimal>? {
    val price = amount(form.price).getOrNull() ?: return null
    val others = listOf(form.shippingCharged, form.fees, form.shippingPaid).map(::amount)
    if (others.any { it.isFailure }) return null
    return listOf(price) + others.map { it.getOrThrow() ?: BigDecimal.ZERO }
}

/** Net payout and profit for what [form] holds so far, for a listing that cost [cost]: each null until it can be worked out. */
fun saleFigures(form: SaleForm, cost: BigDecimal?): SaleFigures {
    val (price, charged, fees, paid) = amounts(form) ?: return SaleFigures(null, null)
    val sale = Sale(LocalDate.MIN, form.platform, price, charged, fees, paid)
    return SaleFigures(signedDollars(sale.netPayout), sale.profit(cost)?.let(::signedDollars))
}

/** [amount] as the screens show money, with a minus sign in front of a loss: −$4.00. */
fun signedDollars(amount: BigDecimal): String = if (amount.signum() < 0) "−" + dollars(amount.negate()) else dollars(amount)

/** Why the Mark as sold form can't be saved, per field; null means the field is fine. */
data class SaleErrors(
    val date: String? = null,
    val price: String? = null,
    val shippingCharged: String? = null,
    val fees: String? = null,
    val shippingPaid: String? = null,
)

/** What came of marking a listing sold: saved, or refused with why per field. */
sealed interface SaleResult {
    data class Saved(val listing: Listing) : SaleResult
    data class Invalid(val errors: SaleErrors) : SaleResult
}

/** Checks [form]: a date and a sale price are needed; any other amount, if given, must be plain money. */
internal fun checkSale(form: SaleForm): Pair<Sale?, SaleErrors> {
    val date = date(form.date)
    val price = amount(form.price)
    val charged = amount(form.shippingCharged)
    val fees = amount(form.fees)
    val paid = amount(form.shippingPaid)
    val errors = SaleErrors(
        date = if (date == null) "Enter a date like 2026-12-21" else null,
        price = if (price.getOrNull() == null) "Enter what it sold for, like 24 or 24.50" else null,
        shippingCharged = charged.exceptionOrNull()?.message,
        fees = fees.exceptionOrNull()?.message,
        shippingPaid = paid.exceptionOrNull()?.message,
    )
    if (errors != SaleErrors()) return null to errors
    fun Result<BigDecimal?>.orZero() = getOrThrow() ?: BigDecimal.ZERO
    return Sale(date!!, form.platform, price.getOrThrow()!!, charged.orZero(), fees.orZero(), paid.orZero()) to errors
}

/** How the listing screen shows its sale: when and where it [sold], and the [figures] it made. */
data class SoldSummary(val sold: String, val figures: String)

private val soldDate = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
private val soldDateWithYear = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)

/** [sale] as the listing screen shows it, for a listing that cost [cost]; a sale from before [today]'s year gives its year. */
fun soldSummary(sale: Sale, cost: BigDecimal?, today: LocalDate): SoldSummary {
    val date = (if (sale.date.year == today.year) soldDate else soldDateWithYear).format(sale.date)
    val figures = listOfNotNull(
        "Net payout ${signedDollars(sale.netPayout)}",
        sale.profit(cost)?.let { "Profit ${signedDollars(it)}" },
    )
    return SoldSummary("Sold $date on ${sale.platform.label}", figures.joinToString(" · "))
}
