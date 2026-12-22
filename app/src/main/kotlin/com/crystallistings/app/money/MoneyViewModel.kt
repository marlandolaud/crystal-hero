package com.crystallistings.app.money

import android.content.ContentResolver
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crystallistings.domain.MoneyTotals
import com.crystallistings.domain.PurchaseForm
import com.crystallistings.domain.PurchaseResult
import com.crystallistings.domain.PurchaseSummary
import com.crystallistings.domain.Purchases
import com.crystallistings.domain.Receipt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** Runs [Purchases] (blocking file work) off the main thread for the Money and Add purchase screens. */
class MoneyViewModel(
    private val purchases: Purchases,
    /** Reads the receipt image she picked, by its content address. */
    private val receiptFrom: (Uri) -> Receipt,
    /** The titles of the listings made from each purchase, by purchase id (see Listings.madeFrom). */
    private val madeFrom: () -> Map<String, List<String>> = { emptyMap() },
    /** The years she can pick totals for, newest first (see Listings.moneyYears); none shows no totals. */
    private val years: () -> List<Int> = { emptyList() },
    /** The Money screen's totals for a year (see Listings.moneyTotals). */
    private val totals: (year: Int) -> MoneyTotals = { error("No totals") },
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val _summaries = MutableStateFlow<List<PurchaseSummary>?>(null)

    /** The Money screen's purchases, newest first; null until they have been read. */
    val summaries: StateFlow<List<PurchaseSummary>?> = _summaries

    private val _year = MutableStateFlow<MoneyYear?>(null)

    /** The totals for the year she picked (the newest, to start with); null until read, or with no years. */
    val year: StateFlow<MoneyYear?> = _year

    init {
        viewModelScope.launch {
            refresh()
            _year.value = withContext(io) { years().firstOrNull()?.let { yearOf(it) } }
        }
    }

    /** The year she picked last, still being read; a later pick stops it, so its totals never come in after. */
    private var picking: Job? = null

    /** Shows the totals for [year]. */
    fun pickYear(year: Int) {
        picking?.cancel()
        picking = viewModelScope.launch { _year.value = withContext(io) { yearOf(year) } }
    }

    private fun yearOf(year: Int) = MoneyYear(year, years(), totals(year))

    /**
     * Logs a purchase from [form], with the receipt at [receipt] if she picked one. Returns what happened; null if
     * the receipt couldn't be read, when nothing is saved.
     */
    suspend fun add(form: PurchaseForm, receipt: Uri?): PurchaseResult? {
        val result = try {
            withContext(io) { purchases.add(form, receipt?.let(receiptFrom)) }
        } catch (e: IOException) {
            null
        } catch (e: SecurityException) {
            // Android took back the permission to read it, e.g. once the app was restored after being closed.
            null
        }
        if (result is PurchaseResult.Saved) refresh()
        return result
    }

    private suspend fun refresh() {
        _summaries.value = withContext(io) { purchases.summaries(madeFrom()) }
    }
}

/** The Money screen's totals for the [year] she picked, from the [years] she can pick. */
data class MoneyYear(val year: Int, val years: List<Int>, val totals: MoneyTotals)

/** The image at [uri] as a receipt: its bytes, unchanged, named by its type (receipt.png, receipt.jpg). */
fun receiptFrom(resolver: ContentResolver, uri: Uri): Receipt {
    val extension = resolver.getType(uri)?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
        ?: uri.lastPathSegment?.substringAfterLast('.', "")?.takeIf { it.isNotEmpty() && it.length <= 4 }
        ?: "jpg"
    return Receipt(extension.lowercase()) { into ->
        val input = resolver.openInputStream(uri) ?: throw IOException("Couldn't open $uri")
        input.use { from -> into.outputStream().use { from.copyTo(it) } }
    }
}
