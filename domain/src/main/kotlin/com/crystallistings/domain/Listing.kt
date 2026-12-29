package com.crystallistings.domain

import java.math.BigDecimal
import java.time.Instant

/** One listing, as recorded in its folder's listing.json. */
data class Listing(
    val id: String,
    val title: String,
    val description: String,
    val price: BigDecimal?,
    val createdAt: Instant,
    val photos: List<String>,
    val status: ListingStatus,
    /** When every file was verified on the share; null until then. */
    val uploadedAt: Instant? = null,
    /** The bulk purchases it is made from, with the pieces it uses of each; none when it isn't from one. */
    val purchases: List<UsedPurchase> = emptyList(),
    /** What she typed that it cost her beyond [purchases]; null when nothing. */
    val otherCost: BigDecimal? = null,
    /** What it sold for; null while it is unsold. */
    val sale: Sale? = null,
    /** Where she says it is up for sale, in the order of [postingPlatforms]; it stays when the listing sells. */
    val postedOn: List<Platform> = emptyList(),
) {
    /** What it cost her in all: its [purchases] and [otherCost]; null when she gave no cost, or not all of it is known. */
    val cost: BigDecimal? get() = totalCost(purchases, otherCost)

    /** How the screens show where it stands: Sold once sold, wherever it is kept; otherwise where it is kept. */
    val statusLabel: String get() = if (sale != null) SOLD else status.label
}

/** Where a listing is kept: [json] is how listing.json spells it, [label] how the screens show it. */
enum class ListingStatus(val json: String, val label: String) {
    Draft("draft", "On phone"),
    Uploaded("uploaded", "On share"),
    ;

    companion object {
        fun fromJson(json: String): ListingStatus = entries.first { it.json == json }
    }
}

/** The fast-search index of listings (Room in the app). Rebuildable from the folders. */
interface ListingIndex {
    fun put(listing: Listing)
    fun all(): List<Listing>

    /**
     * The listings with every word of [text] starting a word of their title or description, case ignored;
     * every listing when [text] has no words.
     */
    fun search(text: String): List<Listing>

    fun replaceAll(listings: List<Listing>)

    /** Takes listing [id] out of the index; nothing happens if it isn't there. */
    fun remove(id: String)
}
