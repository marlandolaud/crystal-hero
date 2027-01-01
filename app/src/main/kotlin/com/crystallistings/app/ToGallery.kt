package com.crystallistings.app

/** How far a listing's Copy images to gallery has got. */
sealed interface ToGallery {
    /** Files that left the phone are coming back from the share first: [done] of [total] are back. */
    data class Downloading(val done: Int, val total: Int) : ToGallery

    data object Copying : ToGallery

    /** They couldn't be brought back, and [why]; nothing was copied. */
    data class NotDownloaded(val why: String) : ToGallery

    /** It is over, [copied] or not, and she hasn't been told yet; [why] not, if there is something she can do about it. */
    data class Finished(val copied: Boolean, val why: String? = null) : ToGallery
}
