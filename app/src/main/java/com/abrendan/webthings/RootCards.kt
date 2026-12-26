package com.abrendan.webthings

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import java.io.*
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

internal data class RootCard(val key:TaskKey, val image:Bitmap?=null, val status:String="Loading")

/** All preview bytes travel by private pipes, never shared storage. */
internal class RootCards(apk:String) {
    private val main=Handler(Looper.getMainLooper())
    private val io=Executors.newSingleThreadExecutor()
    private val watchdog=Executors.newSingleThreadScheduledExecutor()
    private val command="CLASSPATH='${apk.replace("'", "'\\''")}' /system/bin/app_process /system/bin com.abrendan.webthings.TaskReader"
    @Volatile private var serial=0
    @Volatile private var active:Process?=null
    fun cancel(){ serial++; active?.destroyForcibly() }
    fun shutdown(){ cancel(); io.shutdownNow(); watchdog.shutdownNow() }

    fun execute(action:String,target:TaskKey?=null,fail:()->Unit,update:(List<RootCard>)->Unit) {
        cancel()
        val ticket=serial
        fun deliver(block:()->Unit){ main.post { if(ticket==serial) block() } }
        io.execute {
            if(ticket!=serial) return@execute
            try {
                val process=ProcessBuilder("su","-c",command).redirectError(ProcessBuilder.Redirect.to(File("/dev/null"))).start()
                active=process
                try {
                    if(ticket!=serial) return@execute
                    val cutoff=watchdog.schedule({process.destroyForcibly(); Unit},30,TimeUnit.SECONDS)
                    try {
                        DataOutputStream(process.outputStream).use { out ->
                            out.writeInt(android.os.Process.myUid()/100000)
                            out.writeUTF(action)
                            if(target!=null){out.writeInt(target.number);out.writeUTF(target.pkg)}
                        }
                        DataInputStream(BufferedInputStream(process.inputStream)).use { input ->
                            check(input.readInt()==0x57543132)
                            if(target!=null){
                                check(input.readBoolean()); deliver { update(emptyList()) }
                            } else {
                                val count=input.readInt(); check(count in 0..24)
                                val cards=MutableList(count) { RootCard(TaskKey(input.readInt(),input.readUTF())) }
                                fun emit(){ val snapshot=cards.toList(); deliver { update(snapshot) } }
                                fun bind(i:Int,frame:PreviewFrame){
                                    val bytes=frame.bytes
                                    val image=if(bytes.isEmpty()) null else BitmapFactory.decodeByteArray(bytes,0,bytes.size)
                                    val reason=if(image==null && bytes.isNotEmpty()) "Decode failed" else frame.reason
                                    cards[i]=cards[i].copy(image=image,status=reason)
                                }
                                for(i in cards.indices){
                                    if(ticket!=serial) break
                                    bind(i,PreviewFrame.read(input))
                                    if(i+1<count && (i==2 || i==5 || i==11)) emit()
                                }
                                emit()
                                if(action=="list" && ticket==serial && cards.firstOrNull()?.status=="Loading"){
                                    // The visible deck is already populated. Patch just the late frame.
                                    val late=runCatching {PreviewFrame.read(input)}.getOrElse {PreviewFrame("No snapshot")}
                                    bind(0,late);emit()
                                }
                            }
                        }
                    } finally { cutoff.cancel(false) }
                } finally { process.destroy(); active=null }
            } catch(_:Exception) { deliver(fail) }
        }
    }
}

// A streamed list arrives before its frames. Never match by position or retain
// a preview after a terminal response, including private/placeholder frames.
internal fun mergePreviews(previous:List<RootCard>,incoming:List<RootCard>):List<RootCard> {
    val byTask=previous.associateBy { it.key }
    return incoming.map { card ->
        if(card.status=="Loading" && card.image==null) byTask[card.key] ?: card else card
    }
}
