package com.abrendan.webthings

import kotlin.math.*

internal enum class Mode(val title:String,val detail:String){
    NORMAL("Normal","Shortcuts for apps opened here. Swipe away a card to forget it, not close the app. No root or overlay required."),
    ROOT("Root","Android 12+ with superuser access. See Recents previews, group cards and return to the exact task. Swipe up to remove tasks; save your work first."),
    PLUS(extraTitle,extraDetail)
}
internal fun snap(t:Float):Float = if(t>=1f) 1f else (1.0-exp(-6*t.toDouble())*(cos(6.0*t)+sin(6.0*t))).toFloat()

/** Keep identities, never pixels, when the launcher goes into the background. */
internal class CardOrder {
    private var order=listOf<TaskKey>()
    private val groups=mutableListOf<MutableList<TaskKey>>()
    fun sync(keys:List<TaskKey>):List<TaskKey>{
        groups.forEach {it.retainAll(keys.toSet())};groups.removeAll {it.size<2}
        order=keys.filterNot {it in order}+order.filter {it in keys}
        return order
    }
    fun move(key:TaskKey,delta:Int){
        val i=order.indexOf(key);if(i<0 || i+delta !in order.indices)return
        order=order.toMutableList().apply {removeAt(i);add(i+delta,key)}
    }
    fun members(key:TaskKey):List<TaskKey> = groups.firstOrNull {key in it}?.toList() ?: listOf(key)
    fun join(key:TaskKey,other:TaskKey){
        if(key==other || key !in order || other !in order)return
        val merged=(members(key)+members(other)).distinct()
        groups.removeAll {key in it || other in it};groups.add(merged.toMutableList())
    }
    fun detach(key:TaskKey){groups.forEach {it.remove(key)};groups.removeAll {it.size<2}}
    fun visible(selected:TaskKey?,grouped:Boolean):List<TaskKey> {
        if(!grouped)return order
        val seen=mutableSetOf<TaskKey>()
        return order.mapNotNull { key ->
            if(!seen.add(key))null else {
                val group=members(key);seen.addAll(group);selected?.takeIf {it in group} ?: key
            }
        }
    }
}
