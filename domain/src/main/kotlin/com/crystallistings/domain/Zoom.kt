package com.crystallistings.domain

import kotlin.math.max
import kotlin.math.min

/** How far a picture zooms in. */
private const val MAX_SCALE = 5.0

/** How far a double-tap zooms in. */
private const val DOUBLE_TAP_SCALE = 2.5

/** Zoomed less than this (by two fingers that wobbled, say) a picture still looks fitted. */
private const val LOOKS_ZOOMED = 1.05

/**
 * A picture in the full-screen viewer or the crop editor: fitted to the view, then zoomed by [scale] (1 is fitted)
 * and moved by [x] and [y] from the centre, in view pixels. It always covers its bounds: the view, or in the crop
 * editor, where it was when fitted. A side too short for that stays centred.
 */
class Zoom private constructor(
    val scale: Double,
    val x: Double,
    val y: Double,
    /** The picture's size once fitted, before zooming. */
    private val fittedWidth: Double,
    private val fittedHeight: Double,
    /** The size of its bounds. */
    private val boundsWidth: Double,
    private val boundsHeight: Double,
) {
    /** The picture's width as shown, zoomed, in view pixels. */
    val width: Double get() = fittedWidth * scale

    /** The picture's height as shown, zoomed, in view pixels. */
    val height: Double get() = fittedHeight * scale

    /** Zoomed [by] times more (a pinch) and moved by [dx] and [dy] (a drag), kept between fitted and [MAX_SCALE]. */
    fun changed(by: Double, dx: Double, dy: Double): Zoom = at(limited(scale * by), x + dx, y + dy)

    /**
     * Zoomed [by] times more by fingers that moved from ([fromX], [fromY]) to ([toX], [toY]), points from the centre
     * of the view: what was between them stays between them, as far as the limits of [changed] allow.
     */
    fun pinched(by: Double, fromX: Double, fromY: Double, toX: Double, toY: Double): Zoom {
        val zoomed = limited(scale * by)
        val grown = zoomed / scale
        return at(zoomed, toX + (x - fromX) * grown, toY + (y - fromY) * grown)
    }

    /** Fitted, zoomed in on the point ([atX], [atY]) from the centre of the view; zoomed already, fitted again. */
    fun doubleTapped(atX: Double, atY: Double): Zoom =
        if (scale > LOOKS_ZOOMED) at(1.0, 0.0, 0.0) else pinched(DOUBLE_TAP_SCALE / scale, atX, atY, atX, atY)

    private fun limited(scale: Double) = scale.coerceIn(1.0, MAX_SCALE)

    /** This picture zoomed by [scale] and as near ([x], [y]) as its edges allow. */
    private fun at(scale: Double, x: Double, y: Double) = Zoom(
        scale,
        within(x, spare(fittedWidth * scale, boundsWidth)),
        within(y, spare(fittedHeight * scale, boundsHeight)),
        fittedWidth, fittedHeight, boundsWidth, boundsHeight,
    )

    companion object {
        /** A [pictureWidth]×[pictureHeight] picture fitted whole into a [viewWidth]×[viewHeight] view, centred. */
        fun fit(pictureWidth: Double, pictureHeight: Double, viewWidth: Double, viewHeight: Double): Zoom {
            val fit = min(viewWidth / pictureWidth, viewHeight / pictureHeight)
            return Zoom(1.0, 0.0, 0.0, pictureWidth * fit, pictureHeight * fit, viewWidth, viewHeight)
        }

        /**
         * The same, with [margin] kept clear all round, but zoomed, each edge can come in as far as where it was when
         * fitted: what she pinches never slips from between her fingers, and there is always room around a corner.
         */
        fun fitInside(
            pictureWidth: Double,
            pictureHeight: Double,
            viewWidth: Double,
            viewHeight: Double,
            margin: Double,
        ): Zoom {
            val fitted = fit(pictureWidth, pictureHeight, viewWidth - 2 * margin, viewHeight - 2 * margin)
            return fit(fitted.width, fitted.height, fitted.width, fitted.height)
        }

        /** [offset] kept within [spare] each way; a centred picture is at 0, never -0. */
        private fun within(offset: Double, spare: Double) = if (spare == 0.0) 0.0 else offset.coerceIn(-spare, spare)

        /** How far a [shown]-long side can move each way and still cover a [view]-long bound: none if it fits. */
        private fun spare(shown: Double, view: Double) = max(0.0, (shown - view) / 2)
    }
}
