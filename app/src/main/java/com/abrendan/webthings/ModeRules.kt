package com.abrendan.webthings

import kotlin.math.*

internal enum class Mode(val title:String,val detail:String){
    NORMAL("Normal","Shortcuts for apps opened here. Swipe away a card to forget it, not close the app. No root or overlay required."),
    ROOT("Root","Android 12+ with superuser access. See Recents previews, group cards and return to the exact task. Swipe up to remove tasks; save your work first."),
    PLUS("Root+","Root plus a small handle above Android navigation. Pull to shrink an app preview into Home, switch tasks or open the Wave dock from other apps. Requires Display over other apps. No module or reboot.")
}
internal enum class Shortcut(val title:String,val help:String){
    HINT("Navigation hint","Show the silver webThings bar. Turning it off keeps the same touch area active above Android navigation."),
    RAISE("Raise gesture area","Move the handle another 24 dp up if Android still takes your swipes."),
    HOME("Pull for cards","Swipe up a short distance and release. Slide back to cancel."),
    DRAWER("Long pull for apps","Swipe nearly halfway up the display to open the drawer."),
    WAVE("Wave Launcher","Hold still on the handle or pause after a short pull. Slide up and across the dock. Release on an icon. Return to the bottom to cancel."),
    SWITCH("Quick switch","Flick left for the previous task, right to cycle the other way."),
    EXPAND("Pull a card down","Drag down on the center card to expand it. Swipe up to dismiss."),
    OVERVIEW("Double-tap overview","Double-tap empty wallpaper to see all cards.")
}
internal fun pullRange(height:Float,density:Float)=min(height*.44f,210*density).coerceAtLeast(1f)
internal fun pullAction(dx:Float,up:Float,height:Float,density:Float,enabled:(Shortcut)->Boolean):Shortcut? {
    val range=pullRange(height,density)
    return when {
        abs(dx)>max(abs(up)*1.25f,38*density) -> Shortcut.SWITCH.takeIf(enabled)
        up>=range && enabled(Shortcut.DRAWER) -> Shortcut.DRAWER
        up>=min(38*density,range*.33f) && enabled(Shortcut.HOME) -> Shortcut.HOME
        else -> null
    }
}
internal fun waveIndex(x:Float,width:Int,up:Float,density:Float):Int? =
    if(x>=0 && x<width && up>18*density) (5*x/width).toInt().coerceIn(0,4) else null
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
