package com.crystallistings.domain

import java.math.BigDecimal

/**
 * What she typed on the listing form, before it is checked: [purchases] are the pieces she picked, each purchase
 * once, and [otherCost] what she typed it cost beyond them.
 */
data class ListingForm(
    val title: String,
    val description: String = "",
    val price: String = "",
    val purchases: List<PickedPurchase> = emptyList(),
    val otherCost: String = "",
)

/** Why a form can't be saved, per field; null means the field is fine. */
data class FormErrors(val title: String? = null, val price: String? = null, val otherCost: String? = null)

/** A form that passed its checks. */
internal data class CheckedForm(
    val title: String,
    val description: String,
    val price: BigDecimal?,
    val purchases: List<PickedPurchase>,
    val otherCost: BigDecimal?,
)

/** A plain amount of money as she types it: 24, 24.5 or 24.50. */
internal val money = Regex("\\d+(\\.\\d{1,2})?")

/** [typed] without spaces around it or a dollar sign: the bare number of an amount she typed. */
fun bareAmount(typed: String) = typed.trim().removePrefix("$").trim()

/**
 * Checks [form]: a title is required, and a price and an other cost, if given, are plain amounts like 24 or 24.50.
 */
internal fun check(form: ListingForm): Pair<CheckedForm?, FormErrors> {
    val title = form.title.trim()
    val price = amount(form.price)
    val otherCost = amount(form.otherCost)
    val errors = FormErrors(
        title = if (title.isEmpty()) "Add a title" else null,
        price = if (price.isSuccess) null else "Enter a price like 24 or 24.50",
        otherCost = if (otherCost.isSuccess) null else "Enter a cost like 8 or 8.50",
    )
    if (errors != FormErrors()) return null to errors
    return CheckedForm(
        title,
        form.description,
        price.getOrThrow(),
        form.purchases,
        otherCost.getOrThrow(),
    ) to errors
}
