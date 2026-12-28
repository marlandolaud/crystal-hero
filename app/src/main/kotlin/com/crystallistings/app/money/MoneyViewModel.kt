package com.crystallistings.app.money

import android.content.ContentResolver
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crystallistings.domain.Listing
import com.crystallistings.domain.MadeFrom
import com.crystallistings.domain.MoneyTotals
import com.crystallistings.domain.Purchase
import com.crystallistings.domain.PurchaseForm
import com.crystallistings.domain.PurchaseResult
import com.crystallistings.domain.PurchaseSummary
import com.crystallistings.domain.Purchases
import com.crystallistings.domain.Receipt
import com.crystallistings.domain.ReceiptChange
import com.crystallistings.domain.pieces
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.math.BigDecimal

/** Runs [Purchases] (blocking file work) off the main thread for the Money and Add purchase screens. */
class MoneyViewModel(
    private val purchases: Purchases,
    /** Reads the receipt image she picked, by its content address. */
    private val receiptFrom: (Uri) -> Receipt,
    /** The listings made from each purchase, by purchase id, with the pieces each uses (see Listings.madeFrom). */
    private val madeFrom: () -> Map<String, List<MadeFrom>> = { emptyMap() },
    /** The years she can pick totals for, newest first (see Listings.moneyYears); none shows no totals. */
    private val years: () -> List<Int> = { emptyList() },
    /** The Money screen's totals for a year (see Listings.moneyTotals). */
    private val totals: (year: Int) -> MoneyTotals = { error("No totals") },
    /** Makes a year's report on the phone, returning its CSV and PDF (see YearEndReports.make). */
    private val makeReport: (year: Int) -> List<File> = { error("No reports") },
    /** Queues a year's report to be sent to the share; false if the share isn't set up (see SendReport.send). */
    private val sendReport: (year: Int) -> Boolean = { false },
    /** Queues a purchase to be kept on the share too; false if the share isn't set up (see SendPurchase.send). */
    private val sendPurchase: (id: String) -> Boolean = { false },
    /** The listings made from a purchase, by its id, sold or not. */
    private val listingsFrom: (purchaseId: String) -> List<Listing> = { emptyList() },
    /** Gives the listings made from a purchase its new piece cost (see Listings.changePieceCost). */
    private val changePieceCost: (purchaseId: String, cost: BigDecimal) -> Int = { _, _ -> 0 },
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val _summaries = MutableStateFlow<List<PurchaseSummary>?>(null)

    /** The Money screen's purchases, newest first; null until they have been read. */
    val summaries: StateFlow<List<PurchaseSummary>?> = _summaries

    private val _search = MutableStateFlow("")

    /**
     * What she typed in the search box over the purchases. Kept here, with Money's place in the back stack, so it is
     * still there when she comes back from Edit or Add purchase.
     */
    val search: StateFlow<String> = _search

    /** She typed [text] in the search box, or cleared it. */
    fun search(text: String) {
        _search.value = text
    }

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

    private val _report = MutableStateFlow<ReportState>(ReportState.None)

    /** How the year-end report she asked for last is coming along. */
    val report: StateFlow<ReportState> = _report

    /**
     * Makes [year]'s year-end report on the phone and queues it to be sent to the share. Returns its CSV and PDF, to
     * be shared; null if it couldn't be made, when [report] says why.
     */
    suspend fun yearEndReport(year: Int): List<File>? {
        _report.value = ReportState.Making
        val files = try {
            withContext(io) { makeReport(year) }
        } catch (e: IOException) {
            _report.value = ReportState.Done("Couldn't make the report: ${e.message ?: "the phone's storage failed"}")
            return null
        }
        val queued = withContext(io) { sendReport(year) }
        _report.value = ReportState.Done(
            if (queued) {
                "Saved on the phone. A copy goes to the share, in Reports/$year."
            } else {
                "Saved on the phone. Set up the share in Settings to keep a copy there."
            },
        )
        return files
    }

    /**
     * Logs a purchase from [form], with the receipt at [receipt] if she picked one, and queues it to be kept on the
     * share. Returns what happened; null if the receipt couldn't be read, when nothing is saved.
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
        if (result is PurchaseResult.Saved) {
            withContext(io) { sendPurchase(result.purchase.id) }
            refresh()
        }
        return result
    }

    /**
     * Purchase [id] to edit, with how many listings are made from it, how many of those sold and how many pieces they
     * use, and its receipt; null if it's gone.
     */
    suspend fun editing(id: String): PurchaseEditing? = withContext(io) {
        purchases.get(id)?.let { purchase ->
            val made = listingsFrom(id)
            // A receipt it names that isn't on the phone is still one: just a file that isn't there, which can't be shown.
            val receipt = purchases.receiptFile(purchase) ?: purchase.receipt?.let(::File)
            PurchaseEditing(purchase, linked = made.size, sold = made.count { it.sale != null }, receipt, madeFrom()[id].orEmpty().pieces)
        }
    }

    /**
     * Changes purchase [id] to what [form] holds, its receipt replaced by the one at [picked], or taken away if
     * [removed]. Once saved it is queued for the share again, its listings get its new piece cost, and Money is read
     * again. Returns what happened; null if the receipt couldn't be read, when nothing is saved.
     */
    suspend fun update(id: String, form: PurchaseForm, picked: Uri?, removed: Boolean): PurchaseResult? {
        val result = try {
            withContext(io) {
                val receipt = when {
                    picked != null -> ReceiptChange.Replace(receiptFrom(picked))
                    removed -> ReceiptChange.Remove
                    else -> ReceiptChange.Keep
                }
                purchases.update(id, form, receipt, madeFrom()[id].orEmpty())
            }
        } catch (e: IOException) {
            null
        } catch (e: SecurityException) {
            null
        }
        if (result is PurchaseResult.Saved) {
            withContext(io) {
                sendPurchase(id)
                changePieceCost(id, result.purchase.costPerPiece)
            }
            refresh()
            // A sold listing's new cost changes the profit.
            _year.value?.let { shown -> pickYear(shown.year) }
        }
        return result
    }

    private suspend fun refresh() {
        _summaries.value = withContext(io) { purchases.summaries(madeFrom()) }
    }
}

/** Where the year-end report she asked for is: not asked for, being made, or made (or not), as [Done.message] says. */
sealed interface ReportState {
    data object None : ReportState
    data object Making : ReportState
    data class Done(val message: String) : ReportState
}

/**
 * A saved [purchase] opened to edit, with the [linked] listings made from it, [sold] of them sold, its [receipt], and
 * how many [pieces] of it those listings use.
 */
data class PurchaseEditing(
    val purchase: Purchase,
    val linked: Int,
    val sold: Int,
    val receipt: File? = null,
    val pieces: Int = linked,
)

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
