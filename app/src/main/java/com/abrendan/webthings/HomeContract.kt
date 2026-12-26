package com.abrendan.webthings

import android.content.*
import android.graphics.RectF
import android.os.*
import android.view.View

/** Quickstep v1 is optional on stock Android. The
 * reply contains only display geometry, never a screenshot or SurfaceControl. */
internal object HomeContract {
    const val EXTRA="gesture_nav_contract_v1"
    @Suppress("DEPRECATION")
    fun respond(intent:Intent,rect:RectF):Boolean=runCatching {
        val data=intent.getBundleExtra(EXTRA) ?: return false
        intent.removeExtra(EXTRA)
        if(rect.isEmpty || !data.getBoolean("gesture_nav_contract_enable",true))return false
        if(data.getParcelable<UserHandle>("android.intent.extra.USER")!=android.os.Process.myUserHandle())return false
        if(data.getParcelable<ComponentName>("android.intent.extra.COMPONENT_NAME")==null)return false
        val callback=data.getParcelable<Message>("android.intent.extra.REMOTE_CALLBACK") ?: return false
        val channel=callback.replyTo ?: return false
        val reply=Message.obtain(callback)
        reply.data=Bundle().apply {putParcelable("gesture_nav_contract_icon_position",rect)}
        channel.send(reply);true
    }.getOrDefault(false)
}

internal fun cardDestination(stage:View,stacked:Boolean):RectF {
    val pos=IntArray(2);stage.getLocationOnScreen(pos)
    val w=stage.width;val h=stage.height
    val layout=Layout(w,h,stage.resources.displayMetrics.density,stage.resources.configuration.run {tabletWindow(screenWidthDp,screenHeightDp)})
    val cw=if(stacked) minOf(w*.56f,h*.83f) else layout.cardWidth.toFloat()
    val ch=if(stacked) minOf(h*.7f,cw*1.5f) else layout.cardHeight.toFloat()
    val pose=cardPose(0f,w,h,1,stacked)
    val left=pos[0]+(w-cw)/2+pose.x;val top=pos[1]+(h-ch)/2+pose.y
    return RectF(left,top,left+cw,top+ch)
}

