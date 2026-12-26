package com.abrendan.webthings

internal enum class Drag { WAIT, PAGE, TRAY, CARD, EXPAND }
internal fun dragFor(dock:Boolean, card:Boolean, dx:Float, dy:Float):Drag = when {
    dock -> Drag.TRAY
    kotlin.math.abs(dx)>kotlin.math.abs(dy) -> Drag.PAGE
    card && dy<0 -> Drag.CARD
    else -> Drag.TRAY
}

internal data class TaskKey(val number:Int,val pkg:String)
internal fun eligibleTask(user:Int,owner:Int,activityType:Int,number:Int,pkg:String):Boolean =
    user==owner && activityType==1 && number>0 && pkg !in setOf("android","com.abrendan.webthings","com.android.systemui")

internal fun overviewColumns(width:Int,unit:Int,count:Int)=minOf(count.coerceAtLeast(1),(width/unit).coerceIn(2,4))
internal data class Pose(val x:Float,val y:Float,val rotation:Float,val scale:Float,val alpha:Float)
internal fun cardPose(relative:Float,width:Int,height:Int,gap:Int,stacked:Boolean):Pose {
    val depth=kotlin.math.abs(relative)
    if(!stacked) return Pose(relative*gap,0f,0f,1f-.06f*depth.coerceAtMost(1f),1f-.12f*depth.coerceAtMost(1f))
    val behind=relative.coerceIn(0f,3f)
    val ahead=(-relative).coerceAtLeast(0f)
    return Pose(width*(.105f-.134f*behind+.88f*ahead),height*(.045f+.028f*behind),
        4f-3.9f*behind+9f*ahead,1f-.065f*behind,(1f-ahead).coerceIn(0f,1f))
}
