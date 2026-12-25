package com.abrendan.webthings

import org.junit.Assert.*
import org.junit.Test
import java.io.*

class OverviewTest {
    @Test fun overviewAndFanOnSquareAndPortrait(){
        for(width in listOf(240,320,390,480)) {
            val columns=overviewColumns(width,100,24)
            assertTrue(columns in 2..4)
            assertEquals(1,overviewColumns(width,100,1))
            val classic=cardPose(0f,width,300,160,false)
            assertEquals(0f,classic.x,0f)
            assertEquals(0f,classic.rotation,0f)
            val stack=(0..3).map {cardPose(it.toFloat(),width,300,160,true)}
            for((top,back) in stack.zipWithNext()) {
                assertTrue(back.x<top.x && back.rotation<top.rotation && back.scale<top.scale)
            }
            assertEquals(0f,cardPose(-1f,width,300,160,true).alpha,0f)
        }
    }
    @Test fun previewFailureDoesNotHideNextImage(){
        val bytes=ByteArrayOutputStream()
        val image=ByteArray(67000){it.toByte()}
        DataOutputStream(bytes).use {
            PreviewFrame("Private or placeholder").write(it)
            PreviewFrame("Ready",image).write(it)
        }
        DataInputStream(ByteArrayInputStream(bytes.toByteArray())).use {
            assertEquals("Private or placeholder",PreviewFrame.read(it).reason)
            assertArrayEquals(image,PreviewFrame.read(it).bytes)
            assertEquals(0,it.available())
        }
    }
}
