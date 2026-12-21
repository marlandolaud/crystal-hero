package com.crystallistings.domain

import java.io.IOException

/** A file came down from the share a different size than the share has it, so it can't be trusted. */
class DownloadCheckFailed(message: String) : IOException(message)

/** Brings listings' full-size files back from the share once they have left the phone, to repost them. */
class ShareDownload(private val listings: Listings) {

    /**
     * Copies each of listing [id]'s photos and videos that isn't on the phone back from [remote], checking each
     * against its size on the share before it is kept. [onProgress] hears how many of the files that weren't on
     * the phone are back, from none to all. Throws if any can't be brought back; those already back stay. Throws,
     * looking for nothing, if the listing isn't on the share.
     */
    fun download(id: String, remote: RemoteFiles, onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }) {
        check(listings.get(id)?.status == ListingStatus.Uploaded) { "Listing $id isn't on the share" }
        val folder = listings.folderPath(id)
        val missing = listings.missingFromPhone(id)
        onProgress(0, missing.size)
        missing.forEachIndexed { done, name ->
            val path = "$folder/$name"
            val size = remote.size(path) ?: throw DownloadCheckFailed("$name isn't on the share")
            listings.putBack(id, name) { into ->
                into.outputStream().use { remote.read(path, it) }
                val landed = into.length()
                if (landed != size) throw DownloadCheckFailed("$name came down as $landed bytes, not $size")
            }
            onProgress(done + 1, missing.size)
        }
    }
}

/** What to tell her when a download from the share fails with [error], in plain words. */
fun whyNoDownload(error: Throwable): String = when {
    error is ShareUnreachable -> "Couldn't reach the share. Check you're on home Wi-Fi, then try again."
    error is ShareRefused -> "Couldn't download: ${error.reason}"
    error.message != null -> "Couldn't download: ${error.message}"
    else -> "Couldn't download the photos"
}
