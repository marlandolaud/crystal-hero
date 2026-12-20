package com.crystallistings.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crystallistings.domain.FormErrors
import com.crystallistings.domain.Listing
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.Listings
import com.crystallistings.domain.ListingsView
import com.crystallistings.domain.SaveResult
import com.crystallistings.domain.listingsView
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

    /** Saves a new listing ([id] null) or changes one; returns why it can't be saved, or null once saved. */
    suspend fun save(id: String?, form: ListingForm): FormErrors? {
        val result = withContext(io) { if (id == null) listings.create(form) else listings.update(id, form) }
        if (result is SaveResult.Invalid) return result.errors
        refresh()
        return null
    }

    private suspend fun refresh() {
        _view.value = listingsView(withContext(io) { listings.summaries() })
    }
}
