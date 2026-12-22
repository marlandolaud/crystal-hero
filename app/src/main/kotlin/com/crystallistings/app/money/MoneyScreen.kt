package com.crystallistings.app.money

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crystallistings.domain.PurchaseSummary

// Colours from docs/mockups.
private val ChipFill = Color(0xFFEEE9FA)
private val IconFill = Color(0xFFF1EEFA)

/**
 * Money: her bulk purchases, newest first ([purchases]; null while they are read), each with the listings made from
 * it, with Add purchase. Profit, sales and the year-end report come later.
 */
@Composable
fun MoneyScreen(purchases: List<PurchaseSummary>?, onBack: () -> Unit, onAddPurchase: () -> Unit) {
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
                Text("Money", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
            Column(
                Modifier.padding(start = 20.dp, top = 4.dp, end = 20.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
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
                    else -> PurchaseList(purchases)
                }
            }
        }
    }
}

@Composable
private fun PurchaseList(purchases: List<PurchaseSummary>) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            purchases.forEachIndexed { i, purchase ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                PurchaseRow(purchase)
            }
        }
    }
}

@Composable
private fun PurchaseRow(purchase: PurchaseSummary) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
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
            Text(purchase.meta, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (purchase.madeFrom.isNotEmpty()) {
                Text(
                    "Listed: ${purchase.madeFrom.joinToString(", ")}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(purchase.total, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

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
