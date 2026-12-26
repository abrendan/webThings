package com.abrendan.webthings

/** Read cached task images across the direct and split Android snapshot services. */
internal class SnapshotApi(private val type:Class<*>,private val service:Any) {
    private val int=Int::class.javaPrimitiveType!!
    private val bool=Boolean::class.javaPrimitiveType!!
    private val long=Long::class.javaPrimitiveType!!
    private fun lookup(owner:Class<*>,vararg args:Class<*>)=try {
        owner.getMethod("getTaskSnapshot",*args)
    } catch(_:NoSuchMethodException){null}
    private val direct=lookup(type,int,bool) ?: lookup(type,int,bool,bool) ?: lookup(type,int)
    private val split by lazy {
        val method=try {type.getMethod("getTaskSnapshotManager")} catch(_:NoSuchMethodException){null}
        val manager=method?.invoke(service)
        if(method==null || manager==null) null else {
            val read=lookup(method.returnType,int,long,int) ?: lookup(method.returnType,int,int)
            read?.let { manager to it }
        }
    }
    // Explicit Root+ gesture only. Ask Android for its policy-aware Recents
    // frame (updateCache=true). Never request a raw or protected surface.
    fun gesture(id:Int):Any? {
        val manager=split
        return if(manager!=null) manager.second.declaringClass
            .getMethod("takeTaskSnapshot",int,bool,bool,bool).invoke(manager.first,id,true,false,false)
        else type.getMethod("takeTaskSnapshot",int,bool).invoke(service,id,true)
    }
    fun read(id:Int,low:Boolean):Any? {
        val query=direct
        if(query!=null){
            val image=when(query.parameterCount){
                1 -> query.invoke(service,id)
                2 -> query.invoke(service,id,low)
                else -> query.invoke(service,id,low,false)
            }
            if(image!=null) return image
        }
        val manager=split
        if(manager!=null){
            val resolution=if(low) 2 else 1
            return if(manager.second.parameterCount==3) manager.second.invoke(manager.first,id,-1L,resolution)
                else manager.second.invoke(manager.first,id,resolution)
        }
        if(query==null) throw NoSuchMethodException("getTaskSnapshot")
        return null
    }
}

/** Android 17 owns the backing buffer; the bitmap must be consumed before closing it. */
internal fun <T> modernSnapshot(snapshot:Any,consume:(Any)->T):T? {
    val type=snapshot.javaClass
    val wrap=try {type.getMethod("wrapToBitmap")} catch(_:NoSuchMethodException) {return null}
    val close=try {type.getMethod("closeBuffer")} catch(_:NoSuchMethodException) {return null}
    return try {
        if(type.getMethod("isRealSnapshot").invoke(snapshot)!=true) null
        else wrap.invoke(snapshot)?.let(consume)
    } finally { close.invoke(snapshot) }
}
