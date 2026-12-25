package com.abrendan.webthings

import android.app.ActivityManager
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.hardware.HardwareBuffer
import android.os.Bundle
import java.io.*

/** One request per process. Only the device's existing superuser manager can authorize this entry point. */
object TaskReader {
    private val api by lazy { Class.forName("android.app.IActivityTaskManager") }
    private val service by lazy { Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null) }
    private val integer = Integer.TYPE

    private fun tasks(user:Int):List<TaskKey> {
        val slice=api.getMethod("getRecentTasks",integer,integer,integer).invoke(service,48,0,user)!!
        val list=slice.javaClass.getMethod("getList").invoke(slice) as List<*>
        return list.filterIsInstance<ActivityManager.RecentTaskInfo>().mapNotNull { info ->
            val owner=info.javaClass.getField("userId").getInt(info)
            val type=info.javaClass.getMethod("getActivityType").invoke(info) as Int
            val pkg=(info.baseActivity ?: info.baseIntent.component)?.packageName ?: return@mapNotNull null
            val number=info.taskId
            if(eligibleTask(user,owner,type,number,pkg)) TaskKey(number,pkg) else null
        }.take(24)
    }

    // Use Android's existing Recents buffers only. Never request screen capture.
    private val snapshotMethod by lazy {
        api.methods.firstOrNull { it.name=="getTaskSnapshot" && it.parameterTypes.toList() in listOf(
            listOf(integer, java.lang.Boolean.TYPE), listOf(integer, java.lang.Boolean.TYPE, java.lang.Boolean.TYPE)) }
    }
    private fun preview(id:Int, low:Boolean):PreviewFrame {
        val method=snapshotMethod ?: return PreviewFrame("Unsupported Android API")
        val snapshot=(if(method.parameterCount==2) method.invoke(service,id,low)
            else method.invoke(service,id,low,false)) ?: return PreviewFrame("No snapshot")
        fun get(name:String)=snapshot.javaClass.getMethod(name).invoke(snapshot)
        val buffer=get("getHardwareBuffer") as? HardwareBuffer ?: return PreviewFrame("Missing buffer")
        buffer.use {
            if(get("isRealSnapshot")!=true || (buffer.usage and HardwareBuffer.USAGE_PROTECTED_CONTENT)!=0L) return PreviewFrame("Private or placeholder")
            val space=runCatching {get("getColorSpace") as? ColorSpace}.getOrNull()
            val hardware=runCatching { Bitmap.wrapHardwareBuffer(buffer,space) }.getOrNull()
                ?: Bitmap.wrapHardwareBuffer(buffer,null) ?: return PreviewFrame("Unsupported buffer")
            // Scaling a HARDWARE bitmap can create another GPU bitmap. Read it back once
            // before any resize or JPEG encoding, especially in a headless app_process.
            val pixels=try { hardware.copy(Bitmap.Config.ARGB_8888,false) } finally { hardware.recycle() }
                ?: return PreviewFrame("Buffer read failed")
            try {
                val scale=minOf(1f,600f/maxOf(pixels.width,pixels.height))
                val image=Bitmap.createScaledBitmap(pixels,(pixels.width*scale).toInt().coerceAtLeast(1),(pixels.height*scale).toInt().coerceAtLeast(1),true)
                try {
                    val bytes=ByteArrayOutputStream()
                    if(!image.compress(Bitmap.CompressFormat.JPEG,88,bytes) || bytes.size()==0) return PreviewFrame("Encoding failed")
                    return PreviewFrame("Ready",bytes.toByteArray())
                } finally { if(image!==pixels) image.recycle() }
            } finally { pixels.recycle() }
        }
    }
    private fun loadPreview(id:Int):PreviewFrame {
        var result=PreviewFrame("No snapshot")
        for(low in listOf(false,true)) {
            val frame=try { preview(id,low) } catch(e:Exception) {
                val cause=e.cause ?: e
                PreviewFrame(if(cause is SecurityException) "Access denied" else cause.javaClass.simpleName)
            } catch(_:LinkageError) { PreviewFrame("Unsupported Android API") }
            if(frame.bytes.isNotEmpty() || frame.reason in listOf("Private or placeholder","Access denied","Unsupported Android API")) return frame
            if(frame.reason!="No snapshot" || !low) result=frame
        }
        return result
    }
    @JvmStatic fun main(args:Array<String>) {
        check(android.os.Process.myUid()==0)
        if(android.os.Looper.getMainLooper()==null) android.os.Looper.prepareMainLooper()
        val request=DataInputStream(BufferedInputStream(FileInputStream(FileDescriptor.`in`)))
        val out=DataOutputStream(BufferedOutputStream(FileOutputStream(FileDescriptor.out)))
        val user=request.readInt()
        val action=request.readUTF()
        val items=tasks(user)
        out.writeInt(0x57543132)
        if(action=="list") {
            out.writeInt(items.size)
            items.forEach { out.writeInt(it.number); out.writeUTF(it.pkg) }
            out.flush()
            for((index,item) in items.withIndex()){
                var frame=loadPreview(item.number)
                if(index==0 && frame.reason=="No snapshot") {
                    Thread.sleep(220); frame=loadPreview(item.number)
                }
                frame.write(out); out.flush()
            }
        } else {
            val target=TaskKey(request.readInt(),request.readUTF())
            val ok=target in items && when(action) {
                "close" -> api.getMethod("removeTask",integer).invoke(service,target.number)==true
                "resume" -> (api.getMethod("startActivityFromRecents",integer,Bundle::class.java).invoke(service,target.number,null) as Int)>=0
                else -> false
            }
            out.writeBoolean(ok); out.flush()
        }
    }
}
