package com.crystallistings.app.money

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crystallistings.domain.PurchaseErrors
import com.crystallistings.domain.PurchaseForm
import com.crystallistings.domain.Supplier
import com.crystallistings.domain.purchaseFigures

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
 * one). Shows the total and cost per piece as she types, and [errors] once a save was refused. [receiptAdded] says it
 * has a receipt, picked with [onPickReceipt] (or taken away with [onRemoveReceipt], where she can).
 */
@Composable
fun AddPurchaseScreen(
    initial: PurchaseForm,
    errors: PurchaseErrors,
    receiptAdded: Boolean,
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
) {
    var form by rememberSaveable(stateSaver = FormSaver) { mutableStateOf(initial) }
    val figures = purchaseFigures(form)
    Scaffold(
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
                Money("Sales tax", form.salesTax, errors.salesTax) { form = form.copy(salesTax = it) }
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
                    Text(
                        if (receiptAdded) "Receipt added" else "No receipt yet",
                        Modifier.weight(1f),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (receiptAdded && onRemoveReceipt != null) {
                        TextButton(onClick = onRemoveReceipt) { Text("Remove receipt", fontWeight = FontWeight.SemiBold) }
                    }
                    OutlinedButton(onClick = onPickReceipt, shape = RoundedCornerShape(12.dp)) {
                        Text(if (receiptAdded) "Change receipt" else "Add receipt", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun Money(label: String, value: String, error: String?, hint: String? = null, onChange: (String) -> Unit) =
    Field(label, value, KeyboardType.Decimal, error, hint = hint, prefix = "$", onChange = onChange)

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
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        prefix = prefix?.let { { Text(it) } },
        isError = error != null,
        supportingText = (error ?: hint)?.let { { Text(it) } },
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(
            capitalization = if (capitalize) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
            keyboardType = keyboard,
        ),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}
