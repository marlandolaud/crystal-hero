package com.crystallistings.domain

/**
 * What the Listings screen needs to know about one listing: its [title], a [meta] line with date and
 * photo count ("Dec 20 · 6 photos") and where it is kept ([status], "On phone" or "On share").
 */
data class ListingSummary(
    val title: String,
    val id: String = "",
    val meta: String = "",
    val status: String = "On phone",
)

/** What the Listings screen shows. */
sealed interface ListingsView {
    /** No listings yet: show the empty state with its New listing prompt. */
    data object Empty : ListingsView

    /** Show these listings, in this order. */
    data class Showing(val listings: List<ListingSummary>) : ListingsView
}

fun listingsView(listings: List<ListingSummary>): ListingsView =
    if (listings.isEmpty()) ListingsView.Empty else ListingsView.Showing(listings)
