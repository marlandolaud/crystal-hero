package com.crystallistings.domain

import java.math.BigDecimal

/** Pieces of one bulk purchase she picked on the listing form: the purchase's [id], and how many. */
data class PickedPurchase(val id: String, val quantity: Int = 1)

/** Pieces of one bulk purchase a listing uses, by the purchase's [id]; [pieceCost] is null when it isn't known. */
data class UsedPurchase(val id: String, val quantity: Int, val pieceCost: BigDecimal?) {
    /** What these pieces cost her. */
    val cost: BigDecimal? get() = pieceCost?.multiply(BigDecimal(quantity))
}

/**
 * The pieces she [picked], each at its purchase's [pieceCost] now. One of a purchase that isn't on the phone (not back
 * from the share yet) keeps the piece cost the listing [saved], if it already used it.
 */
internal fun usedPurchases(
    picked: List<PickedPurchase>,
    saved: List<UsedPurchase>,
    pieceCost: (id: String) -> BigDecimal?,
): List<UsedPurchase> = picked.map { (id, quantity) ->
    UsedPurchase(id, quantity, pieceCost(id) ?: saved.firstOrNull { it.id == id }?.pieceCost)
}

/** One listing made from a purchase: its [title], and how many of the purchase's pieces it uses. */
data class MadeFrom(val title: String, val quantity: Int = 1) {
    /** "Beaded bracelet ×6", or just the title for one piece. */
    val label: String get() = if (quantity == 1) title else "$title ×$quantity"
}

/** How many of a purchase's pieces these listings use. */
val List<MadeFrom>.pieces: Int get() = sumOf { it.quantity }

/**
 * What a listing made from [purchases] cost her, with its [otherCost]. Null when nothing was given, or while any piece
 * cost isn't known, so part of a cost is never taken for all of it.
 */
internal fun totalCost(purchases: List<UsedPurchase>, otherCost: BigDecimal?): BigDecimal? {
    val costs = purchases.map { it.cost ?: return null } + listOfNotNull(otherCost)
    return costs.reduceOrNull(BigDecimal::add)
}

/**
 * One purchase in the listing screen's Made from list. She can use up to [most] pieces of it, null when it isn't on
 * this phone, so its quantity stays as it is; [pieceCost] and [cost] (of all [quantity]) are null when not known.
 */
data class MadeFromRow(
    val id: String,
    val title: String,
    val pieceCost: String?,
    val quantity: Int,
    val most: Int?,
    val cost: String?,
)

/** The listing screen's Made from section: a row for each purchase used, those still [offered], and the [total] cost (null with nothing to add up). */
data class MadeFromFigures(val rows: List<MadeFromRow>, val offered: List<PurchaseChoice>, val total: String?)

/**
 * The Made from section for what [form] holds so far. A purchase that isn't among [choices] isn't on this phone (not
 * back from the share yet): it keeps the quantity and piece cost the listing [saved].
 */
fun madeFromFigures(form: ListingForm, choices: List<PurchaseChoice>, saved: List<UsedPurchase>): MadeFromFigures {
    val onPhone = choices.associateBy { it.id }
    val used = usedPurchases(form.purchases, saved) { onPhone[it]?.pieceCost }
    val rows = used.map {
        val choice = onPhone[it.id]
        MadeFromRow(
            id = it.id,
            title = choice?.title ?: "A purchase not on this phone",
            pieceCost = it.pieceCost?.let(::dollars),
            quantity = it.quantity,
            most = choice?.available,
            cost = it.cost?.let(::dollars),
        )
    }
    val otherCost = amount(form.otherCost)
    val total = otherCost.map { totalCost(used, it) }.getOrNull()
    return MadeFromFigures(
        rows = rows,
        offered = choices.filter { choice -> used.none { it.id == choice.id } },
        total = when {
            total != null -> dollars(total)
            used.isEmpty() && otherCost.isSuccess -> null
            else -> "Unknown"
        },
    )
}
