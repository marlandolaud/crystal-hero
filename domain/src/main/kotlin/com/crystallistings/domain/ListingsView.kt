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
    val videos = names.count(::isVideo)
    val photos = names.size - videos
    val photoText = "$photos ${if (photos == 1) "photo" else "photos"}"
    return if (videos == 0) photoText else "$photoText, $videos ${if (videos == 1) "video" else "videos"}"
}

/**
 * The crop editor's title for the photo [name] of a listing whose files are [names]: "Photo 2 of 5", counting
 * photos only, in the listing's order. Null for a video, or a name that isn't there.
 */
fun editorTitle(names: List<String>, name: String): String? {
    val photos = names.filterNot(::isVideo)
    val position = photos.indexOf(name)
    return if (position < 0) null else "Photo ${position + 1} of ${photos.size}"
}
