package com.abrendan.webthings

import org.junit.Assert.*
import org.junit.Test

class DockSlotsTest {
    private val initial=DockSlots.defaults
    @Test fun replaceSwapAndMoveToEmptySlot(){
        val pinned=DockSlots.drop(initial,"app",null,2)
        assertEquals(listOf("@0","@1","app","@3"),pinned)
        val swapped=DockSlots.drop(pinned,"@0",0,2)
        assertEquals(listOf("app","@1","@0","@3"),swapped)
        val deleted=swapped.toMutableList().apply {this[1]=DockSlots.EMPTY}
        assertEquals(listOf("","app","@0","@3"),DockSlots.drop(deleted,"app",0,1))
        assertEquals(listOf("@0","@1","@2","@3"),initial)
    }
    @Test fun reservedArrowAndInvalidDropsCannotModifyDock(){
        for(slot in listOf(-1,4,5)) assertEquals(initial,DockSlots.drop(initial,"app",null,slot))
        assertEquals(initial,DockSlots.drop(initial,"wrong",1,2))
        assertEquals(initial,DockSlots.drop(initial,"",null,1))
    }
    @Test fun sameAppFromDrawerSwapsInsteadOfDuplicating(){
        val pinned=DockSlots.drop(initial,"app",null,3)
        assertEquals(listOf("@0","app","@2","@1"),DockSlots.drop(pinned,"app",null,1))
    }
}
