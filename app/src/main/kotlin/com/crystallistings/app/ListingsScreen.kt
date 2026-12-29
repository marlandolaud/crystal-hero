package com.crystallistings.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.IconButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import coil.compose.AsyncImage
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crystallistings.app.money.MoneyIcon
import com.crystallistings.domain.ListingSummary
import com.crystallistings.domain.ListingsView
import com.crystallistings.domain.Search
import com.crystallistings.domain.StatusFilter
import com.crystallistings.domain.Sending

@Composable
fun ListingsScreen(
    view: ListingsView,
    onNewListing: () -> Unit,
    onOpenListing: (String) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenMoney: () -> Unit = {},
    /** The search bar's text and the chosen chip. */
    search: Search = Search(),
    /** She typed in the search bar or tapped a chip. */
    onSearch: (Search) -> Unit = {},
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewListing,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Text(
                    "New listing",
                    modifier = Modifier.padding(start = 8.dp),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Row(
                Modifier.padding(start = 20.dp, top = 28.dp, end = 8.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Listings", modifier = Modifier.weight(1f), fontSize = 26.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onOpenMoney) {
                    Icon(
                        MoneyIcon,
                        contentDescription = "Money and profit",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        Icons.Filled.Settings,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            // With no listings yet there is nothing to search.
            if (view != ListingsView.Empty) SearchControls(search, onSearch)
            when (view) {
                ListingsView.Empty -> EmptyListings()
                is ListingsView.Showing -> ListingCards(view.listings, onOpenListing)
                is ListingsView.NoMatches -> NoMatches(view.message)
            }
        }
    }
}

private val FieldBorder = Color(0xFFE3E0EC)
private val ChipText = Color(0xFF4A4658)

@Composable
private fun SearchControls(search: Search, onSearch: (Search) -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        value = search.text,
        onValueChange = { onSearch(search.copy(text = it)) },
        modifier = Modifier
            .padding(start = 20.dp, end = 20.dp, bottom = 12.dp)
            .fillMaxWidth()
            .semantics { contentDescription = "Search listings" },
        placeholder = { Text("Search quartz, necklace, amethyst…") },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedBorderColor = FieldBorder,
        ),
    )
    Row(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatusFilter.entries.forEach { filter ->
            val chosen = search.isPicked(filter)
            FilterChip(
                selected = chosen,
                onClick = { onSearch(search.toggle(filter)) },
                label = { Text(filter.label, fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium) },
                modifier = Modifier.height(36.dp),
                shape = RoundedCornerShape(18.dp),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    labelColor = ChipText,
                    selectedContainerColor = MaterialTheme.colorScheme.onSurface,
                    selectedLabelColor = MaterialTheme.colorScheme.surface,
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = chosen,
                    borderColor = FieldBorder,
                    selectedBorderWidth = 0.dp,
                ),
            )
        }
    }
}

@Composable
private fun NoMatches(message: String) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp), contentAlignment = Alignment.Center) {
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
    }
}

@Composable
private fun EmptyListings() {
    Box(Modifier.fillMaxSize().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("No listings yet", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Tap New listing to start one.",
                modifier = Modifier.padding(top = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListingCards(listings: List<ListingSummary>, onOpen: (String) -> Unit) {
    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(listings) { listing ->
            Card(
                onClick = { onOpen(listing.id) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Cover(listing)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(listing.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        // The circles go below the date and photo count when they don't fit beside them.
                        FlowRow(
                            Modifier.padding(top = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(listing.meta, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            PostedOnCircles(listing, Modifier.align(Alignment.CenterVertically))
                        }
                    }
                    StatusChip(listing.status)
                }
            }
        }
    }
}

private val CoverTint = Color(0xFFF1EEFA)

/** The listing's first photo, loaded by Coil; a plain tile until it has one. */
@Composable
private fun Cover(listing: ListingSummary) {
    val shape = RoundedCornerShape(12.dp)
    val modifier = Modifier.size(56.dp).clip(shape).background(CoverTint, shape)
    if (listing.cover == null) {
        Box(modifier)
    } else {
        AsyncImage(
            model = listing.cover,
            contentDescription = "Cover of ${listing.title}",
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    }
}

// Status colours from docs/mockups; the mockups have no failed state, so Couldn't send takes Material's error red.
private fun statusColor(status: String) = when {
    status == "On share" -> Color(0xFF1F7A4D)
    status == Sending.Waiting.label || status.startsWith("Uploading ") -> Color(0xFF2F5FB3)
    status.startsWith("Couldn't send") -> Color(0xFFB3261E)
    else -> Color(0xFFB4530A)
}

@Composable
fun StatusChip(status: String) {
    val color = statusColor(status)
    Text(
        status,
        modifier = Modifier
            .background(color.copy(alpha = 0.1f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        color = color,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
    )
}
