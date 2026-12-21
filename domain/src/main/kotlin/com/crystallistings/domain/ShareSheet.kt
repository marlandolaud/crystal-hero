package com.crystallistings.domain

/**
 * The type a listing's files, by [names], are offered to other apps as through the share sheet: JPEG photos,
 * MP4 videos, or any media when there are both.
 */
fun shareMimeType(names: List<String>): String = when {
    names.all(::isVideo) -> "video/mp4"
    names.none(::isVideo) -> "image/jpeg"
    else -> "*/*"
}

/**
 * Why a listing with [files] photos and videos can't go to the share sheet, or null if it can. Only full-size
 * files are shared, so none [onPhone] (only thumbnails here) means none to share.
 */
fun whyNoShare(files: Int, onPhone: Boolean): String? = when {
    files == 0 -> "Take photos to share them"
    !onPhone -> "Its photos are on the share, not this phone"
    else -> null
}
