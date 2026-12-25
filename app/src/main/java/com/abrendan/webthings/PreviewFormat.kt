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
