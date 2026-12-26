package com.abrendan.webthings

import org.junit.Assert.*
import org.junit.Test

class LayoutTest {
    @Test fun squareAndPortrait() {
        for ((w,h) in listOf(240 to 240,320 to 320,360 to 360,480 to 480,412 to 900)) {
            for (scale in 1..3) {
                val width=w*scale
                val dock=dockIconDp(w,h)
                assertTrue(dock*5<=w)
                val height=(h-28-20-(dock+10)-48)*scale
                val grid=Layout(width,height,scale.toFloat())
                assertEquals(3,grid.columns)
                assertTrue(grid.cellWidth*grid.columns<=width)
                assertTrue(grid.cellHeight*grid.rows<=height)
                assertTrue(grid.iconSize+22*scale<=grid.cellHeight)
                assertTrue(grid.cardWidth<width && grid.cardHeight<=height)
                val apps=(1..137).toList()
                assertEquals(apps,apps.chunked(grid.capacity).flatten())
            }
        }
    }
    @Test fun foldAndResize(){
        assertFalse(tabletWindow(390,840));assertFalse(tabletWindow(840,390))
        assertFalse(tabletWindow(540,540));assertTrue(tabletWindow(600,600))
        for((w,h) in listOf(768 to 810,1024 to 768,768 to 1024)){
            val layout=Layout(w,h-160,1f,tabletWindow(w,h))
            assertTrue(layout.columns>=5 && layout.cardWidth<=w*.56f)
            assertTrue(layout.cardHeight<=h-160)
        }
        assertEquals(4,Layout(720,400,2f,false,4).columns)
        assertEquals(5,Layout(720,400,2f,false,8).columns)
    }
}
