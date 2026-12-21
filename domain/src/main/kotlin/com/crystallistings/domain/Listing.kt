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
)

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
}
