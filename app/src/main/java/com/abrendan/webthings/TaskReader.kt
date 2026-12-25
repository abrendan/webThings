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

    // Only use cached Android Recents images. Never capture the screen or request a new snapshot.
    private fun preview(id:Int):ByteArray {
        val method=api.methods.first { it.name=="getTaskSnapshot" && it.parameterCount in 2..3 }
        val snapshot=(if(method.parameterCount==2) method.invoke(service,id,false)
            else method.invoke(service,id,false,false)) ?: return byteArrayOf()
        fun get(name:String)=snapshot.javaClass.getMethod(name).invoke(snapshot)
        val buffer=get("getHardwareBuffer") as? HardwareBuffer ?: return byteArrayOf()
        buffer.use {
            if(get("isRealSnapshot")!=true || (buffer.usage and HardwareBuffer.USAGE_PROTECTED_CONTENT)!=0L) return byteArrayOf()
            val hardware=Bitmap.wrapHardwareBuffer(buffer,get("getColorSpace") as? ColorSpace) ?: return byteArrayOf()
            try {
                val scale=minOf(1f,512f/maxOf(hardware.width,hardware.height))
                val image=Bitmap.createScaledBitmap(hardware,(hardware.width*scale).toInt().coerceAtLeast(1),(hardware.height*scale).toInt().coerceAtLeast(1),true)
                try {
                    val bytes=ByteArrayOutputStream()
                    image.compress(Bitmap.CompressFormat.JPEG,82,bytes)
                    return bytes.toByteArray()
                } finally { if(image!==hardware) image.recycle() }
            } finally { hardware.recycle() }
        }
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
            for(item in items){
                val data=runCatching { preview(item.number) }.getOrDefault(byteArrayOf())
                out.writeInt(data.size); out.write(data); out.flush()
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
