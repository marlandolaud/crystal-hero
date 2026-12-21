package com.crystallistings.domain

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Clock
import java.time.temporal.ChronoUnit

/**
 * Files on the share, under the folder set in Settings (/Crystals). Paths are relative to that folder and
 * '/'-separated, e.g. 2026/2026-12-20_quartz-necklace_a1b2/01.jpg. Calls block, and throw [IOException]
 * when they fail: [ShareUnreachable] when the server can't be reached at all.
 */
interface RemoteFiles {
    /** Makes the folder at [path] and any folders above it that aren't there yet. */
    fun makeFolders(path: String)

    /** Writes everything read [from] into the file at [path], replacing any file there. */
    fun write(path: String, from: InputStream)

    /** Copies the file at [path] [into] the stream; throws if there is none. */
    fun read(path: String, into: OutputStream)

    /** The size in bytes of the file at [path]; null if there is none. */
    fun size(path: String): Long?

    /** Renames the file at [from] to [to], replacing any file there. */
    fun rename(from: String, to: String)

    /** Deletes the file at [path], if there is one. */
    fun delete(path: String)

    /** The names of the folders in the folder at [path] ("" for the top); none if there is no such folder. */
    fun folders(path: String): List<String>
}

/** The server couldn't be reached: not on the home network, or it is off. */
class ShareUnreachable(message: String?, cause: Throwable? = null) : IOException(message, cause)

/** A file on the share isn't the size it is on the phone, so it can't be trusted. */
class UploadCheckFailed(message: String) : IOException(message)

/** The server turned the login away; [reason] says why in plain words, e.g. "Wrong username or password". */
class ShareRefused(val reason: String, cause: Throwable? = null) : IOException(reason, cause)

/** Sends listings from the phone to the share, one folder each under its year. */
class ShareUpload(private val listings: Listings, private val clock: Clock) {

    /**
     * Sends listing [id] to [remote]: its folder, each photo and video, then listing.json, and marks it on the
     * share. Sent again after an interruption, files already there whole are kept. [onProgress] hears how many
     * of the listing's photos and videos are on the share, from none to all. Throws if anything fails, and then
     * the listing stays on the phone as it was.
     */
    fun send(id: String, remote: RemoteFiles, onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }): Listing {
        val folder = listings.folderPath(id)
        val files = listings.photoFiles(id)
        onProgress(0, files.size)
        remote.makeFolders(folder)
        files.forEachIndexed { sent, file ->
            val path = "$folder/${file.name}"
            if (remote.size(path) != file.length()) remote.put(path, file.length()) { file.inputStream() }
            onProgress(sent + 1, files.size)
        }
        val uploaded = checkNotNull(listings.get(id)).copy(
            status = ListingStatus.Uploaded,
            uploadedAt = clock.instant().truncatedTo(ChronoUnit.SECONDS),
        )
        val json = ListingJson.encode(uploaded).encodeToByteArray()
        remote.put("$folder/$LISTING_JSON", json.size.toLong()) { json.inputStream() }
        return listings.markUploaded(id, uploaded.uploadedAt!!)
    }

    /**
     * Writes [open]'s bytes, [size] of them, to [path] on the share: first as a .part file, renamed to [path]
     * only once the share has all of it. A part that isn't all there is deleted.
     */
    private fun RemoteFiles.put(path: String, size: Long, open: () -> InputStream) {
        val part = "$path.part"
        open().use { write(part, it) }
        val landed = size(part)
        if (landed != size) {
            delete(part)
            throw UploadCheckFailed("${path.substringAfterLast('/')} is $landed bytes on the share, not $size")
        }
        rename(part, path)
    }
}
