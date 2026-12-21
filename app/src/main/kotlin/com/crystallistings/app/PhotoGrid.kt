package com.crystallistings.app

import android.media.MediaMetadataRetriever
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.crystallistings.domain.formatDuration
import com.crystallistings.domain.isVideo
import com.crystallistings.domain.moved
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val GRID_COLUMNS = 4
private val GridGap = 8.dp

/**
 * The listing's photos and videos, four to a row as in docs/mockups/Listing: square thumbnails loaded by Coil,
 * numbered in [photos]' order. Holding one and dragging it moves it ([onMove] with its new position, on
 * letting go); its × deletes it once she confirms ([onDelete]). Tapping a photo (not a video) opens it in the
 * editor ([onOpen]). TalkBack gets the same as actions.
 */
@Composable
internal fun PhotoGrid(
    photos: List<File>,
    onMove: (File, Int) -> Unit,
    onDelete: (File) -> Unit,
    onOpen: (File) -> Unit = {},
) {
    if (photos.isEmpty()) return
    // What the grid shows: photos, or while she drags, the order with the dragged one where it would land.
    var order by remember(photos) { mutableStateOf(photos) }
    var dragged by remember(photos) { mutableStateOf<File?>(null) }
    // A path, so the question survives turning the phone.
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    val haptics = LocalHapticFeedback.current

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Photos and video · ${photos.size}", Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (photos.size > 1) Text("Hold and drag to reorder", fontSize = 12.sp, color = Hint)
        }
        // Rows, not a lazy grid: the form already scrolls, and a listing holds a handful of photos. The drag
        // is watched on the whole grid, so it carries on while the tile it started on moves between rows.
        Column(
            Modifier.pointerInput(photos) {
                fun cellAt(point: Offset) =
                    gridIndexAt(point.x, point.y, size.width.toFloat(), GridGap.toPx(), GRID_COLUMNS, photos.size)
                var pointer = Offset.Zero
                detectDragGesturesAfterLongPress(
                    onDragStart = { start ->
                        pointer = start
                        // Held on a gap or an empty cell: nothing to pick up.
                        val held = tileAt(start.x, start.y, size.width.toFloat(), GridGap.toPx(), GRID_COLUMNS, photos.size)
                        dragged = held?.let(order::get)
                        if (held != null) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        pointer += amount
                        val file = dragged ?: return@detectDragGesturesAfterLongPress
                        val to = cellAt(pointer)
                        if (order.indexOf(file) != to) order = order.moved(file, to)
                    },
                    onDragEnd = {
                        val file = dragged ?: return@detectDragGesturesAfterLongPress
                        dragged = null
                        val to = order.indexOf(file)
                        if (to != photos.indexOf(file)) onMove(file, to)
                    },
                    onDragCancel = {
                        dragged = null
                        order = photos
                    },
                )
            }.pointerInput(photos) {
                // Watched on the whole grid too, beside the drag; a drag cancels the tap.
                detectTapGestures { point ->
                    tileAt(point.x, point.y, size.width.toFloat(), GridGap.toPx(), GRID_COLUMNS, photos.size)
                        ?.let(order::get)
                        ?.takeUnless { isVideo(it.name) }
                        ?.let(onOpen)
                }
            },
            verticalArrangement = Arrangement.spacedBy(GridGap),
        ) {
            order.chunked(GRID_COLUMNS).forEachIndexed { row, files ->
                Row(horizontalArrangement = Arrangement.spacedBy(GridGap)) {
                    repeat(GRID_COLUMNS) { column ->
                        val file = files.getOrNull(column)
                        if (file == null) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            val position = row * GRID_COLUMNS + column
                            key(file) {
                                GridTile(
                                    file,
                                    number = position + 1,
                                    lifted = file == dragged,
                                    moves = buildList {
                                        if (position > 0) add(MoveEarlier to position - 1)
                                        if (position < order.lastIndex) add(MoveLater to position + 1)
                                    },
                                    onMove = { to -> onMove(file, to) },
                                    onDelete = { deleting = file.path },
                                    onOpen = { onOpen(file) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Asked only while it is still one of the photos (not once it is gone, or the listing reloaded).
    deleting?.let(::File)?.takeIf { it in photos }?.let { file ->
        val number = photos.indexOf(file) + 1
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${kindOf(file)} $number?") },
            text = { Text("It comes off this listing and is deleted from the phone.") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    onDelete(file)
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

/** "photo" or "video", as she'd call [file]. */
internal fun kindOf(file: File) = if (isVideo(file.name)) "video" else "photo"

private const val MoveEarlier = "Move earlier"
private const val MoveLater = "Move later"

/**
 * One photo or video in the grid, numbered, with a × to delete it; a video also shows a play badge with its
 * length. [lifted] while she drags it. [moves] are the TalkBack actions that move it (label to position).
 */
@Composable
private fun GridTile(
    file: File,
    number: Int,
    lifted: Boolean,
    moves: List<Pair<String, Int>>,
    onMove: (Int) -> Unit,
    onDelete: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier,
) {
    val video = isVideo(file.name)
    var duration by remember(file) { mutableStateOf<Long?>(null) }
    LaunchedEffect(file) {
        if (video) duration = withContext(Dispatchers.IO) { videoDuration(file) }
    }
    val length = duration?.let(::formatDuration)
    val kind = kindOf(file).replaceFirstChar { it.uppercase() }
    val description = if (length == null) "$kind $number" else "$kind $number, $length"
    val shape = RoundedCornerShape(12.dp)
    val tile = if (lifted) {
        modifier
            .zIndex(1f)
            .graphicsLayer {
                scaleX = LIFTED_SCALE
                scaleY = LIFTED_SCALE
            }
            .border(2.dp, MaterialTheme.colorScheme.primary, shape)
    } else {
        modifier
    }
    Box(tile.aspectRatio(1f).clip(shape).background(PhotoTint)) {
        AsyncImage(
            model = file,
            contentDescription = description,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().semantics {
                // A photo opens in the editor; a video has nothing to open yet.
                if (!video) {
                    onClick("Edit") {
                        onOpen()
                        true
                    }
                }
                // TalkBack can't hold and drag: it moves and deletes from the actions menu instead.
                customActions = moves.map { (label, to) ->
                    CustomAccessibilityAction(label) {
                        onMove(to)
                        true
                    }
                } + CustomAccessibilityAction("Delete") {
                    onDelete()
                    true
                }
            },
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
        IconButton(onClick = onDelete, modifier = Modifier.align(Alignment.TopEnd).size(32.dp)) {
            Icon(
                Icons.Filled.Close,
                contentDescription = "Delete ${kindOf(file)} $number",
                tint = Color.White,
                modifier = Modifier.background(Badge, CircleShape).padding(3.dp).size(14.dp),
            )
        }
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

private const val LIFTED_SCALE = 1.08f

// Colours from docs/mockups/Listing.
private val PhotoTint = Color(0xFFF1EEFA)
private val Badge = Color(0xB31C1A24)
private val Hint = Color(0xFF6E6A7C)

/**
 * The listing's [thumbnails], once its full-size files have left the phone: shown in the same grid, numbered, with
 * nothing to move, delete or edit. A video's thumbnail is named after it (02.mp4.jpg) and shows a play badge.
 */
@Composable
internal fun ThumbnailGrid(thumbnails: List<File>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Photos and video · ${thumbnails.size}", Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        Text("On the share. Only thumbnails are on this phone.", fontSize = 12.sp, color = Hint)
        thumbnails.chunked(GRID_COLUMNS).forEachIndexed { row, files ->
            Row(horizontalArrangement = Arrangement.spacedBy(GridGap)) {
                repeat(GRID_COLUMNS) { column ->
                    val file = files.getOrNull(column)
                    if (file == null) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        val video = isVideo(file.name.removeSuffix(".jpg"))
                        val number = row * GRID_COLUMNS + column + 1
                        Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(PhotoTint)) {
                            AsyncImage(
                                model = file,
                                contentDescription = "${if (video) "Video" else "Photo"} $number",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (video) {
                                Icon(
                                    Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(6.dp)
                                        .background(Badge, RoundedCornerShape(6.dp))
                                        .padding(3.dp)
                                        .size(12.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
