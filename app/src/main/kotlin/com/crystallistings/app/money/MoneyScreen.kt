package com.crystallistings.app.money

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crystallistings.domain.MoneyTotals
import com.crystallistings.domain.PurchaseSummary
import com.crystallistings.domain.matching
import com.crystallistings.domain.noPurchasesMatch

// Colours from docs/mockups.
private val ChipFill = Color(0xFFEEE9FA)
private val IconFill = Color(0xFFF1EEFA)
private val ChipBorder = Color(0xFFE3E0EC)
private val BarTrack = Color(0xFFF0EDF5)
private val ProfitGreen = Color(0xFF1F7A4D)

/**
 * Money: the totals for the [year] she picked (null while they are read), with a year picker ([onPickYear]); then her
 * bulk purchases, newest first ([purchases]; null while they are read), each with the listings made from it, with Add
 * purchase and a search box ([search], [onSearch]) that narrows them; and last Year-end report ([onYearEndReport]) for
 * the year picked, saying how the last one went ([report]).
 */
@Composable
fun MoneyScreen(
    purchases: List<PurchaseSummary>?,
    onBack: () -> Unit,
    onAddPurchase: () -> Unit,
    year: MoneyYear? = null,
    onPickYear: (Int) -> Unit = {},
    onYearEndReport: (() -> Unit)? = null,
    report: ReportState = ReportState.None,
    /** Opens a purchase, by its id, to edit it. */
    onOpenPurchase: (String) -> Unit = {},
    /** What she typed in the search box over the purchases. */
    search: String = "",
    /** She typed in the search box, or cleared it. */
    onSearch: (String) -> Unit = {},
) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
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
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to listings")
                }
                Text("Money", Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                if (year != null) YearPicker(year, onPickYear)
            }
            Column(
                Modifier.padding(start = 20.dp, top = 4.dp, end = 20.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (year != null) Totals(year.totals)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Bulk purchases", Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Button(
                        onClick = onAddPurchase,
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ChipFill,
                            contentColor = MaterialTheme.colorScheme.primary,
                        ),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, Modifier.size(18.dp))
                        Text("Add purchase", Modifier.padding(start = 4.dp), fontWeight = FontWeight.SemiBold)
                    }
                }
                when {
                    purchases == null -> Unit
                    purchases.isEmpty() -> Text(
                        "No purchases yet. Log a bulk purchase to see what each piece cost.",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                    else -> {
                        SearchBox(search, onSearch)
                        val found = remember(purchases, search) { purchases.matching(search) }
                        if (found.isEmpty()) {
                            Text(
                                noPurchasesMatch(search),
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp),
                            )
                        } else {
                            PurchaseList(found, onOpenPurchase)
                        }
                    }
                }
                if (year != null && onYearEndReport != null) YearEndReport(onYearEndReport, report)
            }
        }
    }
}

/** The box that narrows the Bulk purchases list, as the Listings search bar looks, with ✕ to empty it. */
@Composable
private fun SearchBox(search: String, onSearch: (String) -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        value = search,
        onValueChange = onSearch,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Search purchases" },
        placeholder = { Text("Search purchases") },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = if (search.isEmpty()) null else {
            {
                IconButton(onClick = { onSearch("") }) {
                    Icon(Icons.Filled.Close, contentDescription = "Clear search")
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedBorderColor = ChipBorder,
        ),
    )
}

/** The Year-end report button, off while one is being made, and what came of the last one. */
@Composable
private fun YearEndReport(onClick: () -> Unit, report: ReportState) {
    val making = report == ReportState.Making
    Button(
        onClick = onClick,
        enabled = !making,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(52.dp),
    ) {
        Icon(DownloadIcon, contentDescription = null, Modifier.size(20.dp))
        Text(
            if (making) "Making the report…" else "Year-end report (CSV + PDF)",
            Modifier.padding(start = 8.dp),
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
    if (report is ReportState.Done) {
        Text(report.message, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The year chip at the top of Money, which opens the years she can pick. */
@Composable
private fun YearPicker(year: MoneyYear, onPickYear: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.padding(end = 8.dp)) {
        OutlinedButton(
            onClick = { open = true },
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, ChipBorder),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "Year: ${year.year}" },
        ) {
            Text("${year.year}", fontWeight = FontWeight.SemiBold)
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, Modifier.size(18.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            year.years.forEach { each ->
                DropdownMenuItem(
                    text = { Text("$each") },
                    onClick = {
                        open = false
                        onPickYear(each)
                    },
                )
            }
        }
    }
}

/** The year's profit, what made it up, and its sales by platform and by month. */
@Composable
private fun Totals(totals: MoneyTotals) {
    Column(Modifier.padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        TotalsCard {
            Text(totals.heading, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                totals.profit,
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                color = if (totals.loss) MaterialTheme.colorScheme.error else ProfitGreen,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Figure("Gross sales", totals.grossSales)
                Figure("Fees + shipping", totals.feesAndShipping)
                Figure("Cost of items sold", totals.costOfItemsSold)
            }
            Text(totals.unsoldStock, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            totals.missingCost?.let { Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.error) }
        }
        val noSales = totals.noSales
        if (noSales != null) {
            Text(noSales, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            TotalsCard {
                CardHeading("Gross sales by platform")
                totals.platforms.forEach { platform ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row {
                            Text(platform.platform, Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("${platform.gross} · ${platform.sales}", fontSize = 14.sp)
                        }
                        Box(Modifier.fillMaxWidth().height(8.dp).background(BarTrack, RoundedCornerShape(4.dp))) {
                            Box(
                                Modifier.fillMaxWidth(platform.share).height(8.dp)
                                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp)),
                            )
                        }
                    }
                }
            }
            TotalsCard {
                CardHeading("By month")
                totals.months.forEach { month ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(month.month, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${month.sales} · Profit ${month.profit}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(month.gross, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun TotalsCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun CardHeading(text: String) =
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun RowScope.Figure(label: String, value: String) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun PurchaseList(purchases: List<PurchaseSummary>, onOpen: (String) -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            purchases.forEachIndexed { i, purchase ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                PurchaseRow(purchase) { onOpen(purchase.id) }
            }
        }
    }
}

@Composable
private fun PurchaseRow(purchase: PurchaseSummary, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            // Not clickable(), which would merge the row's lines into one: each line, the notes in full, stays its own.
            .pointerInput(onClick) { detectTapGestures { onClick() } }
            .semantics {
                role = Role.Button
                onClick(label = "Edit purchase") { onClick(); true }
            }
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).background(IconFill, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(ReceiptIcon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(purchase.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            SecondaryLine(purchase.meta)
            if (purchase.madeFrom.isNotEmpty()) SecondaryLine("Listed: ${purchase.madeFrom.joinToString(", ")}")
            // In full, over as many lines as it takes, with her line breaks.
            if (purchase.notes.isNotBlank()) SecondaryLine(purchase.notes)
        }
        Text(purchase.total, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** A small grey line under a purchase's title. */
@Composable
private fun SecondaryLine(text: String) =
    Text(text, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** The receipt drawn in docs/mockups' Money screen. */
private val ReceiptIcon: ImageVector by lazy {
    ImageVector.Builder("Receipt", 20.dp, 20.dp, 24f, 24f).path(
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ) {
        moveTo(6f, 3f); horizontalLineTo(18f); verticalLineTo(21f)
        lineTo(15f, 19f); lineTo(12f, 21f); lineTo(9f, 19f); lineTo(6f, 21f); close()
        moveTo(9f, 8f); horizontalLineTo(15f)
        moveTo(9f, 12f); horizontalLineTo(15f)
    }.build()
}

/** The download arrow drawn on docs/mockups' Year-end report button. */
private val DownloadIcon: ImageVector by lazy {
    ImageVector.Builder("Download", 20.dp, 20.dp, 24f, 24f).path(
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ) {
        moveTo(12f, 4f); verticalLineTo(16f)
        moveTo(7f, 11f); lineTo(12f, 16f); lineTo(17f, 11f)
        moveTo(5f, 20f); horizontalLineTo(19f)
    }.build()
}

/** The bar chart drawn in docs/mockups' Listings screen, for the way to Money. */
val MoneyIcon: ImageVector by lazy {
    ImageVector.Builder("Money", 22.dp, 22.dp, 24f, 24f).path(
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ) {
        moveTo(4f, 20f); verticalLineTo(10f)
        moveTo(10f, 20f); verticalLineTo(4f)
        moveTo(16f, 20f); verticalLineTo(13f)
        moveTo(22f, 20f); horizontalLineTo(2f)
    }.build()
}
