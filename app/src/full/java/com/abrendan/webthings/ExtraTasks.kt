package com.abrendan.webthings

import android.app.ActivityManager
import android.os.Bundle
import java.io.DataOutputStream

    // Explicit Root+ gesture only. Ask Android for its policy-aware Recents
    // frame (updateCache=true). Never request a raw or protected surface.
    internal fun SnapshotApi.gesture(id:Int):Any? {
        val int=Int::class.javaPrimitiveType!!;val bool=Boolean::class.javaPrimitiveType!!
        val manager=split
        return if(manager!=null) manager.second.declaringClass
            .getMethod("takeTaskSnapshot",int,bool,bool,bool).invoke(manager.first,id,true,false,false)
        else type.getMethod("takeTaskSnapshot",int,bool).invoke(service,id,true)
    }

internal fun extraTask(action:String,user:Int,items:List<TaskKey>,out:DataOutputStream):Boolean{
        if(action !in setOf("gesture","switchLeft","switchRight"))return false
        val api=TaskReader.api;val service=TaskReader.service;val integer=Integer.TYPE
        fun gestureTasks(user:Int,items:List<TaskKey>):List<TaskKey>{
        val top=(api.getMethod("getTasks",integer,Boolean::class.javaPrimitiveType,Boolean::class.javaPrimitiveType,integer)
            .invoke(service,1,false,false,0) as List<*>).firstOrNull() as? ActivityManager.RunningTaskInfo ?: return emptyList()
        if(top.javaClass.getField("userId").getInt(top)!=user || top.taskId!=items.firstOrNull()?.number)return emptyList()
        return items
    }
            val active=gestureTasks(user,items)
            if(action=="gesture") {
                val item=active.firstOrNull()
                out.writeInt(if(item==null) 0 else 1)
                if(item!=null){
                    out.writeInt(item.number);out.writeUTF(item.pkg);out.flush()
                    val frame=runCatching {TaskReader.decode(TaskReader.snapshots.gesture(item.number))}.getOrNull() ?: PreviewFrame("Unavailable")
                    frame.write(out)
                }
            } else {
                val next=if(action=="switchLeft")active.getOrNull(1) else active.lastOrNull()?.takeIf {active.size>1}
                val ok=next!=null && (api.getMethod("startActivityFromRecents",integer,Bundle::class.java).invoke(service,next.number,null) as Int)>=0
                check(ok);out.writeInt(0)
            }
            out.flush()
        return true
}
