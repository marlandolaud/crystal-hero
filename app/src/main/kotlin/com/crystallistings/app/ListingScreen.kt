package com.crystallistings.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.media.MediaMetadataRetriever
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.crystallistings.domain.FormErrors
import com.crystallistings.domain.formatDuration
import com.crystallistings.domain.isVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.crystallistings.domain.ListingForm
import coil.compose.AsyncImage
import java.io.File

/**
 * The new / edit listing form. [initial] fills the fields, [errors] says why the last save was refused,
 * [status] ("On phone", …) is shown once the listing exists, and [photos] are its photo files in order.
 * Take photos hands over what she typed, to be saved before the camera opens.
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
) {
    var title by rememberSaveable { mutableStateOf(initial.title) }
    var description by rememberSaveable { mutableStateOf(initial.description) }
    var price by rememberSaveable { mutableStateOf(initial.price) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // Pinned, as in docs/mockups/Listing, so Save is always in reach however long the form gets.
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.imePadding()) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Button(
                        onClick = { onSave(ListingForm(title, description, price)) },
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
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Description") },
                minLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            OutlinedTextField(
                value = price,
                onValueChange = { price = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Price") },
                prefix = { Text("$") },
                singleLine = true,
                isError = errors.price != null,
                supportingText = errors.price?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            PhotoGrid(photos)
            OutlinedButton(
                onClick = { onTakePhotos(ListingForm(title, description, price)) },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.5.dp, Lavender),
            ) {
                Text("Take photos", fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.padding(top = 8.dp))
        }
    }
}

private const val GRID_COLUMNS = 4

/** The listing's photos, four to a row as in docs/mockups/Listing: square thumbnails loaded by Coil, numbered. */
@Composable
private fun PhotoGrid(photos: List<File>) {
    if (photos.isEmpty()) return
    // Rows, not a lazy grid: the form already scrolls, and a listing holds a handful of photos.
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        photos.chunked(GRID_COLUMNS).forEachIndexed { row, files ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(GRID_COLUMNS) { column ->
                    val file = files.getOrNull(column)
                    if (file == null) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        val number = row * GRID_COLUMNS + column + 1
                        GridTile(file, number, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** One photo or video in the grid, numbered; a video also shows a play badge with its length. */
@Composable
private fun GridTile(file: File, number: Int, modifier: Modifier) {
    val video = isVideo(file.name)
    var duration by remember(file) { mutableStateOf<Long?>(null) }
    LaunchedEffect(file) {
        if (video) duration = withContext(Dispatchers.IO) { videoDuration(file) }
    }
    val length = duration?.let(::formatDuration)
    val description = when {
        !video -> "Photo $number"
        length == null -> "Video $number"
        else -> "Video $number, $length"
    }
    Box(modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(PhotoTint)) {
        AsyncImage(
            model = file,
            contentDescription = description,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Text(
            "$number",
            modifier = Modifier
                .padding(6.dp)
                .background(Badge, RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp)
                .clearAndSetSemantics {},
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
        )
        if (video) {
            Row(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .background(Badge, RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                if (length != null) Text(length, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** How long the video [file] runs, in milliseconds; null if it can't be read. */
private fun videoDuration(file: File): Long? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(file.path)
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
    } catch (@Suppress("TooGenericExceptionCaught") e: RuntimeException) {
        null
    } finally {
        retriever.release()
    }
}

// Colours from docs/mockups/Listing.
private val PhotoTint = Color(0xFFF1EEFA)
private val Badge = Color(0xB31C1A24)
private val Lavender = Color(0xFFB7AEDB)
