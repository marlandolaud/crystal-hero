package com.crystallistings.domain

import java.io.File

/**
 * What the Listings screen needs to know about one listing: its [title], a [meta] line with date and
 * photo count ("Dec 20 · 6 photos"), where it is kept ([status], "On phone" or "On share") and its
 * [cover], the first photo's file (null when it has none on the phone).
 */
data class ListingSummary(
    val title: String,
    val id: String = "",
    val meta: String = "",
    val status: String = "On phone",
    val cover: File? = null,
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

/** How many photos and videos [names] holds, as the camera says it: "5 photos, 1 video", "1 photo". */
fun mediaCount(names: List<String>): String {
    val videos = names.count { it.endsWith(".mp4", ignoreCase = true) }
    val photos = names.size - videos
    val photoText = "$photos ${if (photos == 1) "photo" else "photos"}"
    return if (videos == 0) photoText else "$photoText, $videos ${if (videos == 1) "video" else "videos"}"
}
