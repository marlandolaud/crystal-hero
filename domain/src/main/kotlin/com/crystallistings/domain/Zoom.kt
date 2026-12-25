package com.crystallistings.domain

import kotlin.math.max
import kotlin.math.min

/** How far the full-screen viewer zooms in. */
private const val MAX_SCALE = 5.0

/**
 * A picture shown full screen: fitted to the view, then zoomed by [scale] (1 is fitted) and moved by [x] and [y] from
 * the centre, in view pixels. It never moves so far that a gap opens between its edge and the screen's.
 */
class Zoom private constructor(
    val scale: Double,
    val x: Double,
    val y: Double,
    /** The picture's size once fitted, before zooming. */
    private val fittedWidth: Double,
    private val fittedHeight: Double,
    private val viewWidth: Double,
    private val viewHeight: Double,
) {
    /** Zoomed [by] times more (a pinch) and moved by [dx] and [dy] (a drag), kept between fitted and [MAX_SCALE]. */
    fun changed(by: Double, dx: Double, dy: Double): Zoom {
        val zoomed = (scale * by).coerceIn(1.0, MAX_SCALE)
        val spareX = spare(fittedWidth * zoomed, viewWidth)
        val spareY = spare(fittedHeight * zoomed, viewHeight)
        return Zoom(
            zoomed,
            within(x + dx, spareX),
            within(y + dy, spareY),
            fittedWidth, fittedHeight, viewWidth, viewHeight,
        )
    }

    companion object {
        /** A [pictureWidth]×[pictureHeight] picture fitted whole into a [viewWidth]×[viewHeight] view, centred. */
        fun fit(pictureWidth: Double, pictureHeight: Double, viewWidth: Double, viewHeight: Double): Zoom {
            val fit = min(viewWidth / pictureWidth, viewHeight / pictureHeight)
            return Zoom(1.0, 0.0, 0.0, pictureWidth * fit, pictureHeight * fit, viewWidth, viewHeight)
        }

        /** [offset] kept within [spare] each way; a centred picture is at 0, never -0. */
        private fun within(offset: Double, spare: Double) = if (spare == 0.0) 0.0 else offset.coerceIn(-spare, spare)

        /** How far a [shown]-long side can move each way and still cover a [view]-long screen: none if it fits. */
        private fun spare(shown: Double, view: Double) = max(0.0, (shown - view) / 2)
    }
}
