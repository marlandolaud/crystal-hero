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
 * Why a listing with [files] photos and videos can't go to the share sheet, or null if it can. Files that have
 * left the phone don't stop it: they are brought back from the share first.
 */
fun whyNoShare(files: Int): String? = if (files == 0) "Take photos to share them" else null
