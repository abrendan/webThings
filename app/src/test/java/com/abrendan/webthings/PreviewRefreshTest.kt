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
}
