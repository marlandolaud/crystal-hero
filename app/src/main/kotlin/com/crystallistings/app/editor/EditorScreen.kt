package com.crystallistings.app.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crystallistings.domain.AspectPreset
import com.crystallistings.domain.Box as CropBox
import com.crystallistings.domain.Corner
import com.crystallistings.domain.CropEdit
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * The crop editor, as in docs/mockups/Editor: [photo] (null while it loads) under a crop box with corner handles,
 * the aspect presets, Rotate, Flip and Reset. Save hands the edit to [onSave]; Keep as is, or Back, [onKeep].
 * [failed] if the photo couldn't be read: then it can only be kept. [saving] while a save is under way.
 */
@Composable
fun EditorScreen(
    title: String,
    photo: EditorPhoto?,
    failed: Boolean,
    saving: Boolean,
    onSave: (CropEdit) -> Unit,
    onKeep: () -> Unit,
) {
    var edit by remember(photo) { mutableStateOf(photo?.edit) }
    BackHandler(onBack = onKeep)
    val current = edit
    Column(Modifier.fillMaxSize().background(Night).systemBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onKeep) { Text("Keep as is", color = Muted, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
            Text(
                title,
                Modifier.weight(1f),
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = { current?.let(onSave) },
                enabled = current != null && !saving,
                colors = ButtonDefaults.buttonColors(containerColor = Amethyst, contentColor = Color.White),
            ) {
                Text("Save", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).clip(RoundedCornerShape(16.dp))
                .background(Stage),
            contentAlignment = Alignment.Center,
        ) {
            if (failed) {
                Text("Couldn't open this photo.", color = Muted, fontSize = 15.sp)
            } else if (photo != null && current != null) {
                CropArea(photo, current, onEdit = { edit = it })
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            AspectPreset.entries.forEach { preset ->
                PresetChip(preset.label, selected = current?.preset == preset, enabled = current != null) {
                    edit = current?.withPreset(preset)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 40.dp, end = 40.dp, top = 18.dp, bottom = 28.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Tool("Rotate", RotateIcon, enabled = current != null) { edit = current?.rotated() }
            Tool("Flip", FlipIcon, enabled = current != null) { edit = current?.flipped() }
            Tool("Reset", ResetIcon, enabled = current != null) { edit = current?.reset() }
        }
    }
}

/** What a drag on the photo moves: one corner of the crop box, or the whole box. */
private sealed interface Grip {
    data class Handle(val corner: Corner) : Grip
    data object Inside : Grip
}

/** Where the photo is drawn in the crop area: its top-left corner, and screen pixels per photo pixel. */
private data class Placement(val origin: Offset, val scale: Float) {
    fun toScreen(x: Double, y: Double) = Offset(origin.x + x.toFloat() * scale, origin.y + y.toFloat() * scale)

    /** Where [corner] of [crop] is on screen. */
    fun toScreen(crop: CropBox, corner: Corner) =
        toScreen(if (corner.left) crop.left else crop.right, if (corner.top) crop.top else crop.bottom)
}

/**
 * The photo as [edit] shows it, fitted into the space, with the crop box drawn over it. A drag that starts on a
 * corner handle moves that corner; one that starts inside the box moves the box. Each gives [onEdit] the edit
 * from where the drag started, so the box follows the finger exactly.
 */
@Composable
private fun CropArea(photo: EditorPhoto, edit: CropEdit, onEdit: (CropEdit) -> Unit) {
    val preview = remember(photo, edit.orientation) { photo.preview(edit).asImageBitmap() }
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val margin = with(density) { MARGIN.toPx() }
        val shown = edit.shown
        val scale = minOf(
            (constraints.maxWidth - 2 * margin) / shown.width,
            (constraints.maxHeight - 2 * margin) / shown.height,
        )
        val photoSize = Size(shown.width * scale, shown.height * scale)
        val placement = Placement(
            Offset((constraints.maxWidth - photoSize.width) / 2, (constraints.maxHeight - photoSize.height) / 2),
            scale,
        )
        val latestEdit by rememberUpdatedState(edit)
        val latestPlacement by rememberUpdatedState(placement)
        val latestOnEdit by rememberUpdatedState(onEdit)
        val reach = with(density) { HANDLE_REACH.toPx() }

        Box(
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val start = latestEdit
                    val where = latestPlacement
                    val grip = gripAt(down.position, start.crop, where, reach) ?: return@awaitEachGesture
                    down.consume()
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) break
                        change.consume()
                        val moved = (change.position - down.position) / where.scale
                        latestOnEdit(
                            when (grip) {
                                is Grip.Handle -> start.dragCorner(grip.corner, moved.x.toDouble(), moved.y.toDouble())
                                Grip.Inside -> start.moveBy(moved.x.toDouble(), moved.y.toDouble())
                            },
                        )
                    }
                }
            },
        ) {
            Image(
                preview,
                contentDescription = "Photo being edited",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .offset { IntOffset(placement.origin.x.roundToInt(), placement.origin.y.roundToInt()) }
                    .size(with(density) { photoSize.width.toDp() }, with(density) { photoSize.height.toDp() }),
            )
            Canvas(Modifier.fillMaxSize()) { drawCropBox(edit.crop, placement, photoSize) }
            Corner.entries.forEach { corner ->
                val at = placement.toScreen(edit.crop, corner)
                // Not drawn (the canvas draws the handles): there for TalkBack and tests to find.
                Box(
                    Modifier
                        .offset { IntOffset((at.x - reach).roundToInt(), (at.y - reach).roundToInt()) }
                        .size(HANDLE_REACH * 2)
                        .semantics { contentDescription = "Crop handle, ${corner.spoken}" },
                )
            }
        }
    }
}

private val Corner.spoken get() = "${if (top) "top" else "bottom"} ${if (left) "left" else "right"}"

/** The corner handle within [reach] of [point] (the nearest), else the box if [point] is inside it, else none. */
private fun gripAt(point: Offset, crop: CropBox, placement: Placement, reach: Float): Grip? {
    val nearest = Corner.entries
        .map { corner ->
            val at = placement.toScreen(crop, corner)
            corner to hypot(point.x - at.x, point.y - at.y)
        }
        .minBy { it.second }
    if (nearest.second <= reach) return Grip.Handle(nearest.first)
    val topLeft = placement.toScreen(crop.left, crop.top)
    val bottomRight = placement.toScreen(crop.right, crop.bottom)
    val inside = point.x in topLeft.x..bottomRight.x && point.y in topLeft.y..bottomRight.y
    return if (inside) Grip.Inside else null
}

/** Shades the photo outside [crop], and draws the box's border, its thirds and its corner handles. */
private fun DrawScope.drawCropBox(crop: CropBox, placement: Placement, photoSize: Size) {
    val topLeft = placement.toScreen(crop.left, crop.top)
    val bottomRight = placement.toScreen(crop.right, crop.bottom)
    val photoEnd = placement.origin + Offset(photoSize.width, photoSize.height)
    // Above, below, left and right of the box.
    drawRect(Shade, placement.origin, Size(photoSize.width, topLeft.y - placement.origin.y))
    drawRect(Shade, Offset(placement.origin.x, bottomRight.y), Size(photoSize.width, photoEnd.y - bottomRight.y))
    drawRect(Shade, Offset(placement.origin.x, topLeft.y), Size(topLeft.x - placement.origin.x, bottomRight.y - topLeft.y))
    drawRect(Shade, Offset(bottomRight.x, topLeft.y), Size(photoEnd.x - bottomRight.x, bottomRight.y - topLeft.y))

    val width = bottomRight.x - topLeft.x
    val height = bottomRight.y - topLeft.y
    for (third in 1..2) {
        val x = topLeft.x + width * third / 3
        val y = topLeft.y + height * third / 3
        drawLine(Thirds, Offset(x, topLeft.y), Offset(x, bottomRight.y), 1.dp.toPx())
        drawLine(Thirds, Offset(topLeft.x, y), Offset(bottomRight.x, y), 1.dp.toPx())
    }
    drawRect(Color.White, topLeft, Size(width, height), style = Stroke(2.dp.toPx()))

    val arm = 22.dp.toPx()
    val stroke = 4.dp.toPx()
    val out = 3.dp.toPx()
    Corner.entries.forEach { corner ->
        val x = if (corner.left) topLeft.x - out else bottomRight.x + out
        val y = if (corner.top) topLeft.y - out else bottomRight.y + out
        val dx = if (corner.left) arm else -arm
        val dy = if (corner.top) arm else -arm
        drawLine(Color.White, Offset(x, y), Offset(x + dx, y), stroke, StrokeCap.Square)
        drawLine(Color.White, Offset(x, y), Offset(x, y + dy), stroke, StrokeCap.Square)
    }
}

@Composable
private fun PresetChip(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier
            .height(36.dp)
            .clip(shape)
            .background(if (selected) Color.White else Color.Transparent)
            .border(1.dp, if (selected) Color.White else ChipBorder, shape)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) Night else Muted,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
        )
    }
}

@Composable
private fun Tool(label: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .width(72.dp)
            .height(64.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        val colour = if (enabled) Color.White else Muted.copy(alpha = 0.5f)
        Icon(icon, contentDescription = null, tint = colour, modifier = Modifier.size(24.dp))
        Text(label, color = colour, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

/** A 24×24 line icon from SVG path data, as drawn in docs/mockups/Editor. */
private fun lineIcon(name: String, vararg paths: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { path ->
            addPath(
                addPathNodes(path),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

private val RotateIcon = lineIcon("Rotate", "M4 12a8 8 0 1 0 2.3-5.6", "M4 4v4h4")
private val FlipIcon = lineIcon("Flip", "M12 3v18M5 8l-3 4 3 4M19 8l3 4-3 4")
private val ResetIcon = lineIcon("Reset", "M3 12a9 9 0 1 0 3-6.7L3 8", "M3 3v5h5")

/** Room around the photo, so the handles at its edges can be reached. */
private val MARGIN = 24.dp

/** How far from a corner a touch still takes its handle. */
private val HANDLE_REACH = 24.dp

// Colours from docs/mockups/Editor.
private val Night = Color(0xFF0F0E13)
private val Stage = Color(0xFF1B1922)
private val Muted = Color(0xFFD9D6E3)
private val ChipBorder = Color(0xFF3A3745)
private val Amethyst = Color(0xFF5B3FB0)
private val Shade = Color(0x8C0F0E13)
private val Thirds = Color(0x59FFFFFF)
