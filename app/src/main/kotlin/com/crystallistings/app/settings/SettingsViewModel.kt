package com.crystallistings.app.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crystallistings.app.gallery.GalleryFolder
import com.crystallistings.domain.ConnectionResult
import com.crystallistings.domain.RebuildResult
import com.crystallistings.domain.SambaSettings
import com.crystallistings.domain.SambaShare
import com.crystallistings.domain.checkConnection
import com.crystallistings.domain.rateText
import com.crystallistings.domain.rebuildMessage
import com.crystallistings.domain.parseSalesTaxRate
import com.crystallistings.domain.whyNoRebuild
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where Test connection is: still trying, or what it found. */
sealed interface ConnectionStatus {
    data object Testing : ConnectionStatus
    data class Tested(val result: ConnectionResult) : ConnectionStatus
}

/** Where Rebuild from share is: bringing listings back ([done] of the share's [total] folders), or finished. */
sealed interface RebuildStatus {
    /** A [total] of 0 means the share's folders are still being looked through. */
    data class Rebuilding(val done: Int, val total: Int) : RebuildStatus

    /** Finished with [message] to show; [failed] if nothing could be done (try again). */
    data class Finished(val message: String, val failed: Boolean) : RebuildStatus
}

/**
 * The gallery folder as Settings shows it: its [label], whether she [picked] it, its [document] for the folder picker
 * to open at, and why the last one she picked was [refused], if it was.
 */
data class GalleryFolderStatus(val label: String, val picked: Boolean, val document: Uri, val refused: String? = null)

/** The Settings screen: saves each change as she makes it, and tries the share (off the main thread) on request. */
class SettingsViewModel(
    private val store: SettingsStore,
    private val share: SambaShare,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /**
     * Brings the listings on the share back to the phone, telling the callback how far it has got (blocks); null
     * if the share isn't set up.
     */
    private val rebuildFromShare: (onProgress: (done: Int, total: Int) -> Unit) -> RebuildResult? = { null },
    /** Hears that Rebuild from share has finished, so the listings can be shown again. */
    private val onRebuilt: () -> Unit = {},
    /** Where new gallery copies go; none, and there is no Gallery folder to show. */
    private val folder: GalleryFolder? = null,
) : ViewModel() {
    private val _samba = MutableStateFlow(store.samba)
    val samba: StateFlow<SambaSettings> = _samba

    private val _removeAfterUpload = MutableStateFlow(store.removeAfterUpload)
    val removeAfterUpload: StateFlow<Boolean> = _removeAfterUpload

    private val _homeWifiOnly = MutableStateFlow(store.homeWifiOnly)
    val homeWifiOnly: StateFlow<Boolean> = _homeWifiOnly

    private val _salesTaxRate = MutableStateFlow(store.salesTaxRate?.let(::rateText).orEmpty())

    /** Her sales tax rate as typed, whether or not it is one that can be kept; blank for none. */
    val salesTaxRate: StateFlow<String> = _salesTaxRate

    private val _galleryFolder = MutableStateFlow(folderStatus())

    /** The gallery folder, and why the last one she picked was refused. */
    val galleryFolder: StateFlow<GalleryFolderStatus?> = _galleryFolder

    private fun folderStatus(refused: String? = null) =
        folder?.let { GalleryFolderStatus(it.label, it.picked, it.document, refused) }

    /** Null until she tests, and again once she changes a setting. */
    private val _status = MutableStateFlow<ConnectionStatus?>(null)
    val status: StateFlow<ConnectionStatus?> = _status

    /** The Test connection under way, if any. */
    private var running: Job? = null

    fun changeSamba(settings: SambaSettings) {
        _samba.value = settings
        store.samba = settings
        // What was found was for the old settings: drop it, and any test still running for them.
        running?.cancel()
        _status.value = null
    }

    fun changeRemoveAfterUpload(on: Boolean) {
        _removeAfterUpload.value = on
        store.removeAfterUpload = on
    }

    fun changeHomeWifiOnly(on: Boolean) {
        _homeWifiOnly.value = on
        store.homeWifiOnly = on
    }

    /** Keeps the rate she [typed], or forgets it once cleared. One that isn't valid leaves the last valid one kept. */
    fun changeSalesTaxRate(typed: String) {
        _salesTaxRate.value = typed
        val rate = parseSalesTaxRate(typed)
        if (rate != null || typed.isBlank()) store.salesTaxRate = rate
    }

    /** Puts new gallery copies in the folder she picked, [tree], unless it can't be used; null if she picked none. */
    fun pickGalleryFolder(tree: Uri?) {
        if (tree != null) _galleryFolder.value = folderStatus(refused = folder?.pick(tree))
    }

    /** Puts new gallery copies in Pictures again. */
    fun usePictures() {
        folder?.usePictures()
        _galleryFolder.value = folderStatus()
    }

    fun testConnection() {
        if (_status.value == ConnectionStatus.Testing) return
        val settings = _samba.value
        _status.value = ConnectionStatus.Testing
        running = viewModelScope.launch {
            _status.value = ConnectionStatus.Tested(withContext(io) { checkConnection(settings, share) })
        }
    }

    private val _rebuild = MutableStateFlow<RebuildStatus?>(null)

    /** Where Rebuild from share is; null until she taps it. */
    val rebuild: StateFlow<RebuildStatus?> = _rebuild

    /**
     * Brings the listings on the share back to the phone, off the main thread, unless already doing so; then lets
     * the listings be shown again, whether it worked or not.
     */
    fun rebuildFromShare() {
        if (_rebuild.value is RebuildStatus.Rebuilding) return
        _rebuild.value = RebuildStatus.Rebuilding(0, 0)
        viewModelScope.launch {
            _rebuild.value = try {
                val result = withContext(io) {
                    rebuildFromShare { done, total -> _rebuild.value = RebuildStatus.Rebuilding(done, total) }
                }
                if (result == null) {
                    RebuildStatus.Finished("Enter the server and share first", failed = true)
                } else {
                    RebuildStatus.Finished(rebuildMessage(result), failed = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                RebuildStatus.Finished(whyNoRebuild(e), failed = true)
            } finally {
                onRebuilt()
            }
        }
    }
}
