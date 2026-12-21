package com.crystallistings.app.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crystallistings.domain.ConnectionResult
import com.crystallistings.domain.SambaSettings
import com.crystallistings.domain.SambaShare
import com.crystallistings.domain.checkConnection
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

/** The Settings screen: saves each change as she makes it, and tries the share (off the main thread) on request. */
class SettingsViewModel(
    private val store: SettingsStore,
    private val share: SambaShare,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val _samba = MutableStateFlow(store.samba)
    val samba: StateFlow<SambaSettings> = _samba

    private val _removeAfterUpload = MutableStateFlow(store.removeAfterUpload)
    val removeAfterUpload: StateFlow<Boolean> = _removeAfterUpload

    private val _homeWifiOnly = MutableStateFlow(store.homeWifiOnly)
    val homeWifiOnly: StateFlow<Boolean> = _homeWifiOnly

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

    fun testConnection() {
        if (_status.value == ConnectionStatus.Testing) return
        val settings = _samba.value
        _status.value = ConnectionStatus.Testing
        running = viewModelScope.launch {
            _status.value = ConnectionStatus.Tested(withContext(io) { checkConnection(settings, share) })
        }
    }
}
