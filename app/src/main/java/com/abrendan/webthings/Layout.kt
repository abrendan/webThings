package com.abrendan.webthings

import kotlin.math.roundToInt

internal fun dockIconDp(w:Int,h:Int)=(minOf(w,h)*.145f).roundToInt().coerceIn(40,74)
// Measurements are in pixels after system insets and the two fixed bars.
class Layout(val width: Int, val height: Int, density: Float, val tablet:Boolean=false, preferred:Int=0) {
    private val automatic=if(tablet)(width/(112*density)).toInt().coerceIn(5,10) else if(width<195*density)2 else 3
    val columns=if(preferred in 2..8)minOf(preferred,(width/(68*density)).toInt().coerceAtLeast(2)) else automatic
    val rows = (height / (92 * density)).toInt().coerceIn(1, 6)
    val capacity = columns * rows
    val cellWidth = width / columns
    val cellHeight = height / rows
    val iconSize = minOf((56 * density).toInt(), cellWidth * 2 / 3, cellHeight * 3 / 5)
    val cardWidth = if(tablet)minOf(width*55/100,height*115/100) else minOf(width * 68 / 100, height * 9 / 10)
    val cardHeight = if(tablet)minOf(height*81/100,cardWidth*14/10) else minOf(height * 86 / 100, cardWidth * 14 / 10)
}

internal fun tabletWindow(w:Int,h:Int)=minOf(w,h)>=600
