package com.crystallistings.domain

import java.math.BigDecimal

/**
 * What she typed on the listing form, before it is checked: [purchaseId] is the bulk purchase she picked, or null
 * for Not from a bulk purchase, when [cost] is what she typed it cost (ignored for a purchase's piece).
 */
data class ListingForm(
    val title: String,
    val description: String = "",
    val price: String = "",
    val purchaseId: String? = null,
    val cost: String = "",
)

/** Why a form can't be saved, per field; null means the field is fine. */
data class FormErrors(val title: String? = null, val price: String? = null, val cost: String? = null)

/** A form that passed its checks. */
internal data class CheckedForm(
    val title: String,
    val description: String,
    val price: BigDecimal?,
    val purchaseId: String? = null,
    /** The cost she typed, when not from a bulk purchase. */
    val cost: BigDecimal? = null,
)

/** A plain amount of money as she types it: 24, 24.5 or 24.50. */
internal val money = Regex("\\d+(\\.\\d{1,2})?")

/** [typed] without spaces around it or a dollar sign: the bare number of an amount she typed. */
fun bareAmount(typed: String) = typed.trim().removePrefix("$").trim()

/** Whether [typed] is blank or a plain amount like 24 or $24.50. */
private fun amountOrBlank(typed: String) = bareAmount(typed).let { it.isEmpty() || money.matches(it) }

/**
 * Checks [form]: a title is required, and a price, if given, is a plain amount like 24 or 24.50. So is a typed
 * cost, unless the listing is from a bulk purchase (then its piece's cost is used, not what was typed).
 */
internal fun check(form: ListingForm): Pair<CheckedForm?, FormErrors> {
    val title = form.title.trim()
    val typedPrice = bareAmount(form.price)
    val costOk = form.purchaseId != null || amountOrBlank(form.cost)
    val errors = FormErrors(
        title = if (title.isEmpty()) "Add a title" else null,
        price = if (amountOrBlank(form.price)) null else "Enter a price like 24 or 24.50",
        cost = if (costOk) null else "Enter a cost like 8 or 8.50",
    )
    if (errors != FormErrors()) return null to errors
    return CheckedForm(
        title,
        form.description,
        typedPrice.takeIf { it.isNotEmpty() }?.toBigDecimal(),
        form.purchaseId,
        if (form.purchaseId == null) bareAmount(form.cost).takeIf { it.isNotEmpty() }?.toBigDecimal() else null,
    ) to errors
}
