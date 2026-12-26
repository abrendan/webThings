package com.abrendan.webthings

import org.junit.Assert.*
import org.junit.Test

class ModeRulesTest {
    @Test fun squareAndTallPullDistances(){
        for((h,d) in listOf(720f to 2f,720f to 2.5f,1024f to 2.75f,2400f to 3f)){
            val maximum=pullRange(h,d)
            assertTrue(maximum<h*.5f)
            assertNull(pullAction(0f,5*d,h,d){true})
            assertEquals(Shortcut.HOME,pullAction(0f,maximum*.55f,h,d){true})
            assertEquals(Shortcut.HOME,pullAction(0f,maximum,h,d){true})
            assertEquals(Shortcut.SWITCH,pullAction(-80*d,0f,h,d){true})
            assertNull(pullAction(80*d,0f,h,d){false})
            assertEquals(Shortcut.HOME,pullAction(0f,h,h,d){true})
            assertNull(pullAction(0f,h,h,d){it!=Shortcut.HOME})
            assertNull(waveIndex(20f,720,1f,d));assertNull(waveIndex(-1f,720,200f,d))
            for(i in 0..4)assertEquals(i,waveIndex((i+.5f)*144,720,80*d,d))
        }
        assertEquals(0f,snap(0f),.001f);assertEquals(1f,snap(1f),.001f)
    }
    @Test fun frontCardAndGroupsSurviveReordering(){
        val a=TaskKey(1,"a");val b=TaskKey(2,"b");val c=TaskKey(3,"c")
        val order=CardOrder();order.sync(listOf(a,b,c));order.move(c,-1)
        assertEquals(listOf(a,c,b),order.sync(listOf(b,c,a)))
        order.join(a,b);assertEquals(listOf(b,c),order.visible(b,true))
        assertEquals(listOf(a,c,b),order.visible(b,false))
        order.join(b,c);assertEquals(listOf(c),order.visible(c,true));order.detach(a)
        assertEquals(2,order.visible(a,true).size);order.sync(listOf(c,a))
        assertEquals(listOf(c),order.members(c));assertEquals(listOf(a,c),order.visible(null,true))
    }
    class Fourteen {fun takeTaskSnapshot(id:Int,update:Boolean)="$id:$update"}
    class Seventeen {fun getTaskSnapshotManager()=Manager()}
    class Manager {
        fun getTaskSnapshot(id:Int,last:Long,res:Int)="$id:$last:$res"
        fun takeTaskSnapshot(id:Int,update:Boolean,low:Boolean,decor:Boolean)="$id:$update:$low:$decor"
    }
    @Test fun policyAwareGesturePreviewPaths(){
        assertEquals("3:true",SnapshotApi(Fourteen::class.java,Fourteen()).gesture(3))
        assertEquals("4:true:false:false",SnapshotApi(Seventeen::class.java,Seventeen()).gesture(4))
    }
}
