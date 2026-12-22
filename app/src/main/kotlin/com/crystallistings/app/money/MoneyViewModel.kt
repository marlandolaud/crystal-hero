package com.crystallistings.app.money

import android.content.ContentResolver
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crystallistings.domain.PurchaseForm
import com.crystallistings.domain.PurchaseResult
import com.crystallistings.domain.PurchaseSummary
import com.crystallistings.domain.Purchases
import com.crystallistings.domain.Receipt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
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
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val _summaries = MutableStateFlow<List<PurchaseSummary>?>(null)

    /** The Money screen's purchases, newest first; null until they have been read. */
    val summaries: StateFlow<List<PurchaseSummary>?> = _summaries

    init {
        viewModelScope.launch { refresh() }
    }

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
