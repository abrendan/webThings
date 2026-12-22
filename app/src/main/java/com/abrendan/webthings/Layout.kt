package com.abrendan.webthings

import kotlin.math.roundToInt

internal fun dockIconDp(w:Int,h:Int)=(minOf(w,h)*.145f).roundToInt().coerceIn(40,74)
// Measurements are in pixels after system insets and the two fixed bars.
class Layout(val width: Int, val height: Int, density: Float) {
    val columns = if (width < 195 * density) 2 else 3
    val rows = (height / (92 * density)).toInt().coerceIn(1, 6)
    val capacity = columns * rows
    val cellWidth = width / columns
    val cellHeight = height / rows
    val iconSize = minOf((56 * density).toInt(), cellWidth * 2 / 3, cellHeight * 3 / 5)
    val cardWidth = minOf(width * 68 / 100, height * 9 / 10)
    val cardHeight = minOf(height * 86 / 100, cardWidth * 14 / 10)
}
