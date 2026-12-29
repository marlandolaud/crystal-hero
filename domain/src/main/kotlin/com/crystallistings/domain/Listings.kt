package com.crystallistings.domain

import java.io.File
import java.math.BigDecimal
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.SecureRandom
import java.time.Instant
import java.time.Clock
import java.time.LocalDate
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
internal fun shortId(): String = String(CharArray(4) { ID_ALPHABET[random.nextInt(ID_ALPHABET.length)] })

internal const val LISTING_JSON = "listing.json"

/** The hidden folder in a listing's folder that keeps a thumbnail of each file removed from the phone. */
private const val THUMBS = ".thumbs"

/** A file's thumbnail's name: its own, as a JPEG (01.jpg.jpg, 02.mp4.jpg). */
private fun thumbnailName(name: String) = "$name.jpg"

/** A shot's file name: its number, then any extension (01.jpg, 02.mp4). */
private val numbered = Regex("(\\d+)\\.\\w+")
private val shortDate = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)

/**
 * Listings on the phone. Each listing's folder under [root] (<root>/<year>/<folder>/listing.json) is the
 * source of truth; [index] only mirrors it for fast listing and search.
 * Changes to a listing that is there wait for each other, so none is lost to one made at the same moment (a platform
 * tapped while the form is being saved, or a send finishing).
 */
class Listings(
    private val root: File,
    private val index: ListingIndex,
    private val clock: Clock,
    private val newId: () -> String = ::shortId,
    /** What one piece of the bulk purchase with this id cost; null if it isn't on the phone. */
    private val pieceCost: (purchaseId: String) -> BigDecimal? = { null },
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
            purchases = usedPurchases(checked.purchases, saved = emptyList(), pieceCost),
            otherCost = checked.otherCost,
        )
        val folder = folderFor(listing)
        folder.mkdirs()
        save(listing, folder)
        return SaveResult.Saved(listing)
    }

    /** The listing with this [id], read from its folder; null if it isn't on the phone. */
    fun get(id: String): Listing? = folderOf(id)?.let { readListing(it) }

    /** Changes the title, description, price and costs of listing [id]. A new title renames its folder. */
    @Synchronized
    fun update(id: String, form: ListingForm): SaveResult {
        val (checked, errors) = check(form)
        if (checked == null) return SaveResult.Invalid(errors)
        val current = existingFolder(id)
        val before = readListing(current)
        val listing = before.copy(
            title = checked.title,
            description = checked.description,
            price = checked.price,
            purchases = usedPurchases(checked.purchases, before.purchases, pieceCost),
            otherCost = checked.otherCost,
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

    @Synchronized
    private fun add(id: String, captured: File, shot: Shot): Listing {
        val folder = existingFolder(id)
        val current = readListing(folder)
        val file = File(folder, "%02d.%s".format(nextNumber(folder, current.photos), shot.extension))
        Files.move(captured.toPath(), file.toPath())
        val listing = current.copy(photos = current.photos + file.name).backOnPhone()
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
        current.copy(photos = current.photos.moved(name, to)).backOnPhone().also { save(it, folder) }
    }

    /**
     * Deletes listing [id]'s photo or video [name] from listing.json and the folder. The file is first set
     * aside under a hidden name, so a failed save puts it back, and once saved nothing can bring it back.
     */
    fun deletePhoto(id: String, name: String): Listing = changePhoto(id, name) { folder, current ->
        val file = File(folder, name)
        val aside = File(folder, ".deleting-$name")
        if (file.exists()) Files.move(file.toPath(), aside.toPath(), StandardCopyOption.REPLACE_EXISTING)
        val listing = current.copy(photos = current.photos - name).backOnPhone()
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
     * The photo keeps its name and place; a listing on the share goes back on the phone first. Returns the listing.
     */
    fun replacePhoto(id: String, name: String, write: (File) -> Unit): Listing =
        changePhoto(id, name) { folder, current ->
            require(!isVideo(name)) { "$name is a video, not a photo" }
            // Back on the phone before the photo changes, so the edit is never taken for one on the share.
            val listing = current.backOnPhone().also { save(it, folder) }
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
            listing
        }

    /** Runs [change] on listing [id], read from its folder, once [name] is known to be one of its photos. */
    @Synchronized
    private fun changePhoto(id: String, name: String, change: (folder: File, current: Listing) -> Listing): Listing {
        val folder = existingFolder(id)
        val current = readListing(folder)
        require(name in current.photos) { "$name is not one of listing $id's photos" }
        return change(folder, current)
    }

    /** The listings [search] finds (every listing by default), newest first, as the Listings screen shows them. */
    fun summaries(search: Search = Search()): List<ListingSummary> {
        val folders = listingFolders().associateBy { idOfFolder(it.name) }
        return index.search(search.text).filter(search::keeps).sortedByDescending { it.createdAt }.map { listing ->
            val date = shortDate.format(listing.createdAt.atZone(clock.zone))
            ListingSummary(
                title = listing.title,
                id = listing.id,
                meta = "$date · ${mediaCount(listing.photos)}",
                status = listing.statusLabel,
                cover = listing.photos.firstOrNull()?.let { first -> folders[listing.id]?.let { preview(it, first) } },
                postedOn = listing.postedOn,
            )
        }
    }

    /**
     * The listings made from each bulk purchase, newest first, by purchase id, with the pieces each uses: what each
     * purchase has given. A listing that goes gives its pieces back.
     */
    fun madeFrom(): Map<String, List<MadeFrom>> =
        index.all().sortedByDescending { it.createdAt }
            .flatMap { listing -> listing.purchases.map { it.id to MadeFrom(listing.title, it.quantity) } }
            .groupBy({ it.first }, { it.second })

    /** Every listing in the index, sold or not. */
    fun all(): List<Listing> = index.all()

    /** The Money screen's totals for [year], from every listing in the index (see [moneyTotals]). */
    fun moneyTotals(year: Int): MoneyTotals = moneyTotals(index.all(), year, LocalDate.now(clock), clock.zone)

    /** The years the Money screen offers, newest first, counting the years of [purchases] too (see [moneyYears]). */
    fun moneyYears(purchases: List<Purchase> = emptyList()): List<Int> =
        moneyYears(index.all(), LocalDate.now(clock), clock.zone, purchases)

    /** Records listing [id] as sold, as [form] says, in place of any sale it had. Writes nothing if the form fails its checks. */
    @Synchronized
    fun markSold(id: String, form: SaleForm): SaleResult {
        val folder = existingFolder(id)
        val (sale, errors) = checkSale(form)
        if (sale == null) return SaleResult.Invalid(errors)
        val listing = readListing(folder).copy(sale = sale)
        save(listing, folder)
        return SaleResult.Saved(listing)
    }

    /** Takes listing [id]'s sale away: it is unsold again. Returns the listing. */
    @Synchronized
    fun undoSale(id: String): Listing {
        val folder = existingFolder(id)
        val listing = readListing(folder).copy(sale = null)
        save(listing, folder)
        return listing
    }

    /**
     * Turns [platform] [on] or off among those listing [id] is posted on, changing nothing else: like its sale, it is
     * saved on the phone only, and one on the share stays there. Returns the listing.
     */
    @Synchronized
    fun setPosted(id: String, platform: Platform, on: Boolean): Listing {
        val folder = existingFolder(id)
        val current = readListing(folder)
        val listing = current.copy(postedOn = current.postedOn.with(platform, on))
        save(listing, folder)
        return listing
    }

    /**
     * Gives every listing using pieces of purchase [purchaseId] (sold ones too) its new piece [cost], after an edit to
     * the purchase; what else they cost stays. Saved on the phone only, as a sale is. Returns how many listings it
     * changed: none if they already had that piece cost.
     */
    @Synchronized
    fun changePieceCost(purchaseId: String, cost: BigDecimal): Int {
        val changing = index.all().filter { listing ->
            listing.purchases.any { it.id == purchaseId && it.pieceCost?.compareTo(cost) != 0 }
        }
        changing.forEach { changed ->
            val folder = existingFolder(changed.id)
            val listing = readListing(folder)
            save(listing.copy(purchases = listing.purchases.map { if (it.id == purchaseId) it.copy(pieceCost = cost) else it }), folder)
        }
        return changing.size
    }

    /**
     * Deletes listing [id] from the phone: its folder and its index row. A copy on the share stays there. Its pieces
     * go back to the purchases it used, which count the listings linked to them. Throws, deleting nothing, if it
     * sold: its sale is a record to keep, so it is undone first.
     */
    @Synchronized
    fun delete(id: String) {
        val folder = existingFolder(id)
        check(readListing(folder).sale == null) { "Listing $id sold: undo its sale before deleting it" }
        // Set aside under a hidden name first, so a folder that only partly goes is never taken for a listing.
        val going = File(folder.parentFile, ".deleting-${folder.name}")
        Files.move(folder.toPath(), going.toPath(), StandardCopyOption.ATOMIC_MOVE)
        index.remove(id)
        going.deleteRecursively()
    }

    /** Listing [id]'s photo and video files, in display order; none if it isn't on the phone. */
    fun photoFiles(id: String): List<File> {
        val folder = folderOf(id) ?: return emptyList()
        return readListing(folder).photos.map { File(folder, it) }
    }

    /** Marks listing [id] on the share: every file was verified there [at] that moment. Returns the listing. */
    @Synchronized
    fun markUploaded(id: String, at: Instant): Listing {
        val folder = existingFolder(id)
        val listing = readListing(folder).copy(status = ListingStatus.Uploaded, uploadedAt = at)
        save(listing, folder)
        return listing
    }

    /**
     * Removes listing [id]'s full-size photos and videos from the phone, once it is on the share; the listing
     * stays, with a small thumbnail of each file, made by [thumbnail] (from the file, into the thumbnail) before
     * any file goes. A thumbnail that can't be made is skipped: the file is on the share, so it still goes.
     * Throws, removing nothing, if the listing isn't on the share. Returns the listing, unchanged.
     */
    fun removeFromPhone(id: String, thumbnail: (source: File, into: File) -> Unit): Listing {
        val folder = existingFolder(id)
        val listing = readListing(folder)
        check(listing.status == ListingStatus.Uploaded) { "Listing $id isn't on the share yet" }
        val files = listing.photos.map { File(folder, it) }.filter { it.isFile }
        files.forEach { makeThumbnail(folder, it, thumbnail) }
        files.forEach { it.delete() }
        return listing
    }

    /** Whether any of listing [id]'s full-size photos or videos are on the phone (not yet removed). */
    fun onPhone(id: String): Boolean = photoFiles(id).any { it.isFile }

    /** The names of listing [id]'s photos and videos that aren't on the phone (removed once on the share), in order. */
    fun missingFromPhone(id: String): List<String> {
        val folder = existingFolder(id)
        return readListing(folder).photos.filterNot { File(folder, it).isFile }
    }

    /**
     * Puts listing [id]'s photo or video [name] back on the phone with what [write] writes into the file it is
     * given: a hidden file in the listing's folder, moved into place only once written. If [write] fails, nothing
     * is put back. The listing itself is unchanged.
     */
    fun putBack(id: String, name: String, write: (File) -> Unit) {
        val folder = existingFolder(id)
        val coming = File(folder, ".downloading-$name")
        try {
            write(coming)
            Files.move(coming.toPath(), File(folder, name).toPath(), StandardCopyOption.REPLACE_EXISTING)
        } finally {
            coming.delete()
        }
    }

    /**
     * What to show for each of listing [id]'s photos and videos, in display order: the file itself while it is on
     * the phone, its thumbnail once removed. None if the listing isn't on the phone.
     */
    fun previewFiles(id: String): List<File> {
        val folder = folderOf(id) ?: return emptyList()
        return readListing(folder).photos.map { preview(folder, it) }
    }

    /**
     * Makes [file]'s thumbnail in [folder]'s thumbnails with [thumbnail], into a hidden file moved into place once
     * made. A thumbnail that can't be made is skipped.
     */
    private fun makeThumbnail(folder: File, file: File, thumbnail: (source: File, into: File) -> Unit) {
        val thumbs = File(folder, THUMBS).apply { mkdirs() }
        val into = File(thumbs, thumbnailName(file.name))
        val made = File(thumbs, ".making-${into.name}")
        try {
            thumbnail(file, made)
            Files.move(made.toPath(), into.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            made.delete()
        }
    }

    /** What to show for the file [name] in [folder]: the file while it is there, otherwise its thumbnail. */
    private fun preview(folder: File, name: String): File =
        File(folder, name).takeIf { it.isFile } ?: File(File(folder, THUMBS), thumbnailName(name))

    /** Where listing [id]'s folder sits under the root, e.g. 2026/2026-12-20_quartz-necklace_a1b2. */
    fun folderPath(id: String): String = existingFolder(id).relativeTo(root).invariantSeparatorsPath

    /** What listing [id]'s folder in the gallery is called: its date, then its description (see [galleryFolderName]). */
    fun galleryFolder(id: String): String {
        val folder = existingFolder(id)
        val listing = readListing(folder)
        return galleryFolderName(dateOfFolder(folder.name), listing.description, listing.title)
    }

    /**
     * Puts [listing], read from the share, back on the phone in the folder at [path] under the root (the same
     * place it has on the share), with none of its full-size files: [fetch] writes each of them (by name) into the
     * file it is given, just long enough for [thumbnail] to make its thumbnail; one it writes nothing for has none.
     */
    fun restore(
        path: String,
        listing: Listing,
        fetch: (name: String, into: File) -> Unit,
        thumbnail: (source: File, into: File) -> Unit,
    ) {
        val folder = File(root, path)
        // Made under a hidden name, so a listing whose files stop coming down partway is never taken for one.
        val coming = File(folder.parentFile, ".restoring-${folder.name}")
        coming.deleteRecursively()
        coming.mkdirs()
        try {
            for (name in listing.photos) {
                val fetched = File(coming, name)
                try {
                    fetch(name, fetched)
                    if (fetched.isFile) makeThumbnail(coming, fetched, thumbnail)
                } finally {
                    fetched.delete()
                }
            }
            File(coming, LISTING_JSON).writeText(ListingJson.encode(listing))
            Files.move(coming.toPath(), folder.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } finally {
            coming.deleteRecursively()
        }
        index.put(listing)
    }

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
        root.listFiles().orEmpty().flatMap { year ->
            year.listFiles().orEmpty().filter { it.isDirectory && !it.name.startsWith(".") }
        }
}

/**
 * This listing once its photos or videos change: on the phone only, since the share has the files as they were
 * (and so it is sent again, and never removed from the phone before then).
 */
private fun Listing.backOnPhone(): Listing = copy(status = ListingStatus.Draft, uploadedAt = null)

/** This list with [item] taken out and put back in at [to], as when she moves a photo. */
fun <T> List<T>.moved(item: T, to: Int): List<T> = (this - item).toMutableList().apply { add(to, item) }
