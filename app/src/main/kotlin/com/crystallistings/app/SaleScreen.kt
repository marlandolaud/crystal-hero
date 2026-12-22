package com.crystallistings.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crystallistings.domain.Platform
import com.crystallistings.domain.SaleErrors
import com.crystallistings.domain.SaleForm
import com.crystallistings.domain.saleFigures
import java.math.BigDecimal

/** Keeps what she typed across a rotation, each field under its own name. */
private val SaleSaver = mapSaver(
    save = {
        mapOf(
            "date" to it.date, "platform" to it.platform.json, "price" to it.price,
            "shippingCharged" to it.shippingCharged, "fees" to it.fees, "shippingPaid" to it.shippingPaid,
        )
    },
    restore = {
        fun text(key: String) = it[key] as String
        SaleForm(
            date = text("date"),
            platform = Platform.fromJson(text("platform")),
            price = text("price"),
            shippingCharged = text("shippingCharged"),
            fees = text("fees"),
            shippingPaid = text("shippingPaid"),
        )
    },
)

/**
 * Mark as sold: the sale of a listing that cost [cost], starting from [initial]. Shows net payout and profit as she
 * types, and [errors] once a save was refused. With [onUndo] (it is sold already) it is Edit sale, and Undo sale asks
 * first, then takes the sale away.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SaleScreen(
    initial: SaleForm,
    cost: BigDecimal?,
    errors: SaleErrors,
    onSave: (SaleForm) -> Unit,
    onBack: () -> Unit,
    onUndo: (() -> Unit)? = null,
    /** Why the last save or undo didn't happen, other than the form. */
    problem: String? = null,
) {
    var form by rememberSaveable(stateSaver = SaleSaver) { mutableStateOf(initial) }
    var askingToUndo by rememberSaveable { mutableStateOf(false) }
    val figures = saleFigures(form, cost)
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column(Modifier.padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 24.dp).imePadding()) {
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
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to listing")
                }
                Text(if (onUndo == null) "Mark as sold" else "Edit sale", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
            Column(
                Modifier.padding(start = 20.dp, top = 4.dp, end = 20.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SaleField("Date sold", form.date, errors.date, KeyboardType.Text, prefix = null) { form = form.copy(date = it) }
                Text("Platform", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Platform.entries.forEach { platform ->
                        FilterChip(
                            selected = form.platform == platform,
                            onClick = { form = form.copy(platform = platform) },
                            label = { Text(platform.label) },
                        )
                    }
                }
                SaleField("Sale price", form.price, errors.price) { form = form.copy(price = it) }
                SaleField("Shipping charged to buyer", form.shippingCharged, errors.shippingCharged) {
                    form = form.copy(shippingCharged = it)
                }
                SaleField("Platform fees", form.fees, errors.fees) { form = form.copy(fees = it) }
                SaleField("Shipping paid", form.shippingPaid, errors.shippingPaid) { form = form.copy(shippingPaid = it) }
                figures.netPayout?.let { payout ->
                    Text("Net payout $payout", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        figures.profit?.let { "Profit $it" } ?: "Add a cost to the listing to see profit",
                        fontSize = 15.sp,
                        fontWeight = if (figures.profit != null) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (figures.profit != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (onUndo != null) {
                    TextButton(onClick = { askingToUndo = true }) {
                        Text("Undo sale", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (askingToUndo && onUndo != null) {
        AlertDialog(
            onDismissRequest = { askingToUndo = false },
            title = { Text("Undo this sale?") },
            text = { Text("The listing goes back to unsold, and this sale no longer counts in your totals.") },
            confirmButton = {
                TextButton(onClick = {
                    askingToUndo = false
                    onUndo()
                }) { Text("Undo sale") }
            },
            dismissButton = { TextButton(onClick = { askingToUndo = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SaleField(
    label: String,
    value: String,
    error: String?,
    keyboard: KeyboardType = KeyboardType.Decimal,
    prefix: String? = "$",
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        prefix = prefix?.let { { Text(it) } },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}
