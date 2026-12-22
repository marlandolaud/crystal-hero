package com.crystallistings.domain

import java.math.BigDecimal

/** What she typed on the listing form, before it is checked. */
data class ListingForm(val title: String, val description: String = "", val price: String = "")

/** Why a form can't be saved, per field; null means the field is fine. */
data class FormErrors(val title: String? = null, val price: String? = null)

/** A form that passed its checks. */
internal data class CheckedForm(val title: String, val description: String, val price: BigDecimal?)

/** A plain amount of money as she types it: 24, 24.5 or 24.50. */
internal val money = Regex("\\d+(\\.\\d{1,2})?")

/** Checks [form]: a title is required, and a price, if given, is a plain amount like 24 or 24.50. */
internal fun check(form: ListingForm): Pair<CheckedForm?, FormErrors> {
    val title = form.title.trim()
    val typedPrice = form.price.trim().removePrefix("$").trim()
    val priceOk = typedPrice.isEmpty() || money.matches(typedPrice)
    val errors = FormErrors(
        title = if (title.isEmpty()) "Add a title" else null,
        price = if (priceOk) null else "Enter a price like 24 or 24.50",
    )
    if (errors != FormErrors()) return null to errors
    return CheckedForm(title, form.description, typedPrice.takeIf { it.isNotEmpty() }?.toBigDecimal()) to errors
}
