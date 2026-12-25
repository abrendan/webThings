package com.abrendan.webthings

/** A default is a role, not a fixed position: it can move just like an app. */
internal object DockSlots {
    const val EMPTY = ""
    val defaults = List(4) { "@$it" }
    fun drop(slots:List<String>, item:String, source:Int?, destination:Int):List<String> {
        require(slots.size==4)
        if(destination !in slots.indices || item==EMPTY) return slots
        if(source!=null && (source !in slots.indices || slots[source]!=item)) return slots
        val from=source ?: slots.indexOf(item).takeIf { it>=0 }
        return slots.toMutableList().apply {
            if(from!=null) this[from]=slots[destination]
            this[destination]=item
        }
    }
}
