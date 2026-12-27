package com.crystallistings.app.editor

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.unit.dp
import com.crystallistings.domain.Box
import com.crystallistings.domain.Corner
import com.crystallistings.domain.CropEdit
import kotlin.math.hypot

/** Two taps no further apart than this can be a double-tap. */
private val DOUBLE_TAP_REACH = 48.dp

/** What a one-finger drag on the photo moves: one corner of the crop box, or the whole box. */
private sealed interface Grip {
    data class Handle(val corner: Corner) : Grip
    data object Inside : Grip
}

/** A finger put down and lifted in one place: when and where it was lifted, and the edit from before it. */
private class Tap(val at: Offset, val upMillis: Long, val before: CropEdit)

/**
 * The crop area's gestures. One finger that starts on a corner handle (within [reach]) moves that corner; one that
 * starts inside the box moves the box. Each gives [onEdit] the edit from where the drag started, so the box follows
 * the finger exactly. Two fingers give [onPinch] how many times further apart they are, and where the middle of them
 * was and is; [onDoubleTap] gets a double-tap's spot. Neither of those changes the crop: what the first finger had
 * done to it is undone.
 */
internal suspend fun PointerInputScope.detectCropGestures(
    reach: Float,
    edit: () -> CropEdit,
    placement: () -> Placement,
    onEdit: (CropEdit) -> Unit,
    onPinch: (by: Float, from: Offset, to: Offset) -> Unit,
    onDoubleTap: (Offset) -> Unit,
) {
    var lastTap: Tap? = null
    awaitEachGesture {
        val down = awaitFirstDown()
        down.consume()
        val start = edit()
        val where = placement()
        val grip = gripAt(down.position, start.crop, where, reach)
        val before = lastTap?.takeIf { isSecondTap(it, down) }?.before
        lastTap = null
        var still = true
        while (true) {
            val event = awaitPointerEvent()
            if (event.pressed > 1) {
                if (grip != null) onEdit(start)
                pinch(onPinch)
                break
            }
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) {
                if (still && change.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis) {
                    if (before == null) {
                        lastTap = Tap(change.position, change.uptimeMillis, start)
                    } else {
                        onEdit(before)
                        onDoubleTap(change.position)
                    }
                }
                break
            }
            change.consume()
            val moved = change.position - down.position
            if (moved.getDistance() > viewConfiguration.touchSlop) still = false
            if (grip != null) onEdit(start.dragged(grip, moved / where.scale))
        }
    }
}

/** Whether [down] comes soon enough after [first], and near enough to it, to be a double-tap's second tap. */
private fun AwaitPointerEventScope.isSecondTap(first: Tap, down: PointerInputChange) =
    down.uptimeMillis - first.upMillis <= viewConfiguration.doubleTapTimeoutMillis &&
        (down.position - first.at).getDistance() <= DOUBLE_TAP_REACH.toPx()

/** Two fingers or more, until fewer are left. */
private suspend fun AwaitPointerEventScope.pinch(onPinch: (by: Float, from: Offset, to: Offset) -> Unit) {
    while (true) {
        val event = awaitPointerEvent()
        if (event.pressed < 2) break
        onPinch(event.calculateZoom(), event.calculateCentroid(useCurrent = false), event.calculateCentroid(useCurrent = true))
        event.changes.forEach { it.consume() }
    }
}

private val PointerEvent.pressed get() = changes.count { it.pressed }

private fun CropEdit.dragged(grip: Grip, by: Offset) = when (grip) {
    is Grip.Handle -> dragCorner(grip.corner, by.x.toDouble(), by.y.toDouble())
    Grip.Inside -> moveBy(by.x.toDouble(), by.y.toDouble())
}

/** The corner handle within [reach] of [point] (the nearest), else the box if [point] is inside it, else none. */
private fun gripAt(point: Offset, crop: Box, placement: Placement, reach: Float): Grip? {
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
