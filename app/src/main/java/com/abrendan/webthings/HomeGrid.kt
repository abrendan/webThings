package com.abrendan.webthings

import android.content.SharedPreferences

/** Keep component IDs, not coordinates: the same choices reflow on the cover display. */
internal class HomeGrid(private val prefs:SharedPreferences) {
    val enabled get()=prefs.getBoolean("homeGrid",false)
    val columns get()=prefs.getString("gridColumns",null)?.toIntOrNull() ?: 0
    var page=0
    var lastPage=0
    fun ids(all:List<String>)=prefs.getString("gridApps",null)?.split('|')?.filter(String::isNotEmpty) ?: all
    fun save(ids:List<String>){
        prefs.edit().putString("gridApps",ids.distinct().joinToString("|")).apply()
        page=0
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
