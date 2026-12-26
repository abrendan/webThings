package com.abrendan.webthings

import kotlin.math.*

internal const val extraTitle="Root+"
internal const val extraDetail="Root plus a small handle above Android navigation. Pull to shrink an app preview into Home, switch tasks or open the Wave dock from other apps. Requires Display over other apps. No module or reboot."
internal enum class Shortcut(val title:String,val help:String){
    HINT("Navigation hint","Show the silver webThings bar. Turning it off keeps the same touch area active above Android navigation."),
    RAISE("Raise gesture area","Move the handle another 24 dp up if Android still takes your swipes."),
    HOME("Pull for cards","Swipe up a short distance and release. Slide back to cancel."),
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
        up>=min(38*density,range*.33f) && enabled(Shortcut.HOME) -> Shortcut.HOME
        else -> null
    }
}
internal fun waveIndex(x:Float,width:Int,up:Float,density:Float):Int? =
    if(x>=0 && x<width && up>18*density) (5*x/width).toInt().coerceIn(0,4) else null
internal fun defaultGesture(item:Shortcut)=item!=Shortcut.RAISE
