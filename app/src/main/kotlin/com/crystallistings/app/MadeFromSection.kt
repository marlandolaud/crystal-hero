package com.crystallistings.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crystallistings.domain.MadeFromFigures
import com.crystallistings.domain.MadeFromRow
import com.crystallistings.domain.PickedPurchase
import com.crystallistings.domain.PurchaseChoice

/** Keeps the purchases she picked while the phone turns or the app is put away: each one's id, then its quantity. */
internal val PickedSaver = listSaver<List<PickedPurchase>, Any>(
    save = { picked -> picked.flatMap { listOf(it.id, it.quantity) } },
    restore = { saved -> saved.chunked(2).map { (id, quantity) -> PickedPurchase(id as String, quantity as Int) } },
)

/**
 * What a listing is made from, as [figures] has it (null until her purchases are read): a row for each bulk purchase it uses, to change how many pieces
 * ([onQuantity]) or take it out ([onRemove]); and From bulk purchase, to add another ([onAdd]) or log one
 * ([onNewPurchase]).
 */
@Composable
internal fun MadeFromSection(
    figures: MadeFromFigures?,
    onAdd: (id: String) -> Unit,
    onQuantity: (id: String, quantity: Int) -> Unit,
    onRemove: (id: String) -> Unit,
    onNewPurchase: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val rows = figures?.rows.orEmpty()
        // Only over rows: with none, a heading would push Price under the keyboard for nothing.
        if (rows.isNotEmpty()) Text("Made from", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        rows.forEach { row -> PurchaseRow(row, { onQuantity(row.id, it) }, { onRemove(row.id) }) }
        PurchasePicker(figures?.offered.orEmpty(), onAdd, onNewPurchase)
    }
}

/** The listing's [total] cost: its purchases and its other cost. */
@Composable
internal fun TotalCost(total: String) {
    Row(Modifier.fillMaxWidth().testTag("Total cost").semantics(mergeDescendants = true) {}) {
        Text("Total cost", Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(total, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

// From docs/mockups/Listing: what she reads but doesn't type.
private val ReadOnlyFill = Color(0xFFEFEDF4)

/** One purchase the listing uses: its title and piece cost, how many pieces with − and +, their cost, and ✕. */
@Composable
private fun PurchaseRow(row: MadeFromRow, onQuantity: (Int) -> Unit, onRemove: () -> Unit) {
    val most = row.most
    Surface(color = ReadOnlyFill, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 14.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(row.title, Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                IconButton(onClick = onRemove) {
                    Icon(Icons.Filled.Close, contentDescription = "Remove ${row.title}")
                }
            }
            Row(Modifier.padding(end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    row.pieceCost?.let { "$it each" } ?: "Piece cost unknown",
                    Modifier.weight(1f),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                StepButton("−", "One fewer of ${row.title}", enabled = most != null && row.quantity > 1) {
                    onQuantity(row.quantity - 1)
                }
                Text("${row.quantity}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                StepButton("+", "One more of ${row.title}", enabled = most != null && row.quantity < most) { onQuantity(row.quantity + 1) }
                Text(
                    row.cost ?: "Unknown",
                    Modifier.widthIn(min = 64.dp).testTag("Cost of ${row.title}"),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

/** The [sign] button by a quantity; [label] says what it does, to a screen reader. */
@Composable
private fun StepButton(sign: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.semantics { contentDescription = label }) {
        Text(sign, Modifier.clearAndSetSemantics {}, fontSize = 22.sp)
    }
}

/** From bulk purchase: adds one of the purchases [offered], newest first, or logs a new one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PurchasePicker(offered: List<PurchaseChoice>, onAdd: (id: String) -> Unit, onNewPurchase: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
        OutlinedTextField(
            value = "Add a purchase…",
            onValueChange = {},
            readOnly = true,
            label = { Text("From bulk purchase") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            fun choose(then: () -> Unit) {
                open = false
                then()
            }
            offered.forEach { choice ->
                DropdownMenuItem(text = { Text(choice.label) }, onClick = { choose { onAdd(choice.id) } })
            }
            DropdownMenuItem(
                text = { Text("+ New bulk purchase…", color = MaterialTheme.colorScheme.primary) },
                onClick = { choose(onNewPurchase) },
            )
        }
    }
}
