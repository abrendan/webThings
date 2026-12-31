package com.abrendan.webthings

import android.graphics.drawable.GradientDrawable
import android.view.*
import android.widget.*
import kotlin.math.*

/** Shares the activity's pointer stream so ordinary swipes still launch the drawer. */
internal class DockDrag(private val surface:FrameLayout,private val dock:LinearLayout) {
    /** Somewhere besides the dock that can take the dragged icon. */
    interface Target {
        fun move(x:Float,y:Float,overDock:Boolean)
        fun drop(x:Float,y:Float)
        fun end()
    }
    private var target:Target?=null
    private val density=surface.resources.displayMetrics.density
    private val ghost=ImageView(surface.context)
    private var source:ImageView?=null
    private var hover=-1
    private var moved=false
    private var x0=0f
    private var y0=0f
    private var finish:((Int?)->Unit)?=null
    private val origin=IntArray(2)
    val active get()=source!=null
    fun begin(icon:ImageView,x:Float,y:Float,other:Target?=null,action:(Int?)->Unit){
        cancel()
        target=other
        source=icon; x0=x; y0=y; finish=action
        icon.getLocationOnScreen(origin)
        val size=max(icon.width,icon.height)
        surface.addView(ghost,FrameLayout.LayoutParams(size,size))
        ghost.setImageDrawable(icon.drawable?.constantState?.newDrawable(surface.resources) ?: icon.drawable)
        val left=origin[0]; val top=origin[1]
        surface.getLocationOnScreen(origin)
        ghost.x=(left-origin[0]).toFloat(); ghost.y=(top-origin[1]).toFloat()
        ghost.scaleX=1f; ghost.scaleY=1f; ghost.alpha=1f
        ghost.animate().scaleX(1.16f).scaleY(1.16f).setDuration(125).start()
        icon.alpha=.28f
    }
    private fun highlight(index:Int){
        if(hover==index)return
        dock.getChildAt(hover)?.let { it.background=null; it.animate().scaleX(1f).scaleY(1f).setDuration(110).start() }
        hover=index
        dock.getChildAt(index)?.let { target ->
            target.background=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(0x88d8f5ff.toInt(),0x88367699.toInt())).apply {
                cornerRadius=12*density;setStroke(max(1,density.toInt()),0xbbffffff.toInt())
            }
            target.animate().scaleX(.88f).scaleY(.88f).setDuration(110).start()
            target.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }
    fun handle(e:MotionEvent){
        if(e.actionMasked==MotionEvent.ACTION_CANCEL || e.pointerCount>1){cancel();return}
        if(hypot(e.rawX-x0,e.rawY-y0)>ViewConfiguration.get(surface.context).scaledTouchSlop) moved=true
        if(moved){
            surface.getLocationOnScreen(origin)
            ghost.x=e.rawX-origin[0]-ghost.layoutParams.width/2f
            ghost.y=e.rawY-origin[1]-ghost.layoutParams.height*.85f
            dock.getLocationOnScreen(origin)
            val x=e.rawX-origin[0]; val y=e.rawY-origin[1]
            val index=if(y>=0 && y<dock.height) (0..3).firstOrNull {
                val child=dock.getChildAt(it); x>=child.left && x<child.right
            } else null
            highlight(index ?: -1)
            target?.move(e.rawX,e.rawY,index!=null)
        }
        if(e.actionMasked==MotionEvent.ACTION_UP){
            val action=finish; val destination=if(moved) hover else null
            val other=target;target=null
            cancel()
            if(destination!=-1) action?.invoke(destination) else other?.drop(e.rawX,e.rawY)
            other?.end()
        }
    }
    fun cancel(){
        highlight(-1); source?.alpha=1f; source=null; finish=null; moved=false
        ghost.animate().cancel(); surface.removeView(ghost);ghost.setImageDrawable(null)
        val other=target;target=null;other?.end()
    }
}
