package com.abrendan.webthings

import android.content.SharedPreferences

/** An app's place is its cell number counted across pages, with null for an empty
 * cell. Not pixel coordinates: the same choices reflow on the cover display. */
internal object GridSlots {
    private const val EMPTY="-"
    fun decode(text:String):List<String?> = trim(text.split('|').map {it.takeUnless {id->id.isEmpty() || id==EMPTY}})
    fun encode(slots:List<String?>)=trim(slots).joinToString("|") {it ?: EMPTY}
    fun trim(slots:List<String?>)=slots.dropLastWhile {it==null}
    /** Move to an empty cell, or swap with the app already there. */
    fun move(slots:List<String?>,from:Int,to:Int):List<String?> {
        if(from !in slots.indices || to<0)return slots
        val result=slots.toMutableList()
        while(result.size<=to)result.add(null)
        result[to]=slots[from];result[from]=slots.getOrNull(to)
        return trim(result)
    }
    fun add(slots:List<String?>,id:String):List<String?> {
        if(id in slots)return slots
        val hole=slots.indexOf(null)
        return if(hole<0)slots+id else slots.toMutableList().also {it[hole]=id}
    }
    fun remove(slots:List<String?>,id:String)=trim(slots.map {it.takeUnless {value->value==id}})
    /** Keep arranged apps where they are; new selections go at the end. */
    fun select(slots:List<String?>,ids:List<String>):List<String?> =
        trim(slots.map {it?.takeIf {id->id in ids}})+ids.filter {it !in slots}
}

internal class HomeGrid(private val prefs:SharedPreferences) {
    val enabled get()=prefs.getBoolean("homeGrid",false)
    val columns get()=prefs.getString("gridColumns",null)?.toIntOrNull() ?: 0
    var page=0
    var lastPage=0
    // A rearranged "all apps" grid still picks up newly installed apps.
    private val automatic get()=prefs.getString("gridApps",null)==null || prefs.getBoolean("gridAuto",false)
    fun slots(all:List<String>):List<String?> {
        val saved=prefs.getString("gridApps",null) ?: return all
        val slots=GridSlots.decode(saved)
        if(!automatic)return slots
        val present=slots.toHashSet()
        return slots+all.filter {it !in present}
    }
    fun ids(all:List<String>)=slots(all).filterNotNull()
    fun arrange(slots:List<String?>){
        val auto=automatic
        prefs.edit().putString("gridApps",GridSlots.encode(slots)).putBoolean("gridAuto",auto).apply()
    }
    /** An explicit choice of apps, so new installs are no longer added. */
    fun choose(slots:List<String?>){
        prefs.edit().putString("gridApps",GridSlots.encode(slots)).putBoolean("gridAuto",false).apply()
    }
    fun toggle(){
        prefs.edit().putBoolean("homeGrid",!enabled).apply()
        page=0
    }
    fun columns(count:Int){
        prefs.edit().putString("gridColumns",count.toString()).apply()
        page=0
    }
}
