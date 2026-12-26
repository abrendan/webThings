package com.abrendan.webthings

import org.junit.Assert.*
import org.junit.Test

class PreviewRefreshTest {
    @Test fun dismissAndStreamNeverReplaceSurvivorWithLoading() {
        val gone=RootCard(TaskKey(1,"same"),status="Ready")
        val next=RootCard(TaskKey(2,"same"),status="Ready")
        val added=RootCard(TaskKey(3,"same"))
        val loading=RootCard(next.key)
        val updated=mergePreviews(listOf(gone,next),listOf(loading,added))
        assertEquals(2,updated.size);assertSame(next,updated.first());assertSame(added,updated.last())
        val another=mergePreviews(updated,listOf(added,loading))
        assertSame(next,another.last())
        for(reason in listOf("Ready","Private or placeholder","No snapshot","Access denied")) {
            val final=RootCard(next.key,status=reason)
            assertSame(final,mergePreviews(another,listOf(final)).single())
        }
        val reused=RootCard(TaskKey(2,"other"))
        assertSame(reused,mergePreviews(updated,listOf(reused)).single())
    }
    @Test fun newestFrameCanArriveAfterHomeSettles(){
        val key=TaskKey(11,"test.app")
        val waits=mutableListOf<Long>()
        val ready=retryHomeFrame(key,PreviewFrame("No snapshot"),{waits.add(it)},{key}) {id->
            assertEquals(key.number,id)
            if(waits.size<3)PreviewFrame("Missing buffer") else PreviewFrame("Ready",byteArrayOf(1))
        }
        assertEquals("Ready",ready.reason);assertEquals(3,waits.size)
        assertTrue(waits.sum()>1000L)
    }
    @Test fun neverRetryDeniedOrCrossTask(){
        val key=TaskKey(11,"test.app")
        for(reason in listOf("Access denied","Private or placeholder")){
            val frame=PreviewFrame(reason)
            assertSame(frame,retryHomeFrame(key,frame,{fail()},{key}){error("private")})
        }
        val result=retryHomeFrame(key,PreviewFrame("Missing bitmap"),{},{TaskKey(11,"other")}){error("wrong task")}
        assertEquals("Task changed",result.reason)
        var attempts=0
        retryHomeFrame(key,PreviewFrame("No snapshot"),{},{key}){attempts++;PreviewFrame("No snapshot")}
        assertEquals(4,attempts)
    }
}
