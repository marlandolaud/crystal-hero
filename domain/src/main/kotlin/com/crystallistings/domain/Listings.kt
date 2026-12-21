package com.crystallistings.domain

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.SecureRandom
import java.time.Instant
import java.time.Clock
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** What the camera takes: a photo (JPEG) or a video (MP4). */
enum class Shot(val extension: String) { Photo("jpg"), Video("mp4") }

sealed interface SaveResult {
    data class Saved(val listing: Listing) : SaveResult
    data class Invalid(val errors: FormErrors) : SaveResult
}

private const val ID_ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789"
private val random = SecureRandom()

/** A random 4-character id like a1b2. Short, so not unique by itself: [Listings] redraws one in use. */
private fun shortId(): String = String(CharArray(4) { ID_ALPHABET[random.nextInt(ID_ALPHABET.length)] })

internal const val LISTING_JSON = "listing.json"

/** A shot's file name: its number, then any extension (01.jpg, 02.mp4). */
private val numbered = Regex("(\\d+)\\.\\w+")
private val shortDate = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)

/**
 * Listings on the phone. Each listing's folder under [root] (<root>/<year>/<folder>/listing.json) is the
 * source of truth; [index] only mirrors it for fast listing and search.
 */
class Listings(
    private val root: File,
    private val index: ListingIndex,
    private val clock: Clock,
    private val newId: () -> String = ::shortId,
) {
    fun create(form: ListingForm): SaveResult {
        val (checked, errors) = check(form)
        if (checked == null) return SaveResult.Invalid(errors)
        val listing = Listing(
            id = unusedId(),
            title = checked.title,
            description = checked.description,
            price = checked.price,
            createdAt = clock.instant().truncatedTo(ChronoUnit.SECONDS),
            photos = emptyList(),
            status = ListingStatus.Draft,
        )
        val folder = folderFor(listing)
        folder.mkdirs()
        save(listing, folder)
        return SaveResult.Saved(listing)
    }

    /** The listing with this [id], read from its folder; null if it isn't on the phone. */
    fun get(id: String): Listing? = folderOf(id)?.let { readListing(it) }

    /** Changes the title, description and price of listing [id]. A new title renames its folder. */
    fun update(id: String, form: ListingForm): SaveResult {
        val (checked, errors) = check(form)
        if (checked == null) return SaveResult.Invalid(errors)
        val current = existingFolder(id)
        val listing = readListing(current).copy(
            title = checked.title,
            description = checked.description,
            price = checked.price,
        )
        // Only the title part of the name changes: the date stays the one it was created under.
        val folder = File(current.parentFile, folderName(dateOfFolder(current.name), listing.title, id))
        if (folder != current) Files.move(current.toPath(), folder.toPath())
        save(listing, folder)
        return SaveResult.Saved(listing)
    }

    /**
     * A new, empty file in listing [id]'s folder for the camera to write one [shot] into; pass it to
     * [addPhoto] or [addVideo] once written. Hidden (leading dot), so it is never taken for one of the
     * listing's files.
     */
    fun newCapture(id: String, shot: Shot = Shot.Photo): File =
        File.createTempFile(".capture-", ".${shot.extension}", existingFolder(id))

    /** Files the shot the camera wrote into [captured] as listing [id]'s next numbered photo (01.jpg, 02.jpg, …). */
    fun addPhoto(id: String, captured: File): Listing = add(id, captured, Shot.Photo)

    /** Files the video the camera wrote into [captured], unchanged, as listing [id]'s next numbered file (03.mp4). */
    fun addVideo(id: String, captured: File): Listing = add(id, captured, Shot.Video)

    private fun add(id: String, captured: File, shot: Shot): Listing {
        val folder = existingFolder(id)
        val current = readListing(folder)
        val file = File(folder, "%02d.%s".format(nextNumber(folder, current.photos), shot.extension))
        Files.move(captured.toPath(), file.toPath())
        val listing = current.copy(photos = current.photos + file.name)
        try {
            save(listing, folder)
        } catch (e: Exception) {
            // Not in listing.json, so not one of its files: hand the shot back rather than leave it numbered.
            Files.move(file.toPath(), captured.toPath())
            throw e
        }
        return listing
    }

    /**
     * Moves listing [id]'s photo or video [name] to position [to] (0 is the cover). Only the order in
     * listing.json changes: files keep their names.
     */
    fun movePhoto(id: String, name: String, to: Int): Listing = changePhoto(id, name) { folder, current ->
        require(to in current.photos.indices) { "No position $to among listing $id's ${current.photos.size} photos" }
        current.copy(photos = current.photos.moved(name, to)).also { save(it, folder) }
    }

    /**
     * Deletes listing [id]'s photo or video [name] from listing.json and the folder. The file is first set
     * aside under a hidden name, so a failed save puts it back, and once saved nothing can bring it back.
     */
    fun deletePhoto(id: String, name: String): Listing = changePhoto(id, name) { folder, current ->
        val file = File(folder, name)
        val aside = File(folder, ".deleting-$name")
        if (file.exists()) Files.move(file.toPath(), aside.toPath(), StandardCopyOption.REPLACE_EXISTING)
        val listing = current.copy(photos = current.photos - name)
        try {
            save(listing, folder)
        } catch (e: Exception) {
            if (aside.exists()) Files.move(aside.toPath(), file.toPath())
            throw e
        }
        aside.delete()
        listing
    }

    /**
     * Replaces listing [id]'s photo [name] with what [write] writes into the file it is given: a hidden file
     * beside the original, moved over it only once written. If [write] fails the original stays as it was.
     * listing.json doesn't change: the photo keeps its name and place. Returns the listing.
     */
    fun replacePhoto(id: String, name: String, write: (File) -> Unit): Listing =
        changePhoto(id, name) { folder, current ->
            require(!isVideo(name)) { "$name is a video, not a photo" }
            val edited = File.createTempFile(".editing-", ".${Shot.Photo.extension}", folder)
            try {
                write(edited)
                Files.move(
                    edited.toPath(),
                    File(folder, name).toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } finally {
                edited.delete()
            }
            current
        }

    /** Runs [change] on listing [id], read from its folder, once [name] is known to be one of its photos. */
    private fun changePhoto(id: String, name: String, change: (folder: File, current: Listing) -> Listing): Listing {
        val folder = existingFolder(id)
        val current = readListing(folder)
        require(name in current.photos) { "$name is not one of listing $id's photos" }
        return change(folder, current)
    }

    /** Every listing, newest first, as the Listings screen shows them. */
    fun summaries(): List<ListingSummary> {
        val folders = listingFolders().associateBy { idOfFolder(it.name) }
        return index.all().sortedByDescending { it.createdAt }.map { listing ->
            val date = shortDate.format(listing.createdAt.atZone(clock.zone))
            ListingSummary(
                title = listing.title,
                id = listing.id,
                meta = "$date · ${mediaCount(listing.photos)}",
                status = listing.status.label,
                cover = listing.photos.firstOrNull()?.let { first -> folders[listing.id]?.let { File(it, first) } },
            )
        }
    }

    /** Listing [id]'s photo and video files, in display order; none if it isn't on the phone. */
    fun photoFiles(id: String): List<File> {
        val folder = folderOf(id) ?: return emptyList()
        return readListing(folder).photos.map { File(folder, it) }
    }

    /** Marks listing [id] on the share: every file was verified there [at] that moment. Returns the listing. */
    fun markUploaded(id: String, at: Instant): Listing {
        val folder = existingFolder(id)
        val listing = readListing(folder).copy(status = ListingStatus.Uploaded, uploadedAt = at)
        save(listing, folder)
        return listing
    }

    /** Where listing [id]'s folder sits under the root, e.g. 2026/2026-12-20_quartz-necklace_a1b2. */
    fun folderPath(id: String): String = existingFolder(id).relativeTo(root).invariantSeparatorsPath

    /** Replaces the index with the listings in the folders on the phone. */
    fun rebuildIndex() {
        index.replaceAll(listingFolders().mapNotNull(::readCompleteListing))
    }

    /** Rebuilds the index if it is empty, e.g. after the app's database was lost. */
    fun rebuildIndexIfEmpty() {
        if (index.all().isEmpty()) rebuildIndex()
    }

    /** The folder's listing, or null if it has no readable listing.json (it is incomplete). */
    private fun readCompleteListing(folder: File): Listing? =
        if (File(folder, LISTING_JSON).isFile) runCatching { readListing(folder) }.getOrNull() else null

    /** Writes listing.json (whole, or not at all), then the index. */
    private fun save(listing: Listing, folder: File) {
        val temp = File(folder, "$LISTING_JSON.tmp")
        temp.writeText(ListingJson.encode(listing))
        Files.move(
            temp.toPath(),
            File(folder, LISTING_JSON).toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE,
        )
        index.put(listing)
    }

    private fun readListing(folder: File): Listing = ListingJson.decode(File(folder, LISTING_JSON).readText())

    private fun folderFor(listing: Listing): File {
        val date = listing.createdAt.atZone(clock.zone).toLocalDate()
        return File(root, "${date.year}/${folderName(date, listing.title, listing.id)}")
    }

    private fun existingFolder(id: String): File = checkNotNull(folderOf(id)) { "No listing $id on the phone" }

    private fun folderOf(id: String): File? = listingFolders().firstOrNull { idOfFolder(it.name) == id }

    private fun unusedId(): String {
        val taken = listingFolders().map { idOfFolder(it.name) }.toSet()
        return generateSequence(newId).first { it !in taken }
    }

    /** One past the highest number taken by a file in [folder] or a name in [photos]: 1 for an empty listing. */
    private fun nextNumber(folder: File, photos: List<String>): Int {
        val names = folder.list().orEmpty().toList() + photos
        return 1 + names.mapNotNull { numbered.matchEntire(it)?.groupValues?.get(1)?.toInt() }.fold(0, ::maxOf)
    }

    /** Every listing folder on the phone: <root>/<year>/<folder>. */
    private fun listingFolders(): List<File> =
        root.listFiles().orEmpty().flatMap { year -> year.listFiles().orEmpty().filter { it.isDirectory } }
}

/** This list with [item] taken out and put back in at [to], as when she moves a photo. */
fun <T> List<T>.moved(item: T, to: Int): List<T> = (this - item).toMutableList().apply { add(to, item) }
