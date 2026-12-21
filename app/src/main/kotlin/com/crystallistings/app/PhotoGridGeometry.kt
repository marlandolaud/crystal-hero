package com.crystallistings.app

import kotlin.math.floor

/**
 * The position (0 for the first) of the grid cell under ([x], [y]) in a grid [width] wide of square cells,
 * [columns] to a row with [gap] between them, holding [count] items. A gap counts as the cell before it, and
 * a point off the grid as the nearest cell, so a drag always has somewhere to drop.
 */
internal fun gridIndexAt(x: Float, y: Float, width: Float, gap: Float, columns: Int, count: Int): Int {
    val stride = (width - gap * (columns - 1)) / columns + gap
    val column = floor(x / stride).toInt().coerceIn(0, columns - 1)
    val row = floor(y / stride).toInt().coerceAtLeast(0)
    return minOf(row * columns + column, count - 1)
}

/**
 * The position of the tile under ([x], [y]) in the same grid as [gridIndexAt], or null if there is none
 * there: a gap, an empty cell after the last photo, or off the grid. Where a drag may start.
 */
internal fun tileAt(x: Float, y: Float, width: Float, gap: Float, columns: Int, count: Int): Int? {
    val cell = (width - gap * (columns - 1)) / columns
    val stride = cell + gap
    val column = floor(x / stride).toInt()
    val row = floor(y / stride).toInt()
    val onTile = x >= 0 && y >= 0 && column < columns && x - column * stride <= cell && y - row * stride <= cell
    val index = row * columns + column
    return if (onTile && index < count) index else null
}
