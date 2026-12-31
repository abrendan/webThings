package com.abrendan.webthings

import org.junit.Assert.*
import org.junit.Test

class GridSlotsTest {
    @Test fun gapsSurviveSavingAndTrailingOnesDoNot(){
        val slots=listOf("a",null,null,"b")
        assertEquals("a|-|-|b",GridSlots.encode(slots+listOf(null,null)))
        assertEquals(slots,GridSlots.decode("a|-|-|b|-"))
        assertEquals(listOf("a","b"),GridSlots.decode("a|b"))
        assertEquals(emptyList<String>(),GridSlots.decode(""))
    }
    @Test fun moveSwapsOrFillsAnyCell(){
        assertEquals(listOf("b","a"),GridSlots.move(listOf("a","b"),0,1))
        assertEquals(listOf(null,"b",null,null,"a"),GridSlots.move(listOf("a","b"),0,4))
        assertEquals(listOf("b","a"),GridSlots.move(listOf(null,"a",null,"b"),3,0))
        assertEquals(listOf("a"),GridSlots.move(listOf("a"),5,0))
    }
    @Test fun choosingKeepsArrangement(){
        assertEquals(listOf(null,"b","c"),GridSlots.select(listOf("a","b"),listOf("b","c")))
        assertEquals(listOf("c","b"),GridSlots.add(listOf(null,"b"),"c"))
        assertEquals(listOf("a"),GridSlots.remove(listOf("a","b"),"b"))
    }
}
