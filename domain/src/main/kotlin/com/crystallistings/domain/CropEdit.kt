package com.crystallistings.domain

import kotlin.math.abs

/** A rectangle on a photo, in pixels from its top-left corner. */
data class Box(val left: Double, val top: Double, val right: Double, val bottom: Double) {
    val width get() = right - left
    val height get() = bottom - top
}

/** A rectangle of whole pixels in a photo's file, from [left] and [top] up to (not including) [right] and [bottom]. */
data class PixelBox(val left: Int, val top: Int, val right: Int, val bottom: Int)

/** What Save does to the file: cut [source] out of its pixels, then turn and mirror that by [orientation]. */
data class Cut(val source: PixelBox, val orientation: Orientation)

/** The crop box's shape: free, or locked to [width]:[height]. */
enum class AspectPreset(val label: String, private val width: Int, private val height: Int) {
    Free("Free", 0, 0),
    Square("1:1", 1, 1),
    Portrait("4:5", 4, 5),
    Classic("3:4", 3, 4),
    ;

    /** Width over height; only for a locked preset. */
    internal val ratio get() = width.toDouble() / height
}

/** One of the crop box's corner handles. */
enum class Corner(val left: Boolean, val top: Boolean) {
    TopLeft(true, true),
    TopRight(false, true),
    BottomLeft(true, false),
    BottomRight(false, false),
}

/** The crop box's shorter side is never less than this part of the photo's shorter side. */
private const val MIN_CROP = 0.1

/**
 * One photo in the crop editor. The photo's file holds width×height pixels; [orientation] turns and mirrors
 * them into what she sees, [shown], over which [crop] is drawn.
 */
class CropEdit private constructor(
    private val width: Int,
    private val height: Int,
    /** How the file's pixels are shown: its EXIF orientation, then her rotations and flips. */
    val orientation: Orientation,
    val crop: Box,
    val preset: AspectPreset,
    private val start: Orientation,
) {
    /** The photo's size as she sees it. */
    val shown: Size = orientation.size(width, height)

    /** Whether Save would change the file. */
    val edited: Boolean get() = orientation != start || crop != whole(shown)

    /** The crop box locked to [chosen]: the largest box of its shape, centred on the photo. Free keeps the box. */
    fun withPreset(chosen: AspectPreset): CropEdit =
        copy(preset = chosen, crop = if (chosen == AspectPreset.Free) crop else fitted(chosen, shown))

    /** The crop box moved by ([dx], [dy]), as far as the photo allows. */
    fun moveBy(dx: Double, dy: Double): CropEdit {
        val x = (crop.left + dx).coerceIn(0.0, shown.width - crop.width)
        val y = (crop.top + dy).coerceIn(0.0, shown.height - crop.height)
        return copy(crop = Box(x, y, x + crop.width, y + crop.height))
    }

    /**
     * The crop box with its [corner] handle dragged by ([dx], [dy]), the opposite corner staying put. It stays
     * on the photo and no smaller than [MIN_CROP] of it; with a preset it keeps its shape, following whichever
     * way the finger moved it more.
     */
    fun dragCorner(corner: Corner, dx: Double, dy: Double): CropEdit {
        val anchorX = if (corner.left) crop.right else crop.left
        val anchorY = if (corner.top) crop.bottom else crop.top
        val maxWidth = if (corner.left) anchorX else shown.width - anchorX
        val maxHeight = if (corner.top) anchorY else shown.height - anchorY
        val min = minOf(shown.width, shown.height) * MIN_CROP
        var w = if (corner.left) crop.width - dx else crop.width + dx
        var h = if (corner.top) crop.height - dy else crop.height + dy
        if (preset == AspectPreset.Free) {
            w = w.coerceIn(min, maxWidth)
            h = h.coerceIn(min, maxHeight)
        } else {
            val ratio = preset.ratio
            // Whichever side the finger moved more decides the size.
            w = if (abs(w - crop.width) >= abs(h - crop.height) * ratio) w else h * ratio
            w = w.coerceAtLeast(maxOf(min, min * ratio)).coerceAtMost(minOf(maxWidth, maxHeight * ratio))
            h = w / ratio
        }
        val left = if (corner.left) anchorX - w else anchorX
        val top = if (corner.top) anchorY - h else anchorY
        return copy(crop = Box(left, top, left + w, top + h))
    }

    /** The photo turned a quarter turn anticlockwise, the crop box with it (refitted, with a preset). */
    fun rotated(): CropEdit = turnedBy(Orientation(quarterTurns = -1))

    /** The photo mirrored left to right as she sees it, the crop box with it. */
    fun flipped(): CropEdit = turnedBy(Orientation(mirrored = true))

    /** Back to the photo as it was: upright, uncropped, Free. */
    fun reset(): CropEdit = of(width, height, start)

    /** What Save does to the file. */
    fun cut(): Cut {
        val box = crop.through(orientation.inverse(), shown)
        return Cut(
            PixelBox(
                // The box is on the photo, so rounding keeps it there.
                Math.round(box.left).toInt(),
                Math.round(box.top).toInt(),
                Math.round(box.right).toInt(),
                Math.round(box.bottom).toInt(),
            ),
            orientation,
        )
    }

    private fun turnedBy(step: Orientation): CropEdit {
        val turned = copy(orientation = orientation.then(step), crop = crop.through(step, shown))
        return if (preset == AspectPreset.Free) turned else turned.withPreset(preset)
    }

    private fun copy(
        orientation: Orientation = this.orientation,
        crop: Box = this.crop,
        preset: AspectPreset = this.preset,
    ) = CropEdit(width, height, orientation, crop, preset, start)

    companion object {
        /** A [width]×[height] photo saved with [exif] orientation, upright and uncropped. */
        fun of(width: Int, height: Int, exif: Orientation = Orientation.Upright): CropEdit =
            CropEdit(width, height, exif, whole(exif.size(width, height)), AspectPreset.Free, exif)

        /** The largest box of [preset]'s shape on a photo of [size], centred. */
        private fun fitted(preset: AspectPreset, size: Size): Box {
            val ratio = preset.ratio
            val w = minOf(size.width.toDouble(), size.height * ratio)
            val h = w / ratio
            val left = (size.width - w) / 2
            val top = (size.height - h) / 2
            return Box(left, top, left + w, top + h)
        }

        private fun whole(size: Size) = Box(0.0, 0.0, size.width.toDouble(), size.height.toDouble())
    }
}

/** This box on a photo of [size], once the photo is turned and mirrored by [orientation]. */
private fun Box.through(orientation: Orientation, size: Size): Box {
    val a = orientation.map(left, top, size.width, size.height)
    val b = orientation.map(right, bottom, size.width, size.height)
    return Box(minOf(a.x, b.x), minOf(a.y, b.y), maxOf(a.x, b.x), maxOf(a.y, b.y))
}
