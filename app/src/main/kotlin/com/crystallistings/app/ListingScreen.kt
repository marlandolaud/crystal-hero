package com.crystallistings.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import kotlinx.coroutines.launch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crystallistings.domain.FormErrors
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.PurchaseChoice
import com.crystallistings.domain.SoldSummary
import com.crystallistings.domain.bareAmount
import com.crystallistings.domain.dollars
import java.io.File

/**
 * The new / edit listing form. [initial] fills the fields, [errors] says why the last save was refused,
 * [status] ("On phone", …) is shown once the listing exists, and [photos] are its photo files in order:
 * she reorders them with [onMovePhoto] (the file and its new position) and deletes one with [onDeletePhoto];
 * tapping a photo opens it in the editor, and a video in the player ([onOpenPhoto]).
 * Take photos hands over what she typed, to be saved before the camera opens; so does Send to share, shown only
 * when [onSendToShare] is given. Remove from phone, shown only when [onRemoveFromPhone] is given, asks first. With
 * [thumbnailsOnly] (its files have left the phone), [photos] are thumbnails, shown with nothing to edit or add.
 * The icons in the title, description and price copy each as typed, to paste into a post. Copy images to gallery
 * ([onCopyToGallery]) puts the files where other apps' pickers see them, and is off, saying why, while [whyNoGallery]
 * gives a reason; once they are there ([inGallery]), Remove images from gallery ([onRemoveFromGallery]) takes its
 * place. While its files come back from the share ([downloading]: how many of how many are back) or are being copied
 * ([copying]), it is off and says so; [downloadFailed] says why they couldn't be brought back, with Try again, which
 * copies again.
 * From bulk purchase offers [purchases] (newest first): picking one shows its piece cost read-only; Not from a bulk
 * purchase lets her type the cost; New bulk purchase ([onNewPurchase]) logs one, and once [newPurchase] names it, it
 * is picked.
 * Once saved, Mark as sold ([onMarkSold]) hands over what she typed, to be saved before the sale is asked for; a sold
 * listing shows its sale ([sold]) with Edit sale in its place. Delete listing ([onDelete], never given for a sold
 * listing) first asks whether it sold (yes goes to Mark as sold), then whether to keep it to post later, and only then
 * deletes it.
 * [snackbar] shows what went wrong.
 */
@Composable
fun ListingScreen(
    initial: ListingForm,
    errors: FormErrors,
    status: String?,
    onSave: (ListingForm) -> Unit,
    onBack: () -> Unit,
    photos: List<File> = emptyList(),
    onTakePhotos: (ListingForm) -> Unit = {},
    onMovePhoto: (File, Int) -> Unit = { _, _ -> },
    onDeletePhoto: (File) -> Unit = {},
    onOpenPhoto: (File) -> Unit = {},
    onSendToShare: ((ListingForm) -> Unit)? = null,
    thumbnailsOnly: Boolean = false,
    onRemoveFromPhone: (() -> Unit)? = null,
    onCopyToGallery: () -> Unit = {},
    whyNoGallery: String? = null,
    inGallery: Boolean = false,
    onRemoveFromGallery: () -> Unit = {},
    copying: Boolean = false,
    downloading: Pair<Int, Int>? = null,
    downloadFailed: String? = null,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    purchases: List<PurchaseChoice> = emptyList(),
    onNewPurchase: () -> Unit = {},
    newPurchase: String? = null,
    onMarkSold: ((ListingForm) -> Unit)? = null,
    sold: SoldSummary? = null,
    onDelete: (() -> Unit)? = null,
) {
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var title by rememberSaveable { mutableStateOf(initial.title) }
    var description by rememberSaveable { mutableStateOf(initial.description) }
    var price by rememberSaveable { mutableStateOf(initial.price) }
    var askingToRemove by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(DeleteStep.None) }
    var purchaseId by rememberSaveable { mutableStateOf(initial.purchaseId) }
    // Only a cost she typed: a linked listing's is its purchase's, not one to carry over if she unlinks it.
    var cost by rememberSaveable { mutableStateOf(if (initial.purchaseId == null) initial.cost else "") }
    // The purchase she just logged from here is the one this listing is from.
    LaunchedEffect(newPurchase) { if (newPurchase != null) purchaseId = newPurchase }
    /** Copies [text], a listing's [field], to paste into a post; or, if there is none, says to write one. */
    fun copyField(field: String, text: String) {
        val copied = text.isNotBlank()
        if (copied) clipboard.setText(AnnotatedString(text))
        // The last message goes at once, so this one isn't kept waiting behind it.
        snackbar.currentSnackbarData?.dismiss()
        scope.launch {
            snackbar.showSnackbar(if (copied) "$field copied" else "Write a ${field.lowercase()} to copy")
        }
    }
    fun form() = ListingForm(title, description, price, purchaseId, cost)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        // Pinned, as in docs/mockups/Listing, so Save is always in reach however long the form gets.
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.imePadding()) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Button(
                        onClick = { onSave(form()) },
                        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Save", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text("Listing", Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                if (status != null) StatusChip(status)
            }
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Title") },
                singleLine = true,
                isError = errors.title != null,
                supportingText = errors.title?.let { { Text(it) } },
                trailingIcon = { CopyButton("Copy title") { copyField("Title", title) } },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Description") },
                minLines = 4,
                trailingIcon = { CopyButton("Copy description") { copyField("Description", description) } },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            PurchaseDropdown(purchases, purchaseId, onPick = { purchaseId = it }, onNewPurchase = onNewPurchase)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MoneyField(
                    "Price",
                    price,
                    errors.price,
                    Modifier.weight(1f),
                    // The bare number, so it pastes into a number box.
                    icon = { CopyButton("Copy price") { copyField("Price", bareAmount(price)) } },
                ) { price = it }
                val linked = purchaseId
                if (linked == null) {
                    MoneyField("Cost", cost, errors.cost, Modifier.weight(1f)) { cost = it }
                } else {
                    // A purchase not on the phone (yet) shows the cost the listing already had.
                    val pieceCost = purchases.firstOrNull { it.id == linked }?.cost
                        ?: initial.cost.toBigDecimalOrNull()?.let(::dollars)
                    PieceCost(pieceCost ?: "Unknown", Modifier.weight(1f))
                }
            }
            if (thumbnailsOnly) {
                ThumbnailGrid(photos)
            } else {
                PhotoGrid(photos, onMove = onMovePhoto, onDelete = onDeletePhoto, onOpen = onOpenPhoto)
            }
            // With only thumbnails here there is nothing to add photos to.
            if (!thumbnailsOnly) OutlinedButton(
                onClick = { onTakePhotos(form()) },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.5.dp, Lavender),
            ) {
                Text("Take photos", fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = if (inGallery) onRemoveFromGallery else onCopyToGallery,
                // What is there can always be removed, whatever has become of the listing's photos since.
                enabled = inGallery || (whyNoGallery == null && downloading == null && !copying),
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.5.dp, Lavender),
            ) {
                Text(if (inGallery) "Remove images from gallery" else "Copy images to gallery", fontWeight = FontWeight.SemiBold)
            }
            val note = when {
                copying -> "Copying to the gallery…"
                // Removing a listing from the phone takes its copies too, so these are ones it couldn't.
                inGallery && thumbnailsOnly -> "Its images couldn't be removed from the gallery with the rest"
                inGallery -> null
                else -> whyNoGallery
            }
            note?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            downloading?.let { (done, total) ->
                Text(
                    if (total == 0) "Downloading from the share…" else "Downloading from the share · $done of $total",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (total == 0) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(progress = { done.toFloat() / total }, modifier = Modifier.fillMaxWidth())
                }
            }
            downloadFailed?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(it, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = onCopyToGallery) { Text("Try again") }
                }
            }
            if (onSendToShare != null) {
                Button(
                    onClick = { onSendToShare(form()) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Send to share", fontWeight = FontWeight.SemiBold)
                }
            }
            if (onRemoveFromPhone != null) {
                OutlinedButton(
                    onClick = { askingToRemove = true },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, Lavender),
                ) {
                    Text("Remove from phone", fontWeight = FontWeight.SemiBold)
                }
            }
            if (onMarkSold != null) {
                sold?.let {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(it.sold, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(it.figures, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                OutlinedButton(
                    onClick = { onMarkSold(form()) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, Lavender),
                ) {
                    Text(if (sold == null) "Mark as sold" else "Edit sale", fontWeight = FontWeight.SemiBold)
                }
            }
            if (onDelete != null) {
                TextButton(
                    onClick = { deleting = DeleteStep.WasItSold },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Delete listing", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.padding(top = 8.dp))
        }
    }

    if (onDelete != null) DeleteDialogs(deleting, { deleting = it }, onDelete, onMarkSold = { onMarkSold?.invoke(form()) })

    if (askingToRemove && onRemoveFromPhone != null) {
        AlertDialog(
            onDismissRequest = { askingToRemove = false },
            title = { Text("Remove from phone?") },
            text = { Text("The full-size photos and videos are deleted from this phone, and so are any copies in its gallery. They stay on the share, and thumbnails stay here.") },
            confirmButton = {
                TextButton(onClick = {
                    askingToRemove = false
                    onRemoveFromPhone()
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { askingToRemove = false }) { Text("Cancel") } },
        )
    }
}

private val Lavender = Color(0xFFB7AEDB)

// Colours from docs/mockups/Listing.
private val ReadOnlyFill = Color(0xFFEFEDF4)
private val ReadOnlyText = Color(0xFF4A4658)

private const val NOT_FROM_A_PURCHASE = "Not from a bulk purchase (enter cost)"

/**
 * From bulk purchase: [choices] newest first, then Not from a bulk purchase and New bulk purchase. [selected] is the
 * purchase picked, null for Not from a bulk purchase; [onPick] hears a new pick.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PurchaseDropdown(
    choices: List<PurchaseChoice>,
    selected: String?,
    onPick: (String?) -> Unit,
    onNewPurchase: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val shown = when (selected) {
        null -> NOT_FROM_A_PURCHASE
        // Linked on another phone, or before a rebuild: the purchase isn't back from the share yet.
        else -> choices.firstOrNull { it.id == selected }?.label ?: "A purchase not on this phone"
    }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
        OutlinedTextField(
            value = shown,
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
            choices.forEach { choice ->
                DropdownMenuItem(text = { Text(choice.label) }, onClick = { choose { onPick(choice.id) } })
            }
            DropdownMenuItem(text = { Text(NOT_FROM_A_PURCHASE) }, onClick = { choose { onPick(null) } })
            DropdownMenuItem(
                text = { Text("+ New bulk purchase…", color = MaterialTheme.colorScheme.primary) },
                onClick = { choose(onNewPurchase) },
            )
        }
    }
}

/** The icon in a field that copies it; [label] says which, to a screen reader. */
@Composable
private fun CopyButton(label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(CopyIcon, contentDescription = label) }
}

/** An amount of money she types, like the price: with a $ in front and the number keyboard. */
@Composable
private fun MoneyField(
    label: String,
    value: String,
    error: String?,
    modifier: Modifier,
    icon: (@Composable () -> Unit)? = null,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier,
        label = { Text(label) },
        prefix = { Text("$") },
        trailingIcon = icon,
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

/** A linked listing's cost: its purchase's piece cost, shown read-only beside the price. */
@Composable
private fun PieceCost(cost: String, modifier: Modifier) {
    Column(modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Cost (from purchase)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(color = ReadOnlyFill, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
            Text(cost, Modifier.padding(horizontal = 14.dp, vertical = 12.dp), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = ReadOnlyText)
        }
    }
}

/** Where Delete listing has got to: which question is up, if any. */
private enum class DeleteStep { None, WasItSold, KeepIt }

/** Delete listing's questions, at [step]: Was it sold? (yes: [onMarkSold]), then Keep it to post later? (no: [onDelete]). */
@Composable
private fun DeleteDialogs(step: DeleteStep, onStep: (DeleteStep) -> Unit, onDelete: () -> Unit, onMarkSold: () -> Unit) {
    fun then(next: DeleteStep, action: () -> Unit = {}) = { onStep(next); action() }
    val dismiss = { onStep(DeleteStep.None) }
    when (step) {
        DeleteStep.None -> Unit
        DeleteStep.WasItSold -> AlertDialog(
            onDismissRequest = dismiss,
            title = { Text("Was it sold?") },
            text = { Text("If it sold, record the sale instead, so it counts in your totals.") },
            confirmButton = { TextButton(onClick = then(DeleteStep.None, onMarkSold)) { Text("Yes, mark as sold") } },
            dismissButton = { TextButton(onClick = then(DeleteStep.KeepIt)) { Text("No") } },
        )
        DeleteStep.KeepIt -> AlertDialog(
            onDismissRequest = dismiss,
            title = { Text("Keep it to post later?") },
            text = { Text("Keeping it leaves it as it is. Deleting it removes it and its photos from this phone.") },
            confirmButton = { TextButton(onClick = dismiss) { Text("Keep it") } },
            dismissButton = {
                TextButton(onClick = then(DeleteStep.None, onDelete)) {
                    Text("Delete it", color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
}
