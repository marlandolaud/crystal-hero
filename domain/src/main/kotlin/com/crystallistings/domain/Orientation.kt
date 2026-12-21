package com.crystallistings.domain

/** A point on a photo, in pixels from its top-left corner. */
data class Point(val x: Double, val y: Double)

/** A photo's size in pixels. */
data class Size(val width: Int, val height: Int)

private const val TURNS = 4

/**
 * How a photo's pixels are turned and mirrored: first [mirrored] left to right (if so), then turned
 * [quarterTurns] quarter turns clockwise (0 to 3).
 */
@ConsistentCopyVisibility
data class Orientation private constructor(val quarterTurns: Int, val mirrored: Boolean) {
    /** Where the point ([x], [y]) of a [width]×[height] photo ends up. */
    fun map(x: Double, y: Double, width: Int, height: Int): Point {
        var point = if (mirrored) Point(width - x, y) else Point(x, y)
        var size = Size(width, height)
        repeat(quarterTurns) {
            point = Point(size.height - point.y, point.x)
            size = Size(size.height, size.width)
        }
        return point
    }

    /** The size a [width]×[height] photo has once oriented. */
    fun size(width: Int, height: Int): Size =
        if (quarterTurns % 2 == 0) Size(width, height) else Size(height, width)

    /** This orientation, then [next]. */
    fun then(next: Orientation): Orientation {
        // Mirroring after a turn is the same as mirroring first and turning the other way.
        val turns = if (next.mirrored) next.quarterTurns - quarterTurns else next.quarterTurns + quarterTurns
        return of(turns, mirrored != next.mirrored)
    }

    /** The orientation that undoes this one. */
    fun inverse(): Orientation = of(if (mirrored) quarterTurns else -quarterTurns, mirrored)

    companion object {
        /** Turned [quarterTurns] clockwise (any number, counted modulo four), after mirroring if [mirrored]. */
        operator fun invoke(quarterTurns: Int = 0, mirrored: Boolean = false): Orientation = of(quarterTurns, mirrored)

        // Named, so it isn't taken for the constructor inside the class.
        private fun of(quarterTurns: Int, mirrored: Boolean) = Orientation(Math.floorMod(quarterTurns, TURNS), mirrored)

        val Upright = Orientation()

        /**
         * What puts upright a photo saved with EXIF orientation [tag] (1 to 8). Anything else, or none, is
         * taken as upright.
         */
        @Suppress("MagicNumber") // EXIF's own numbering.
        fun fromExif(tag: Int): Orientation = when (tag) {
            2 -> Orientation(0, mirrored = true)
            3 -> Orientation(2)
            4 -> Orientation(2, mirrored = true)
            5 -> Orientation(3, mirrored = true)
            6 -> Orientation(1)
            7 -> Orientation(1, mirrored = true)
            8 -> Orientation(3)
            else -> Upright
        }
    }
}
