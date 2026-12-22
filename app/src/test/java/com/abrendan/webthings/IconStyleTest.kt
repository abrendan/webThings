package com.abrendan.webthings

import org.junit.Assert.*
import org.junit.Test

class IconStyleTest {
    @Test fun defaultAlwaysBypassesPack() {
        for (slot in listOf(null,0,1,2,3)) {
            assertNull(Motif.select(false,"com.android.dialer","Phone",slot))
            assertNull(Motif.select(false,"com.example.app","Unlisted",slot))
        }
    }
    @Test fun matchRolesAndKeepUnlistedAppsRecognizable() {
        assertEquals(Motif.DATE,Motif.select(true,"app","Work",3))
        assertEquals(Motif.CAMERA,Motif.select(true,"com.android.camera","Photo tool"))
        assertEquals(Motif.MAIL,Motif.select(true,"example","GMAIL"))
        assertEquals(Motif.FRAME,Motif.select(true,"example","Phone repair"))
        for (motif in Motif.entries.filterNot { it==Motif.FRAME }) {
            assertEquals(motif,Motif.select(true,"test",motif.aliases.substringBefore(' ')))
        }
    }
}
