package com.crystallistings.app

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crystallistings.app.camera.ListingCamera
import com.crystallistings.app.editor.DetailView
import com.crystallistings.app.editor.EditorPhoto
import com.crystallistings.app.editor.PhotoDetail
import com.crystallistings.app.editor.readDetail
import com.crystallistings.app.editor.readPhoto
import com.crystallistings.app.editor.writeEdit
import com.crystallistings.app.editor.writeThumbnail
import com.crystallistings.domain.CropEdit
import com.crystallistings.domain.editorTitle
import com.crystallistings.domain.Gallery
import com.crystallistings.domain.GalleryFolderUnusable
import com.crystallistings.domain.Listing
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.Listings
import com.crystallistings.domain.Platform
import com.crystallistings.domain.PurchaseChoice
import com.crystallistings.domain.Purchases
import com.crystallistings.domain.RemoteFiles
import com.crystallistings.domain.ShareDownload
import com.crystallistings.domain.whyNoDownload
import com.crystallistings.domain.ListingsView
import com.crystallistings.domain.SaleForm
import com.crystallistings.domain.SaleResult
import com.crystallistings.domain.SaveResult
import com.crystallistings.domain.Search
import com.crystallistings.domain.Shot
import com.crystallistings.domain.listingsView
import com.crystallistings.domain.Sending
import com.crystallistings.domain.withSending
import com.crystallistings.app.sync.SendToShare
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

private const val TAG = "ListingsViewModel"

/** Runs [Listings] (blocking file and database work) off the main thread for the screens. */
class ListingsViewModel(
    private val listings: Listings,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /** Sends listings to the share; none, and nothing is ever sent. */
    private val sendToShare: SendToShare? = null,
    /** Writes a thumbnail of a photo or video (the first file) into the second, for Remove from phone. */
    private val thumbnail: (File, File) -> Unit = ::writeThumbnail,
    /** Opens the files on the share, to bring listings back from; null when the share isn't set up in Settings. */
    private val shareFiles: () -> RemoteFiles? = { null },
    /** Her bulk purchases, for From bulk purchase; none, and there is nothing to pick. */
    private val purchases: Purchases? = null,
    /** The phone's gallery, to copy listings' files into; none, and nothing can be. */
    private val gallery: Gallery? = null,
) : ViewModel() {
    private val download = ShareDownload(listings)
    private val photoChanges = Mutex()
    private val postings = Mutex()
    private val _view = MutableStateFlow<ListingsView?>(null)
    private val _sending = MutableStateFlow(emptyMap<String, Sending>())
    private val _toGallery = MutableStateFlow(emptyMap<String, ToGallery>())
    private val refreshes = Mutex()

    /** Listings queued or being sent to the share, by id. */
    val sending: StateFlow<Map<String, Sending>> = _sending

    /** What the Listings screen shows; null until the index has been read. */
    val view: StateFlow<ListingsView?> = _view

    /**
     * What she is searching for on the Listings screen. Compose state rather than a flow, so the search bar
     * shows each letter as she types it.
     */
    var search: Search by mutableStateOf(Search())
        private set

    /** Reads the listings again, e.g. once Rebuild from share has added some. */
    fun reload() {
        viewModelScope.launch { refresh() }
    }

    /** Shows the listings [search] finds. */
    fun search(search: Search) {
        this.search = search
        viewModelScope.launch { refresh() }
    }

    init {
        viewModelScope.launch {
            withContext(io) { listings.rebuildIndexIfEmpty() }
            refresh()
        }
        // A send moving along or finishing changes what Listings shows.
        sendToShare?.let { queue ->
            viewModelScope.launch {
                queue.sending.collect {
                    _sending.value = it
                    refresh()
                }
            }
        }
    }

    /**
     * Queues listing [id] to be sent to the share in the background. Returns false, sending nothing, if the
     * share isn't set up in Settings.
     */
    suspend fun sendToShare(id: String): Boolean {
        val queue = sendToShare ?: return false
        val total = withContext(io) { listings.photoFiles(id).size }
        return withContext(io) { queue.send(id, total) }
    }

    /**
     * The purchases listing [id] (null for a new one) can use: hers with pieces left, newest first, counting the
     * pieces the listing already uses as left.
     */
    suspend fun purchaseChoices(id: String?): List<PurchaseChoice> = withContext(io) {
        val its = id?.let(listings::get)?.purchases.orEmpty()
        purchases?.choices(listings.madeFrom(), openListing = its).orEmpty()
    }

    suspend fun load(id: String): Listing? = withContext(io) { listings.get(id) }

    /** Listing [id]'s file [name], to play; null if it isn't on the phone. */
    suspend fun fileOnPhone(id: String, name: String): File? =
        withContext(io) { listings.photoFiles(id).firstOrNull { it.name == name && it.isFile } }

    /** Whether any of listing [id]'s full-size photos and videos are on the phone. */
    suspend fun onPhone(id: String): Boolean = withContext(io) { listings.onPhone(id) }

    /** Whether every one of listing [id]'s full-size photos and videos is on the phone (none removed, or all back). */
    suspend fun allOnPhone(id: String): Boolean = withContext(io) { listings.missingFromPhone(id).isEmpty() }

    /** What to show for listing [id]'s photos and videos: the files while on the phone, then their thumbnails. */
    suspend fun previewFiles(id: String): List<File> = withContext(io) { listings.previewFiles(id) }

    /**
     * Removes listing [id]'s full-size files from the phone, keeping thumbnails; only once it is on the share. Then
     * its copies in the gallery go too. Returns whether the full-size files are gone; if not, they are all still
     * there, copies too. Copies that couldn't be deleted are still [inGallery].
     */
    suspend fun removeFromPhone(id: String): Boolean {
        val removed = try {
            withContext(io) { listings.removeFromPhone(id, thumbnail) }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            Log.w(TAG, "Couldn't remove listing $id from the phone", e)
            false
        }
        if (removed) {
            removeFromGallery(id)
            refresh()
        }
        return removed
    }

    /** Whether any of listing [id]'s copies are in the phone's gallery now. */
    suspend fun inGallery(id: String): Boolean = orNull("look for listing $id in the gallery") { gallery?.has(id) } ?: false

    /** How far each listing's copy to the gallery has got, by listing id; none for a listing with nothing to say. */
    val toGallery: StateFlow<Map<String, ToGallery>> = _toGallery

    /**
     * Copies listing [id]'s photos and videos into a gallery folder of its own, first bringing back from the share any
     * that have left the phone; all of them, or none. Carries on if she leaves the listing: [toGallery] says how it is
     * going. Does nothing while a copy of it is already on its way.
     */
    fun copyToGallery(id: String) {
        if (_toGallery.value[id].let { it is ToGallery.Downloading || it is ToGallery.Copying }) return
        fun now(step: ToGallery) = _toGallery.update { it + (id to step) }
        now(ToGallery.Copying)
        viewModelScope.launch {
            if (!allOnPhone(id)) {
                now(ToGallery.Downloading(0, 0))
                val why = bringBack(id) { done, total -> now(ToGallery.Downloading(done, total)) }
                if (why != null) {
                    now(ToGallery.NotDownloaded(why))
                    return@launch
                }
                now(ToGallery.Copying)
            }
            var why: String? = null
            val copied = orNull("copy listing $id to the gallery") {
                try {
                    checkNotNull(gallery) { "No gallery" }.copy(id, listings.galleryFolder(id), listings.photoFiles(id))
                } catch (e: GalleryFolderUnusable) {
                    why = e.message
                    throw e
                }
            } != null
            now(ToGallery.Finished(copied, why))
        }
    }

    /** She has been told how listing [id]'s copy to the gallery ended. */
    fun toldOfCopy(id: String) = _toGallery.update { it - id }

    /** Deletes listing [id]'s copies from the gallery, if it has any. Returns whether none are left. */
    suspend fun removeFromGallery(id: String): Boolean =
        orNull("remove listing $id from the gallery") { gallery?.remove(id) ?: Unit } != null

    /**
     * Brings back from the share any of listing [id]'s full-size files that have left the phone; [onProgress] hears
     * how many of how many are back. A listing with every file on the phone is left as it is, without going to the
     * share. Returns null once every file is on the phone, otherwise why not, in plain words.
     */
    suspend fun bringBack(id: String, onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }): String? {
        return try {
            withContext(io) {
                val remote = shareFiles()
                when {
                    listings.missingFromPhone(id).isEmpty() -> null
                    remote == null -> "Set up the share in Settings first"
                    else -> {
                        download.download(id, remote, onProgress)
                        null
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            Log.w(TAG, "Couldn't bring listing $id back from the share", e)
            whyNoDownload(e)
        }
    }

    /** Saves a new listing ([id] null) or changes one. */
    suspend fun save(id: String?, form: ListingForm): SaveResult {
        val result = withContext(io) { if (id == null) listings.create(form) else listings.update(id, form) }
        if (result is SaveResult.Saved) refresh()
        return result
    }

    /**
     * Records listing [id] as sold, as [form] says, in place of any sale it had; or says why the form can't be saved.
     * Null if it couldn't be saved for another reason (then the listing is as it was).
     */
    suspend fun markSold(id: String, form: SaleForm): SaleResult? {
        val result = orNull("record the sale of listing $id") { listings.markSold(id, form) }
        if (result is SaleResult.Saved) refresh()
        return result
    }

    /** Takes listing [id]'s sale away: it is unsold again. Returns whether it is; if not, it is still sold. */
    suspend fun undoSale(id: String): Boolean {
        val undone = orNull("undo the sale of listing $id") { listings.undoSale(id) } != null
        if (undone) refresh()
        return undone
    }

    /**
     * Turns [platform] [on] or off among those listing [id] is posted on, in the order she taps them, and even if she
     * leaves the listing straight away. Returns the platforms it is now posted on; null if it couldn't be saved.
     */
    suspend fun setPosted(id: String, platform: Platform, on: Boolean): List<Platform>? = viewModelScope.async {
        val saved = postings.withLock {
            orNull("save where listing $id is posted") { listings.setPosted(id, platform, on).postedOn }
        }
        if (saved != null) refresh()
        saved
    }.await()

    /** Runs [work] off the main thread; null, logged, if it fails. */
    private suspend fun <T> orNull(what: String, work: () -> T): T? = try {
        withContext(io) { work() }
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        Log.w(TAG, "Couldn't $what", e)
        null
    }

    /**
     * Deletes listing [id] from the phone, folder and all, and its copies from the gallery. The copies go first:
     * without the listing nothing in the app could remove them. Returns whether it is gone; if not, it is still there.
     */
    suspend fun delete(id: String): Boolean {
        val deleted = removeFromGallery(id) && orNull("delete listing $id") { listings.delete(id) } != null
        if (deleted) refresh()
        return deleted
    }

    /** Listing [id]'s photo and video files, in display order. */
    suspend fun photoFiles(id: String): List<File> = withContext(io) { listings.photoFiles(id) }

    /**
     * Moves listing [id]'s photo or video [file] to position [to] (0 is the cover). Returns the listing's files
     * in their new order, or null if the order couldn't be saved (then it is unchanged).
     */
    suspend fun movePhoto(id: String, file: File, to: Int): List<File>? =
        changePhotos(id, "move ${file.name}") { listings.movePhoto(id, file.name, to) }

    /**
     * Deletes listing [id]'s photo or video [file], from listing.json and the folder. Returns the listing's
     * files left, or null if it couldn't be deleted (then it is still there).
     */
    suspend fun deletePhoto(id: String, file: File): List<File>? =
        changePhotos(id, "delete ${file.name}") { listings.deletePhoto(id, file.name) }

    /** Runs [change] on listing [id]'s photos, one change at a time, so none is lost to another. */
    private suspend fun changePhotos(id: String, what: String, change: () -> Unit): List<File>? {
        val files = photoChanges.withLock {
            try {
                withContext(io) {
                    change()
                    listings.photoFiles(id)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                Log.w(TAG, "Couldn't $what in listing $id", e)
                null
            }
        }
        if (files != null) refresh()
        return files
    }

    /** The editor's title for listing [id]'s photo [name], "Photo 2 of 5"; null if it isn't one of its photos. */
    suspend fun editorTitle(id: String, name: String): String? =
        withContext(io) { listings.get(id)?.photos?.let { editorTitle(it, name) } }

    /** The photo [file], read for the editor; null if it can't be read. */
    suspend fun openPhoto(file: File): EditorPhoto? = withContext(io) {
        try {
            readPhoto(file)
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            Log.w(TAG, "Couldn't open ${file.name}", e)
            null
        }
    }

    /** What [view] shows of the photo [file], read from the file itself; null if it can't be read. */
    suspend fun photoDetail(file: File, view: DetailView): PhotoDetail? = withContext(io) {
        try {
            readDetail(file, view)
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            Log.w(TAG, "Couldn't read ${file.name} closer", e)
            null
        } catch (e: OutOfMemoryError) {
            // Only a sharper look at the photo: she can do without it, but not lose her edit.
            Log.w(TAG, "No memory to read ${file.name} closer", e)
            null
        }
    }

    /**
     * Saves [edit] over listing [id]'s photo [file]. With nothing changed the file is left as it is. Returns
     * whether it is saved; if not, the original is unchanged.
     */
    suspend fun saveEdit(id: String, file: File, edit: CropEdit): Boolean {
        if (!edit.edited) return true
        return changePhotos(id, "save ${file.name}") {
            listings.replacePhoto(id, file.name) { into -> writeEdit(file, edit, into) }
        } != null
    }

    /**
     * Takes one photo with [camera] into listing [id] as its next numbered file. Returns the listing with
     * the photo added, or null if the camera couldn't take it (then nothing is kept).
     */
    suspend fun takePhoto(id: String, camera: ListingCamera): Listing? = capture(id, Shot.Photo) { file -> camera.takePhoto(file) }

    /**
     * Records a video with [camera] into listing [id], from now until [until] returns;
     * [onStarted] says when recording has begun. The file is kept exactly as the camera wrote it, as the
     * listing's next numbered file. Returns the listing with the video added, or null if it couldn't be
     * recorded (then nothing is kept). Cancelled, it stops the camera and keeps nothing.
     */
    suspend fun recordVideo(
        id: String,
        camera: ListingCamera,
        onStarted: () -> Unit = {},
        until: suspend () -> Unit,
    ): Listing? = capture(id, Shot.Video) { file ->
        val recording = camera.startRecording(file)
        onStarted()
        try {
            until()
        } catch (e: CancellationException) {
            withContext(NonCancellable) { runCatching { recording.stop() } }
            throw e
        }
        recording.stop()
    }

    /**
     * Has [shoot] write one [shot] into a new capture file in listing [id], then files it as the listing's
     * next numbered file. Null if anything fails, and then what is left of it goes.
     */
    private suspend fun capture(id: String, shot: Shot, shoot: suspend (File) -> Unit): Listing? {
        var capture: File? = null
        val listing = try {
            val file = withContext(io) { listings.newCapture(id, shot) }.also { capture = it }
            shoot(file)
            withContext(io) {
                when (shot) {
                    Shot.Photo -> listings.addPhoto(id, file)
                    Shot.Video -> listings.addVideo(id, file)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            Log.w(TAG, "Couldn't take a ${shot.name.lowercase()} into listing $id", e)
            null
        } finally {
            // Moved into place once added; otherwise what is left of the shot goes.
            capture?.let { withContext(NonCancellable + io) { it.delete() } }
        }
        if (listing != null) refresh()
        return listing
    }

    /**
     * Reads what Listings shows. One at a time, each with the search as it is when its turn comes, so the
     * last to finish is always for the latest search, however fast she types.
     */
    private suspend fun refresh() = refreshes.withLock {
        val current = search
        val found = withContext(io) { listings.summaries(current) }
        _view.value = listingsView(withSending(found, _sending.value), current)
    }
}
