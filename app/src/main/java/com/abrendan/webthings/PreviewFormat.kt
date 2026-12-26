package com.abrendan.webthings

import java.io.DataInputStream
import java.io.DataOutputStream

internal data class PreviewFrame(val reason:String, val bytes:ByteArray=byteArrayOf()) {
    fun write(out:DataOutputStream){
        out.writeUTF(reason); out.writeInt(bytes.size); out.write(bytes)
    }
    companion object {
        fun read(input:DataInputStream):PreviewFrame {
            val reason=input.readUTF()
            val size=input.readInt(); require(size in 0..1048576)
            return PreviewFrame(reason,ByteArray(size).also { input.readFully(it) })
        }
    }
}

// The first task may be listed before the Home transition has published its
// snapshot. Only re-read Android's cache, never capture another foreground app.
internal fun PreviewFrame.pendingHomeFrame()=bytes.isEmpty() && reason in setOf(
    "No snapshot","Missing bitmap","Missing buffer","Buffer read failed","Encoding failed")

internal fun retryHomeFrame(key:TaskKey,first:PreviewFrame,wait:(Long)->Unit,
                           latest:()->TaskKey?,read:(Int)->PreviewFrame):PreviewFrame {
    var result=first
    for(delay in listOf(140L,330L,730L,1100L)){
        if(!result.pendingHomeFrame())break
        wait(delay)
        if(latest()!=key)return PreviewFrame("Task changed")
        result=read(key.number)
    }
    return result
}
