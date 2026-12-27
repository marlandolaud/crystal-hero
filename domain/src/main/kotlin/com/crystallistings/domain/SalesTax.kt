package com.crystallistings.domain

import java.math.BigDecimal
import java.math.RoundingMode

/** What to say when a typed sales tax rate is refused. */
const val SALES_TAX_RATE_REFUSED = "Enter a rate like 8.25"

/** Below 100, with up to 4 decimals. */
private val ratePattern = Regex("\\d{1,2}(\\.\\d{1,4})?")

/** [typed] as a sales tax rate in percent: above 0 and below 100, with up to 4 decimals; null for anything else. */
fun parseSalesTaxRate(typed: String): BigDecimal? =
    typed.trim().takeIf(ratePattern::matches)?.toBigDecimal()?.takeIf { it.signum() > 0 }

/** [rate] as the screens show it, without trailing zeros or a % sign: 8.25, 8.5, 10. */
fun rateText(rate: BigDecimal): String = rate.stripTrailingZeros().toPlainString()

/**
 * The sales tax on [form]'s item cost at [rate] percent, as the Sales tax field takes it: rounded half up to the cent,
 * like 14.40. Null while the item cost is blank or not a valid amount.
 */
fun salesTaxFor(form: PurchaseForm, rate: BigDecimal): String? {
    val itemCost = amount(form.itemCost).getOrNull() ?: return null
    return (itemCost * rate).movePointLeft(2).setScale(2, RoundingMode.HALF_UP).toPlainString()
}
