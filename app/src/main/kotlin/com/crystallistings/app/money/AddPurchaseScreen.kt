package com.crystallistings.app.money

import android.net.Uri
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.crystallistings.app.PictureViewer
import com.crystallistings.domain.PurchaseErrors
import com.crystallistings.domain.PurchaseForm
import com.crystallistings.domain.SALES_TAX_RATE_REFUSED
import com.crystallistings.domain.Supplier
import com.crystallistings.domain.purchaseFigures
import com.crystallistings.domain.rateText
import com.crystallistings.domain.salesTaxFor
import com.crystallistings.domain.parseSalesTaxRate
import java.math.BigDecimal

/** Keeps what she typed across a rotation, each field under its own name. */
private val FormSaver = mapSaver(
    save = {
        mapOf(
            "name" to it.name, "date" to it.date, "supplier" to it.supplier.json, "itemCost" to it.itemCost,
            "shipping" to it.shipping, "duties" to it.duties, "salesTax" to it.salesTax, "pieces" to it.pieces,
            "notes" to it.notes, "costPerPiece" to it.costPerPiece,
        )
    },
    restore = {
        fun text(key: String) = it[key] as String
        PurchaseForm(
            name = text("name"),
            date = text("date"),
            supplier = Supplier.fromJson(text("supplier")),
            itemCost = text("itemCost"),
            shipping = text("shipping"),
            duties = text("duties"),
            salesTax = text("salesTax"),
            pieces = text("pieces"),
            notes = text("notes"),
            costPerPiece = text("costPerPiece"),
        )
    },
)

/**
 * Add purchase, or Edit purchase ([title]): one bulk purchase, starting from [initial] (today, from Alibaba, for a new
 * one). Shows the total and cost per piece as she types, and [errors] once a save was refused. Shows its [receipt] (a
 * file or content URI, or null for none) as a thumbnail, picked with [onPickReceipt] (or taken away with
 * [onRemoveReceipt], where she can).
 */
@Composable
fun AddPurchaseScreen(
    initial: PurchaseForm,
    errors: PurchaseErrors,
    receipt: Uri?,
    onPickReceipt: () -> Unit,
    onSave: (PurchaseForm) -> Unit,
    onBack: () -> Unit,
    /** Why the last save didn't happen, other than the form (the receipt couldn't be read). */
    problem: String? = null,
    /** What Back goes back to, for those who hear the screen read out. */
    back: String = "Back to money",
    title: String = "Add purchase",
    /** Said under Pieces while it has no error: how many listings are made from the purchase. */
    piecesHint: String? = null,
    /** Said above Save for what she has typed so far, e.g. which listings saving changes; null for nothing. */
    notice: (PurchaseForm) -> String? = { null },
    /** Takes the receipt away; null where she can't (Add purchase). */
    onRemoveReceipt: (() -> Unit)? = null,
    /** Her sales tax rate in percent, which the button by Sales tax fills the tax in from; null until she sets one. */
    salesTaxRate: BigDecimal? = null,
    /** Keeps the rate she set from the form. */
    onSaveSalesTaxRate: (BigDecimal) -> Unit = {},
) {
    var form by rememberSaveable(stateSaver = FormSaver) { mutableStateOf(initial) }
    // Open over the form, so closing it returns to the form as she left it.
    var viewingReceipt by rememberSaveable { mutableStateOf(false) }
    var settingRate by rememberSaveable { mutableStateOf(false) }
    val figures = purchaseFigures(form)
    Box {
        Scaffold(
            // Under the open receipt, out of reach of TalkBack.
            modifier = if (viewingReceipt) Modifier.clearAndSetSemantics {} else Modifier,
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                Column(Modifier.padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 24.dp).imePadding()) {
                    notice(form)?.let {
                        Text(it, Modifier.padding(bottom = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                    problem?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                    Button(
                        onClick = { onSave(form) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) {
                        Text("Save", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            },
        ) { padding ->
            Column(
                Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(
                    Modifier.padding(start = 12.dp, top = 20.dp, end = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = back)
                    }
                    Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                }
                Column(
                    Modifier.padding(start = 20.dp, top = 4.dp, end = 20.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Field("Name", form.name, capitalize = true) { form = form.copy(name = it) }
                    Field("Date bought", form.date, error = errors.date) { form = form.copy(date = it) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Supplier.entries.forEach { supplier ->
                            FilterChip(
                                selected = form.supplier == supplier,
                                onClick = { form = form.copy(supplier = supplier) },
                                label = { Text(supplier.label) },
                            )
                        }
                    }
                    Money("Item cost", form.itemCost, errors.itemCost) { form = form.copy(itemCost = it) }
                    Money("Shipping", form.shipping, errors.shipping) { form = form.copy(shipping = it) }
                    Money("Import duties or customs fees", form.duties, errors.duties) { form = form.copy(duties = it) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Money("Sales tax", form.salesTax, errors.salesTax, modifier = Modifier.weight(1f)) {
                            form = form.copy(salesTax = it)
                        }
                        SalesTaxButton(
                            rate = salesTaxRate,
                            tax = salesTaxRate?.let { salesTaxFor(form, it) },
                            onFill = { form = form.copy(salesTax = it) },
                            onSetRate = { settingRate = true },
                        )
                    }
                    Field("Pieces", form.pieces, KeyboardType.Number, errors.pieces, hint = piecesHint) { form = form.copy(pieces = it) }
                    figures.total?.let { total ->
                        Text(
                            listOfNotNull("Total $total", figures.evenSplit?.let { "$it each" }).joinToString(" · "),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Money(
                        "Cost per piece",
                        form.costPerPiece,
                        errors.costPerPiece,
                        hint = "Leave blank to split the total evenly",
                    ) { form = form.copy(costPerPiece = it) }
                    Field("Notes", form.notes, capitalize = true, singleLine = false) { form = form.copy(notes = it) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            if (receipt == null) {
                                Text("No receipt yet", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                ReceiptThumbnail(receipt, onOpen = { viewingReceipt = true })
                            }
                        }
                        if (receipt != null && onRemoveReceipt != null) {
                            TextButton(onClick = onRemoveReceipt) { Text("Remove receipt", fontWeight = FontWeight.SemiBold) }
                        }
                        OutlinedButton(onClick = onPickReceipt, shape = RoundedCornerShape(12.dp)) {
                            Text(if (receipt != null) "Change receipt" else "Add receipt", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        if (viewingReceipt && receipt != null) {
            PictureViewer(receipt, description = "Receipt", closeLabel = "Close receipt", onClose = { viewingReceipt = false })
        }
    }
    if (settingRate) {
        SalesTaxRateDialog(
            onSave = { rate ->
                settingRate = false
                onSaveSalesTaxRate(rate)
                salesTaxFor(form, rate)?.let { form = form.copy(salesTax = it) }
            },
            onCancel = { settingRate = false },
        )
    }
}

/**
 * The button by Sales tax. With a [rate] it fills in the [tax] worked out from it ([onFill]), or is disabled while
 * there is none; without one it asks for the rate ([onSetRate]).
 */
@Composable
private fun SalesTaxButton(rate: BigDecimal?, tax: String?, onFill: (String) -> Unit, onSetRate: () -> Unit) {
    // As tall as the field's box and level with it, below the room the field leaves for its label.
    val place = Modifier.padding(top = 8.dp).height(56.dp)
    if (rate == null) {
        OutlinedButton(onClick = onSetRate, shape = RoundedCornerShape(12.dp), modifier = place) {
            Text("Set tax rate", fontWeight = FontWeight.SemiBold)
        }
    } else {
        val percent = "${rateText(rate)}%"
        OutlinedButton(
            onClick = { tax?.let(onFill) },
            enabled = tax != null,
            shape = RoundedCornerShape(12.dp),
            modifier = place.semantics { contentDescription = "Fill in sales tax at $percent" },
        ) {
            Text("Fill $percent", fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Asks for her sales tax rate, over the form: hands a valid one to [onSave], and says why another is refused. */
@Composable
private fun SalesTaxRateDialog(onSave: (BigDecimal) -> Unit, onCancel: () -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    var refused by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onCancel,
        text = {
            Field(
                "Sales tax rate",
                typed,
                KeyboardType.Decimal,
                error = if (refused) SALES_TAX_RATE_REFUSED else null,
                hint = "You can change it later in Settings",
                suffix = "%",
            ) {
                typed = it
                refused = false
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val rate = parseSalesTaxRate(typed)
                if (rate == null) refused = true else onSave(rate)
            }) { Text("Save rate") }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
        // Its own width: at the platform's, a dialog with a text field never settles under Robolectric.
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = 24.dp),
    )
}

/**
 * A small picture of the [receipt], which opens it full screen ([onOpen]); or a plain line if it can't be read (missing
 * from the phone, or not a picture).
 */
@Composable
private fun ReceiptThumbnail(receipt: Uri, onOpen: () -> Unit) {
    var broken by remember(receipt) { mutableStateOf(false) }
    if (broken) {
        Text("Receipt can't be shown", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        AsyncImage(
            model = receipt,
            contentDescription = "Receipt",
            contentScale = ContentScale.Crop,
            onError = { broken = true },
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(8.dp))
                // A pale receipt would melt into the page without an edge.
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                .clickable(onClickLabel = "Open full screen", onClick = onOpen),
        )
    }
}

@Composable
private fun Money(
    label: String,
    value: String,
    error: String?,
    hint: String? = null,
    modifier: Modifier = Modifier.fillMaxWidth(),
    onChange: (String) -> Unit,
) = Field(label, value, KeyboardType.Decimal, error, hint = hint, prefix = "$", modifier = modifier, onChange = onChange)

@Composable
private fun Field(
    label: String,
    value: String,
    keyboard: KeyboardType = KeyboardType.Text,
    error: String? = null,
    capitalize: Boolean = false,
    singleLine: Boolean = true,
    hint: String? = null,
    prefix: String? = null,
    suffix: String? = null,
    modifier: Modifier = Modifier.fillMaxWidth(),
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        prefix = prefix?.let { { Text(it) } },
        suffix = suffix?.let { { Text(it) } },
        isError = error != null,
        supportingText = (error ?: hint)?.let { { Text(it) } },
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(
            capitalization = if (capitalize) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
            keyboardType = keyboard,
        ),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier,
    )
}
