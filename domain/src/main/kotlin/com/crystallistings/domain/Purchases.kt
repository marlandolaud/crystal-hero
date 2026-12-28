package com.crystallistings.domain

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.FileNotFoundException
import java.math.BigDecimal
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID

internal const val PURCHASE_JSON = "purchase.json"

/**
 * Kept in a purchase's folder from when its receipt is replaced until it has gone to the share, so that one by the
 * same name already there isn't taken for it.
 */
private const val RECEIPT_REPLACED = ".receipt-replaced"

/** The folder on the share that holds a folder for each purchase. */
internal const val PURCHASES = "Purchases"

/** A receipt image to keep with a purchase: [write] writes it into the file it is given, named receipt.[extension]. */
class Receipt(val extension: String, val write: (File) -> Unit)

/** What an edit does to a purchase's receipt: keeps it, takes it away, or puts a new one in its place. */
sealed interface ReceiptChange {
    data object Keep : ReceiptChange
    data object Remove : ReceiptChange
    data class Replace(val receipt: Receipt) : ReceiptChange
}

/** What came of logging a purchase: saved, or refused with why per field. */
sealed interface PurchaseResult {
    data class Saved(val purchase: Purchase) : PurchaseResult
    data class Invalid(val errors: PurchaseErrors) : PurchaseResult
}

/**
 * One row of the Money screen's Bulk purchases list, with the titles of the listings made from it ([madeFrom]),
 * her [notes] (empty if she wrote none), and who she bought it from ([supplier], as [meta] starts with it).
 */
data class PurchaseSummary(
    val id: String,
    val title: String,
    val meta: String,
    val total: String,
    val madeFrom: List<String> = emptyList(),
    val notes: String = "",
    val supplier: String = "",
    /** [madeFrom] as Money shows it: each title, with how many pieces it uses when more than one. */
    val listed: List<String> = madeFrom,
) {
    /** The words search looks in, worked out once: those of its title, supplier, notes and [madeFrom]. */
    internal val searchedWords: List<String> by lazy {
        (listOf(title, supplier, notes) + madeFrom).flatMap(::searchWords)
    }
}

/**
 * One purchase the listing screen can use: its [title], its [label] in the From bulk purchase dropdown, what one piece
 * costs, and how many pieces are [available] to the open listing.
 */
data class PurchaseChoice(val id: String, val title: String, val label: String, val pieceCost: BigDecimal, val available: Int)

private val shortDate = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
private val shortDateWithYear = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)

/**
 * Bulk purchases on the phone. Each is a folder under [root] (<root>/<date>_<name>_<id>/purchase.json, beside
 * its receipt), the same folder that goes to the share.
 */
class Purchases(
    private val root: File,
    private val clock: Clock,
    private val newId: () -> String = ::shortId,
) {
    /** Logs a purchase from [form], with its [receipt] if she added one. Writes nothing if the form fails its checks. */
    fun add(form: PurchaseForm, receipt: Receipt? = null): PurchaseResult {
        val (checked, errors) = checkPurchase(form)
        if (checked == null) return PurchaseResult.Invalid(errors)
        val purchase = Purchase(
            id = unusedId(),
            name = checked.name,
            date = checked.date,
            supplier = checked.supplier,
            itemCost = checked.itemCost,
            shipping = checked.shipping,
            duties = checked.duties,
            salesTax = checked.salesTax,
            pieces = checked.pieces,
            notes = checked.notes,
            costPerPieceOverride = checked.costPerPieceOverride,
            receipt = receipt?.let { "receipt.${it.extension}" },
            createdAt = clock.instant().truncatedTo(ChronoUnit.SECONDS),
        )
        val folder = File(root, folderName(purchase.date, purchase.name.ifEmpty { purchase.supplier.label }, purchase.id))
        // Made under a hidden name and moved into place once whole, so a receipt that can't be copied leaves nothing.
        val coming = File(root, ".adding-${folder.name}")
        coming.mkdirs()
        try {
            if (receipt != null) receipt.write(File(coming, checkNotNull(purchase.receipt)))
            File(coming, PURCHASE_JSON).writeText(PurchaseJson.encode(purchase))
            Files.move(coming.toPath(), folder.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } finally {
            coming.deleteRecursively()
        }
        return PurchaseResult.Saved(purchase)
    }

    /**
     * Changes purchase [id] to what [form] holds, and its receipt as [receipt] says (an old receipt no longer kept is
     * deleted). It keeps its id, when she logged it, and its folder, named as when it was first saved (ADR 0001).
     * Writes nothing if the form fails its checks, or leaves it fewer pieces than the listings [madeFrom] it use,
     * or if a new receipt can't be copied.
     */
    fun update(id: String, form: PurchaseForm, receipt: ReceiptChange = ReceiptChange.Keep, madeFrom: List<MadeFrom> = emptyList()): PurchaseResult {
        val (checked, errors) = checkPurchase(form)
        if (checked == null) return PurchaseResult.Invalid(errors)
        val used = madeFrom.pieces
        if (checked.pieces < used) {
            return PurchaseResult.Invalid(PurchaseErrors(pieces = "${piecesUsed(madeFrom.size, used)}, so it needs at least $used pieces"))
        }
        val folder = folderOf(id)
        val before = checkNotNull(readPurchase(folder))
        val purchase = before.copy(
            name = checked.name,
            date = checked.date,
            supplier = checked.supplier,
            itemCost = checked.itemCost,
            shipping = checked.shipping,
            duties = checked.duties,
            salesTax = checked.salesTax,
            pieces = checked.pieces,
            notes = checked.notes,
            costPerPieceOverride = checked.costPerPieceOverride,
            receipt = when (receipt) {
                ReceiptChange.Keep -> before.receipt
                ReceiptChange.Remove -> null
                is ReceiptChange.Replace -> "receipt.${receipt.receipt.extension}"
            },
        )
        if (receipt is ReceiptChange.Replace) {
            // Copied beside the old one under a hidden name, so one that can't be copied changes nothing.
            val name = checkNotNull(purchase.receipt)
            val coming = File(folder, ".coming-$name")
            try {
                receipt.receipt.write(coming)
                // Marks it to go to the share whole, even if one by the same name and size is there.
                File(folder, RECEIPT_REPLACED).writeText(UUID.randomUUID().toString())
                Files.move(
                    coming.toPath(),
                    File(folder, name).toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } finally {
                coming.delete()
            }
        }
        writeJson(folder, purchase)
        before.receipt?.takeIf { it != purchase.receipt }?.let { File(folder, it).delete() }
        return PurchaseResult.Saved(purchase)
    }

    /** Writes [purchase]'s purchase.json in [folder] whole, or not at all. */
    private fun writeJson(folder: File, purchase: Purchase) {
        val temp = File(folder, ".$PURCHASE_JSON.tmp")
        temp.writeText(PurchaseJson.encode(purchase))
        Files.move(temp.toPath(), File(folder, PURCHASE_JSON).toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    /** Purchase [id]'s folder; throws if it isn't on the phone. */
    private fun folderOf(id: String): File =
        purchaseFolders().firstOrNull { idOfFolder(it.name) == id && readPurchase(it) != null }
            ?: throw FileNotFoundException("No purchase $id on the phone")

    /** Every purchase on the phone, newest first: by the day bought, then by when she logged it. */
    fun all(): List<Purchase> =
        purchaseFolders().mapNotNull(::readPurchase)
            .sortedWith(compareByDescending<Purchase> { it.date }.thenByDescending { it.createdAt })

    /** [purchase]'s receipt image in its folder; null if it has none, or it isn't on the phone. */
    fun receiptFile(purchase: Purchase): File? {
        val name = purchase.receipt ?: return null
        val folder = purchaseFolders().firstOrNull { idOfFolder(it.name) == purchase.id } ?: return null
        return File(folder, name).takeIf { it.isFile }
    }

    /**
     * Sends purchase [id]'s folder to Purchases/ on [remote]: its receipt (kept if already there whole, unless it was
     * replaced since it last went), then purchase.json last, so a folder without one never finished sending. Throws if
     * anything fails.
     */
    fun send(id: String, remote: RemoteFiles) {
        val folder = folderOf(id)
        val path = "$PURCHASES/${folder.name}"
        remote.makeFolders(path)
        val json = File(folder, PURCHASE_JSON)
        val replaced = File(folder, RECEIPT_REPLACED)
        // Read now: a receipt replaced again while this one goes must still go next time.
        val replacedAs = replaced.takeIf { it.isFile }?.readText()
        folder.listFiles().orEmpty().filter { it.isFile && it != json && !it.name.startsWith(".") }.forEach { file ->
            val to = "$path/${file.name}"
            if (replacedAs != null || remote.size(to) != file.length()) remote.put(to, file.length()) { file.inputStream() }
        }
        remote.put("$path/$PURCHASE_JSON", json.length()) { json.inputStream() }
        if (replacedAs != null && replaced.isFile && replaced.readText() == replacedAs) replaced.delete()
    }

    /**
     * Puts [purchase], brought back from the share, on the phone in a folder named [name], with its receipt written
     * by [fetch] (which may leave it out). Nothing of it is kept if [fetch] fails.
     */
    fun restore(name: String, purchase: Purchase, fetch: (file: String, into: File) -> Unit) {
        val folder = File(root, name)
        // Made under a hidden name and moved into place once whole, as one she adds is.
        val coming = File(root, ".restoring-$name")
        coming.deleteRecursively()
        coming.mkdirs()
        try {
            purchase.receipt?.let { fetch(it, File(coming, it)) }
            File(coming, PURCHASE_JSON).writeText(PurchaseJson.encode(purchase))
            Files.move(coming.toPath(), folder.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } finally {
            coming.deleteRecursively()
        }
    }

    /** The purchase with this [id]; null if it isn't on the phone. */
    fun get(id: String): Purchase? = all().firstOrNull { it.id == id }

    /**
     * The Money screen's list of purchases, newest first, each with the listings made from it:
     * [madeFrom], by purchase id (see [Listings.madeFrom]). Each of those takes the pieces it uses.
     */
    fun summaries(madeFrom: Map<String, List<MadeFrom>> = emptyMap()): List<PurchaseSummary> =
        all().map { purchase ->
            val made = madeFrom[purchase.id].orEmpty()
            PurchaseSummary(
                id = purchase.id,
                title = purchase.title,
                meta = "${purchase.supplier.label} · ${dateOf(purchase)} · ${dollars(purchase.costPerPiece)} each · " +
                    "${piecesLeft(purchase, made)} left",
                total = dollars(purchase.total),
                madeFrom = made.map { it.title },
                listed = made.map { it.label },
                notes = purchase.notes,
                supplier = purchase.supplier.label,
            )
        }

    /**
     * The listing screen's From bulk purchase choices, newest first, counting [madeFrom] as [summaries] does. The
     * pieces [openListing] uses as saved are still its to use, so they count as left here. A purchase with none left
     * isn't offered.
     */
    fun choices(madeFrom: Map<String, List<MadeFrom>> = emptyMap(), openListing: List<UsedPurchase> = emptyList()): List<PurchaseChoice> =
        all().mapNotNull { purchase ->
            val its = openListing.firstOrNull { it.id == purchase.id }?.quantity ?: 0
            val left = piecesLeft(purchase, madeFrom[purchase.id].orEmpty()) + its
            if (left == 0) return@mapNotNull null
            PurchaseChoice(
                id = purchase.id,
                title = purchase.title,
                label = "${purchase.title} · ${purchase.supplier.label} · ${dateOf(purchase)} ($left left)",
                pieceCost = purchase.costPerPiece,
                available = left,
            )
        }

    /** "Nov 28", with the year for one bought in another year. */
    private fun dateOf(purchase: Purchase): String =
        (if (purchase.date.year == LocalDate.now(clock).year) shortDate else shortDateWithYear).format(purchase.date)

    /** Its pieces not yet used in a listing; never below none, even if she linked more than it had. */
    private fun piecesLeft(purchase: Purchase, made: List<MadeFrom>): Int = (purchase.pieces - made.pieces).coerceAtLeast(0)

    private fun readPurchase(folder: File): Purchase? =
        runCatching { PurchaseJson.decode(File(folder, PURCHASE_JSON).readText()) }.getOrNull()

    private fun unusedId(): String {
        val taken = purchaseFolders().map { idOfFolder(it.name) }.toSet()
        return generateSequence(newId).first { it !in taken }
    }

    private fun purchaseFolders(): List<File> =
        root.listFiles().orEmpty().filter { it.isDirectory && !it.name.startsWith(".") }
}

/** purchase.json: the purchase's record, kept in its folder beside the receipt. */
@OptIn(ExperimentalSerializationApi::class)
internal object PurchaseJson {
    private val json = Json { prettyPrint = true }

    // Written as typed (35.50, not 35.5): it is money, so never round-tripped through a double.
    private fun money(amount: BigDecimal) = JsonUnquotedLiteral(amount.toPlainString())

    fun encode(purchase: Purchase): String = json.encodeToString(
        JsonObject.serializer(),
        buildJsonObject {
            put("id", JsonPrimitive(purchase.id))
            put("name", JsonPrimitive(purchase.name))
            put("date", JsonPrimitive(purchase.date.toString()))
            put("supplier", JsonPrimitive(purchase.supplier.json))
            put("itemCost", money(purchase.itemCost))
            put("shipping", money(purchase.shipping))
            put("duties", money(purchase.duties))
            put("salesTax", money(purchase.salesTax))
            put("pieces", JsonPrimitive(purchase.pieces))
            put("notes", JsonPrimitive(purchase.notes))
            put("costPerPieceOverride", purchase.costPerPieceOverride?.let(::money) ?: JsonNull)
            put("receipt", purchase.receipt?.let(::JsonPrimitive) ?: JsonNull)
            put("createdAt", JsonPrimitive(purchase.createdAt.toString()))
        },
    )

    fun decode(text: String): Purchase {
        val obj = json.parseToJsonElement(text).jsonObject
        fun string(key: String) = obj.getValue(key).jsonPrimitive.content
        fun optional(key: String) = obj[key]?.takeIf { it != JsonNull }?.jsonPrimitive?.content
        return Purchase(
            id = string("id"),
            name = string("name"),
            date = LocalDate.parse(string("date")),
            supplier = Supplier.fromJson(string("supplier")),
            itemCost = string("itemCost").toBigDecimal(),
            shipping = string("shipping").toBigDecimal(),
            duties = string("duties").toBigDecimal(),
            salesTax = string("salesTax").toBigDecimal(),
            pieces = string("pieces").toInt(),
            notes = string("notes"),
            costPerPieceOverride = optional("costPerPieceOverride")?.toBigDecimal(),
            receipt = optional("receipt"),
            createdAt = Instant.parse(string("createdAt")),
        )
    }
}
