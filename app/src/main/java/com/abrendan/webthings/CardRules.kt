package com.abrendan.webthings

internal enum class Drag { WAIT, PAGE, TRAY, CARD }
internal fun dragFor(dock:Boolean, card:Boolean, dx:Float, dy:Float):Drag = when {
    dock -> Drag.TRAY
    kotlin.math.abs(dx)>kotlin.math.abs(dy) -> Drag.PAGE
    card && dy<0 -> Drag.CARD
    else -> Drag.TRAY
}

internal data class TaskKey(val number:Int,val pkg:String)
internal fun eligibleTask(user:Int,owner:Int,activityType:Int,number:Int,pkg:String):Boolean =
    user==owner && activityType==1 && number>0 && pkg !in setOf("android","com.abrendan.webthings","com.android.systemui")
