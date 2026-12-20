package com.crystallistings.app

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crystallistings.app.camera.ListingCamera
import com.crystallistings.domain.Listing
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.Listings
import com.crystallistings.domain.ListingsView
import com.crystallistings.domain.SaveResult
import com.crystallistings.domain.Shot
import com.crystallistings.domain.listingsView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val TAG = "ListingsViewModel"

/** Runs [Listings] (blocking file and database work) off the main thread for the screens. */
class ListingsViewModel(
    private val listings: Listings,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val _view = MutableStateFlow<ListingsView?>(null)

    /** What the Listings screen shows; null until the index has been read. */
    val view: StateFlow<ListingsView?> = _view

    init {
        viewModelScope.launch {
            withContext(io) { listings.rebuildIndexIfEmpty() }
            refresh()
        }
    }

    suspend fun load(id: String): Listing? = withContext(io) { listings.get(id) }

    /** Saves a new listing ([id] null) or changes one. */
    suspend fun save(id: String?, form: ListingForm): SaveResult {
        val result = withContext(io) { if (id == null) listings.create(form) else listings.update(id, form) }
        if (result is SaveResult.Saved) refresh()
        return result
    }

    /** Listing [id]'s photo and video files, in display order. */
    suspend fun photoFiles(id: String): List<File> = withContext(io) { listings.photoFiles(id) }

    /**
     * Takes one photo with [camera] into listing [id] as its next numbered file. Returns the listing with
     * the photo added, or null if the camera couldn't take it (then nothing is kept).
     */
    suspend fun takePhoto(id: String, camera: ListingCamera): Listing? = capture(id, Shot.Photo) { file -> camera.takePhoto(file) }

    /**
     * Records a video with [camera] into listing [id], with sound if [audio], from now until [until] returns;
     * [onStarted] says when recording has begun. The file is kept exactly as the camera wrote it, as the
     * listing's next numbered file. Returns the listing with the video added, or null if it couldn't be
     * recorded (then nothing is kept). Cancelled, it stops the camera and keeps nothing.
     */
    suspend fun recordVideo(
        id: String,
        camera: ListingCamera,
        audio: Boolean,
        onStarted: () -> Unit = {},
        until: suspend () -> Unit,
    ): Listing? = capture(id, Shot.Video) { file ->
        val recording = camera.startRecording(file, audio)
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

    private suspend fun refresh() {
        _view.value = listingsView(withContext(io) { listings.summaries() })
    }
}
