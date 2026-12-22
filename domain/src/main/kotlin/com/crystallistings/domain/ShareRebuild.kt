package com.crystallistings.domain

import java.io.ByteArrayOutputStream
import java.io.File

/**
 * What Rebuild from share did: how many listings it [added], how many bulk [purchases] it brought back, and how many
 * [incomplete] folders (of either) it skipped.
 */
data class RebuildResult(val added: Int, val incomplete: Int, val purchases: Int = 0)

private val YEAR = Regex("\\d{4}")

/**
 * Brings the listings on the share back to a new or reset phone, from each folder's listing.json, and the bulk
 * [purchases] too (when given), from each Purchases/ folder's purchase.json.
 */
class ShareRebuild(private val listings: Listings, private val purchases: Purchases? = null) {

    /**
     * Puts each purchase in a Purchases/<purchase> folder on [remote] that isn't on the phone back on it, with its
     * receipt. Then puts each listing in a <year>/<listing> folder on [remote] that isn't on the phone back on it,
     * on share, with a thumbnail of each of its photos and videos made by [thumbnail] from the share's copy (which
     * isn't kept). A folder without a readable listing.json or purchase.json never finished sending, so it is skipped
     * and counted. [onProgress] hears how many of the share's purchase and listing folders are done, from none to
     * all. Throws if the share fails; the purchases and listings already back stay, and one coming back when it
     * failed isn't kept. A listing's link to its purchase is in its listing.json, so it comes back with it.
     */
    fun rebuild(
        remote: RemoteFiles,
        thumbnail: (source: File, into: File) -> Unit,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): RebuildResult {
        // Listings are under their year; Reports and Purchases sit beside the years and hold none.
        val top = remote.folders("")
        val years = top.filter { it.matches(YEAR) }
        val folders = years.flatMap { year -> remote.folders(year).map { "$year/$it" } }
        // A hidden folder is one still being written, never a purchase.
        val purchaseFolders = if (purchases == null || PURCHASES !in top) {
            emptyList()
        } else {
            remote.folders(PURCHASES).filterNot { it.startsWith(".") }.map { "$PURCHASES/$it" }
        }
        val total = purchaseFolders.size + folders.size
        var added = 0
        var restored = 0
        var incomplete = 0
        var done = 0
        onProgress(0, total)
        purchaseFolders.forEach { folder ->
            when (bringBackPurchase(remote, folder, checkNotNull(purchases))) {
                Outcome.Added -> restored++
                Outcome.Incomplete -> incomplete++
                Outcome.AlreadyHere -> Unit
            }
            onProgress(++done, total)
        }
        folders.forEach { folder ->
            when (bringBack(remote, folder, thumbnail)) {
                Outcome.Added -> added++
                Outcome.Incomplete -> incomplete++
                Outcome.AlreadyHere -> Unit
            }
            onProgress(++done, total)
        }
        return RebuildResult(added, incomplete, restored)
    }

    private fun bringBackPurchase(remote: RemoteFiles, folder: String, purchases: Purchases): Outcome {
        val name = folder.substringAfterLast('/')
        val id = idOfFolder(name)
        if (purchases.get(id) != null) return Outcome.AlreadyHere
        val json = "$folder/$PURCHASE_JSON"
        // purchase.json is sent last, so a folder without it (or with one that can't be read) never finished sending.
        val purchase = (if (remote.size(json) == null) null else readPurchase(remote, json))
            ?.takeIf { it.id == id } ?: return Outcome.Incomplete
        purchases.restore(name, purchase) { file, into ->
            val path = "$folder/$file"
            // A receipt the share doesn't have (deleted by hand) only leaves the purchase without one.
            if (remote.size(path) != null) into.outputStream().use { remote.read(path, it) }
        }
        return Outcome.Added
    }

    /** The purchase in the purchase.json at [path] on [remote]; null if it isn't one. */
    private fun readPurchase(remote: RemoteFiles, path: String): Purchase? {
        val text = ByteArrayOutputStream().also { remote.read(path, it) }.toString(Charsets.UTF_8)
        return try {
            // Its receipt must be a plain name in the purchase's own folder, never a path out of it.
            PurchaseJson.decode(text).takeIf { purchase ->
                purchase.receipt.let { it == null || (it == File(it).name && !it.startsWith(".")) }
            }
        } catch (@Suppress("TooGenericExceptionCaught") e: RuntimeException) {
            null
        }
    }

    private enum class Outcome { Added, Incomplete, AlreadyHere }

    private fun bringBack(remote: RemoteFiles, folder: String, thumbnail: (File, File) -> Unit): Outcome {
        // Already on the phone (made here, or brought back before): the phone's copy stays as it is.
        if (listings.get(idOfFolder(folder.substringAfterLast('/'))) != null) return Outcome.AlreadyHere
        val json = "$folder/$LISTING_JSON"
        // listing.json is written last, so a folder without it (or with one that can't be read) never finished sending.
        val listing = (if (remote.size(json) == null) null else readListing(remote, json)) ?: return Outcome.Incomplete
        listings.restore(
            folder,
            // Its files are on the share and not on the phone, whatever listing.json says.
            listing.copy(status = ListingStatus.Uploaded),
            // A file the share doesn't have (deleted by hand) only goes without its thumbnail.
            fetch = { file, into ->
                val path = "$folder/$file"
                if (remote.size(path) != null) into.outputStream().use { remote.read(path, it) }
            },
            thumbnail = thumbnail,
        )
        return Outcome.Added
    }

    /** The listing in the listing.json at [path] on [remote]; null if it isn't one. */
    private fun readListing(remote: RemoteFiles, path: String): Listing? {
        val text = ByteArrayOutputStream().also { remote.read(path, it) }.toString(Charsets.UTF_8)
        return try {
            // Each file must be a plain name in the listing's own folder, never a path out of it.
            ListingJson.decode(text).takeIf { listing -> listing.photos.all { it == File(it).name && !it.startsWith(".") } }
        } catch (@Suppress("TooGenericExceptionCaught") e: RuntimeException) {
            null
        }
    }
}

/** What to tell her once Rebuild from share is done, in plain words. */
fun rebuildMessage(result: RebuildResult): String {
    fun count(n: Int, what: String) = if (n == 1) "1 $what" else "$n ${what}s"
    val added = when {
        result.added == 0 && result.purchases == 0 -> "No new listings on the share"
        result.purchases == 0 -> "Added ${count(result.added, "listing")} from the share"
        result.added == 0 -> "Added ${count(result.purchases, "purchase")} from the share"
        else -> "Added ${count(result.added, "listing")} and ${count(result.purchases, "purchase")} from the share"
    }
    return when (result.incomplete) {
        0 -> added
        1 -> "$added · Skipped 1 incomplete folder"
        else -> "$added · Skipped ${result.incomplete} incomplete folders"
    }
}

/** What to tell her when Rebuild from share fails with [error], in plain words. */
fun whyNoRebuild(error: Throwable): String = when {
    error is ShareUnreachable -> "Couldn't reach the share. Check you're on home Wi-Fi, then try again."
    error is ShareRefused -> "Couldn't rebuild: ${error.reason}"
    error.message != null -> "Couldn't rebuild: ${error.message}"
    else -> "Couldn't rebuild from the share"
}
