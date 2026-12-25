package com.abrendan.webthings

import org.junit.Assert.*
import org.junit.Test

class SnapshotApiTest {
    class Android17 {
        fun getTaskSnapshotManager()=Manager()
    }
    class Manager {
        fun getTaskSnapshot(id:Int,last:Long,resolution:Int):Snapshot {
            assertEquals(72,id);assertEquals(-1L,last)
            return Snapshot(resolution)
        }
    }
    class Snapshot(val resolution:Int,val real:Boolean=true){
        var closed=false
        var wrapped=false
        fun isRealSnapshot()=real
        fun wrapToBitmap():String { check(!closed); wrapped=true; return "thumbnail" }
        fun closeBuffer(){closed=true}
        fun getHardwareBuffer():Nothing=error("Android 17 removed direct buffers")
    }
    class Android14 {
        fun getTaskSnapshot(id:Int,low:Boolean,capture:Boolean):String {check(!capture);return "$id:$low"}
    }
    class Android15 {
        fun getTaskSnapshot(id:Int,low:Boolean):String="$id:$low"
    }
    @Test fun splitServiceAndBitmapLifetime(){
        val api=SnapshotApi(Android17::class.java,Android17())
        for(low in listOf(true,false)) {
            val snapshot=api.read(72,low) as Snapshot
            assertEquals(if(low) 2 else 1,snapshot.resolution)
            assertEquals("thumbnail",modernSnapshot(snapshot){check(!snapshot.closed); it})
            assertTrue(snapshot.closed)
        }
    }
    @Test fun protectedPreviewNeverWrapped(){
        val snapshot=Snapshot(1,false)
        assertNull(modernSnapshot(snapshot){it});assertFalse(snapshot.wrapped);assertTrue(snapshot.closed)
    }
    @Test fun closeOnFailure(){
        val snapshot=Snapshot(1)
        assertTrue(runCatching {modernSnapshot<Unit>(snapshot){error("encode")}}.isFailure)
        assertTrue(snapshot.closed)
    }
    @Test fun directService(){
        assertEquals("44:true",SnapshotApi(Android14::class.java,Android14()).read(44,true))
        assertEquals("12:false",SnapshotApi(Android15::class.java,Android15()).read(12,false))
    }
}
