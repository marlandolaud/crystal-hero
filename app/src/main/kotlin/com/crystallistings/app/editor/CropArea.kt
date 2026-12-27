package com.crystallistings.app.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.crystallistings.domain.Box as CropBox
import com.crystallistings.domain.Corner
import com.crystallistings.domain.CropEdit
import com.crystallistings.domain.Zoom
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.roundToInt

/** Where the photo is drawn in the crop area: its top-left corner, and screen pixels per photo pixel. */
internal data class Placement(val origin: Offset, val scale: Float) {
    fun toScreen(x: Double, y: Double) = Offset(origin.x + x.toFloat() * scale, origin.y + y.toFloat() * scale)

    /** Where [corner] of [crop] is on screen. */
    fun toScreen(crop: CropBox, corner: Corner) =
        toScreen(if (corner.left) crop.left else crop.right, if (corner.top) crop.top else crop.bottom)

    /** The part of a [photo]-sized photo that is inside a [view]-sized area. */
    fun visible(photo: com.crystallistings.domain.Size, view: Size) = CropBox(
        (-origin.x / scale).toDouble().coerceAtLeast(0.0),
        (-origin.y / scale).toDouble().coerceAtLeast(0.0),
        ((view.width - origin.x) / scale).toDouble().coerceAtMost(photo.width.toDouble()),
        ((view.height - origin.y) / scale).toDouble().coerceAtMost(photo.height.toDouble()),
    )
}

/**
 * The photo as [edit] shows it, with the crop box drawn over it. It opens fitted into the space, and again whenever
 * [fittings] changes; [detectCropGestures] says what her fingers do. Where she zooms in further than the preview is
 * sharp, [detail] is asked for what she is looking at, and shown over the preview.
 */
@Composable
internal fun CropArea(
    photo: EditorPhoto,
    edit: CropEdit,
    fittings: Int,
    onEdit: (CropEdit) -> Unit,
    detail: suspend (DetailView) -> PhotoDetail?,
) {
    val preview = remember(photo, edit.orientation) { photo.preview(edit).asImageBitmap() }
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val view = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val margin = with(density) { MARGIN.toPx() }
        val shown = edit.shown
        val zoomState = remember(photo, shown, view, fittings) {
            mutableStateOf(
                Zoom.fitInside(
                    shown.width.toDouble(), shown.height.toDouble(),
                    view.width.toDouble(), view.height.toDouble(), margin.toDouble(),
                ),
            )
        }
        fun place(zoom: Zoom) = Placement(
            Offset(
                (view.width / 2 + zoom.x - zoom.width / 2).toFloat(),
                (view.height / 2 + zoom.y - zoom.height / 2).toFloat(),
            ),
            (zoom.width / shown.width).toFloat(),
        )
        val placement = place(zoomState.value)
        val photoSize = Size(shown.width * placement.scale, shown.height * placement.scale)
        val latestEdit by rememberUpdatedState(edit)
        val latestOnEdit by rememberUpdatedState(onEdit)
        val reach = with(density) { HANDLE_REACH.toPx() }
        val sharp = visibleDetail(preview, edit, placement, view, photo, detail)

        Box(
            // Fitted afresh, a gesture still under way ends: it was on the photo as it was shown before.
            Modifier.fillMaxSize().pointerInput(zoomState) {
                val centre = Offset(view.width / 2, view.height / 2)
                detectCropGestures(
                    reach = reach,
                    edit = { latestEdit },
                    placement = { place(zoomState.value) },
                    onEdit = { latestOnEdit(it) },
                    onPinch = { by, from, to ->
                        val start = from - centre
                        val end = to - centre
                        zoomState.value = zoomState.value.pinched(
                            by.toDouble(), start.x.toDouble(), start.y.toDouble(), end.x.toDouble(), end.y.toDouble(),
                        )
                    },
                    onDoubleTap = {
                        val spot = it - centre
                        zoomState.value = zoomState.value.doubleTapped(spot.x.toDouble(), spot.y.toDouble())
                    },
                )
            },
        ) {
            Image(
                preview,
                contentDescription = "Photo being edited",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.placed(placement.origin, photoSize),
            )
            Canvas(Modifier.fillMaxSize()) {
                if (sharp != null) drawDetail(sharp, placement)
                drawCropBox(edit.crop, placement, photoSize)
            }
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

/**
 * The sharpest there is of what she is looking at, or null while [preview] is sharp enough. It is read again once the
 * view has been still for a moment, one read at a time; until then the last one stays where it belongs on the photo.
 */
@Composable
private fun visibleDetail(
    preview: ImageBitmap,
    edit: CropEdit,
    placement: Placement,
    view: Size,
    photo: EditorPhoto,
    read: suspend (DetailView) -> PhotoDetail?,
): PhotoDetail? {
    // More screen pixels than preview pixels, and the file has more to show.
    val enlarged = preview.width < edit.shown.width && placement.scale * edit.shown.width > preview.width
    val wanted by rememberUpdatedState(
        if (enlarged) DetailView(edit.orientation, placement.visible(edit.shown, view), placement.scale.toDouble()) else null,
    )
    val latestRead by rememberUpdatedState(read)
    var detail by remember(photo, edit.orientation) { mutableStateOf<PhotoDetail?>(null) }
    LaunchedEffect(photo, edit.orientation) {
        snapshotFlow { wanted }.collectLatest { visible ->
            if (visible == null) {
                detail = null
            } else {
                delay(STILL_MILLIS)
                detail = latestRead(visible)
            }
        }
    }
    return detail
}

/** Lays this out [size] big with its top-left corner at [origin], even where that is outside the space it is in. */
private fun Modifier.placed(origin: Offset, size: Size) = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints.fixed(size.width.roundToInt(), size.height.roundToInt()))
    layout(constraints.maxWidth, constraints.maxHeight) {
        placeable.place(origin.x.roundToInt(), origin.y.roundToInt())
    }
}

private val Corner.spoken get() = "${if (top) "top" else "bottom"} ${if (left) "left" else "right"}"

/** Draws [detail] over the part of the photo it shows. */
private fun DrawScope.drawDetail(detail: PhotoDetail, placement: Placement) {
    val image = detail.image
    val topLeft = placement.toScreen(detail.part.left, detail.part.top)
    val bottomRight = placement.toScreen(detail.part.right, detail.part.bottom)
    withTransform({
        translate(topLeft.x, topLeft.y)
        scale((bottomRight.x - topLeft.x) / image.width, (bottomRight.y - topLeft.y) / image.height, Offset.Zero)
    }) {
        drawImage(image)
    }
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

/** How long the view stays still before what it shows is read from the file. */
private const val STILL_MILLIS = 150L

/** Room around the photo, so the handles at its edges can be reached. */
private val MARGIN = 24.dp

/** How far from a corner a touch still takes its handle. */
private val HANDLE_REACH = 24.dp

// Colours from docs/mockups/Editor.
private val Shade = Color(0x8C0F0E13)
private val Thirds = Color(0x59FFFFFF)
