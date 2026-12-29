package com.crystallistings.domain

import java.io.File

/**
 * What the Listings screen needs to know about one listing: its [title], a [meta] line with date and
 * photo count ("Dec 20 · 6 photos"), where it is kept ([status], "On phone" or "On share") and its
 * [cover], the first photo's file (null when it has none on the phone). A circle shows for each platform it is
 * [postedOn]; [postedOnText] says them in words, null when there are none.
 */
data class ListingSummary(
    val title: String,
    val id: String = "",
    val meta: String = "",
    val status: String = "On phone",
    val cover: File? = null,
    val postedOn: List<Platform> = emptyList(),
) {
    val postedOnText: String? get() = postedOnText(postedOn)
}

/** What the Listings screen shows. */
sealed interface ListingsView {
    /** No listings yet: show the empty state with its New listing prompt. */
    data object Empty : ListingsView

    /** Show these listings, in this order. */
    data class Showing(val listings: List<ListingSummary>) : ListingsView

    /** Her search or chip found nothing: show this [message] in place of the list. */
    data class NoMatches(val message: String) : ListingsView
}

/** What the Listings screen shows of the [listings] that [search] found. */
fun listingsView(listings: List<ListingSummary>, search: Search = Search()): ListingsView {
    if (listings.isNotEmpty()) return ListingsView.Showing(listings)
    val text = search.text.trim()
    val where = search.where
    // Searching for nothing shows every listing, so none found means there are none yet.
    if (text.isEmpty() && where == null) return ListingsView.Empty
    val message = listOfNotNull("No listings", where, if (text.isEmpty()) null else "match “$text”").joinToString(" ")
    return ListingsView.NoMatches(message)
}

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

/** Where a listing she sent to the share stands while it isn't there yet; [label] is how the screens say it. */
sealed class Sending(val label: String) {
    /** Queued until the server can be reached (or, with Upload only on home Wi-Fi, the phone is on Wi-Fi). */
    data object Waiting : Sending("Waiting for home Wi-Fi")

    /** [done] of the listing's [total] photos and videos are on the share. */
    data class Uploading(val done: Int, val total: Int) : Sending("Uploading $done of $total")

    /** It stopped, for a [reason] waiting won't fix; she can send it again once she has. */
    data class Failed(val reason: String?) :
        Sending(if (reason == null) "Couldn't send" else "Couldn't send: $reason")
}

/** [listings] with those being sent, by id in [sending], showing how far along they are instead of their status. */
fun withSending(listings: List<ListingSummary>, sending: Map<String, Sending>): List<ListingSummary> =
    listings.map { listing -> sending[listing.id]?.let { listing.copy(status = it.label) } ?: listing }
