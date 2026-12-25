package com.abrendan.webthings

import org.junit.Assert.*
import org.junit.Test

class CardRulesTest {
    @Test fun dockBeatsDismissAndPaging() {
        for (card in listOf(false,true)) {
            assertEquals(Drag.TRAY,dragFor(true,card,0f,-60f))
            assertEquals(Drag.TRAY,dragFor(true,card,25f,-10f))
        }
        assertEquals(Drag.CARD,dragFor(false,true,3f,-50f))
        assertEquals(Drag.TRAY,dragFor(false,false,3f,-50f))
        assertEquals(Drag.PAGE,dragFor(false,true,80f,-20f))
    }
    @Test fun onlyStandardTasksFromSameProfile() {
        assertTrue(eligibleTask(10,10,1,73,"org.example"))
        assertFalse(eligibleTask(10,0,1,73,"org.example"))
        assertFalse(eligibleTask(10,10,2,73,"org.example"))
        assertFalse(eligibleTask(10,10,1,73,"com.abrendan.webthings"))
        assertFalse(eligibleTask(10,10,1,-1,"org.example"))
        assertNotEquals(TaskKey(9,"app"),TaskKey(9,"other"))
    }
}
