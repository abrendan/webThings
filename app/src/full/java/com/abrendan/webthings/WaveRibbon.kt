package com.abrendan.webthings

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.*

/** The glass edge and icons share one curve. No property animations chase touch events. */
internal class WaveRibbon(c:Context):View(c){
    private val d=resources.displayMetrics.density
    private val body=Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim=Paint(Paint.ANTI_ALIAS_FLAG).apply {color=0x99ffffff.toInt();style=Paint.Style.STROKE;strokeWidth=d}
    private val path=Path()
    private var peak=0f
    private var lift=0f
    private var base=0f
    private var span=1f
    fun position(x:Float,up:Float,w:Int,side:Int){
        span=w*.315f;peak=x.coerceIn(.1f*w,.9f*w)
        base=side+13*d
        val limit=(if(height>0)height else resources.displayMetrics.heightPixels)-base-40*d
        lift=(up+10*d).coerceIn(34*d,max(34*d,limit))
        invalidate()
    }
    fun weight(x:Float):Float {val t=(x-peak)/span;return exp(-t*t)}
    fun offset(x:Float)=lift*weight(x)
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){
        body.shader=LinearGradient(0f,0f,0f,h.toFloat(),0xc46e8089.toInt(),0xe5151c24.toInt(),Shader.TileMode.CLAMP)
    }
    override fun onDraw(canvas:Canvas){
        path.rewind()
        for(i in 0..72){
            val x=width*i/72f;val y=height-base-offset(x)
            if(i==0)path.moveTo(x,y) else path.lineTo(x,y)
        }
        canvas.drawPath(path,rim)
        path.lineTo(width.toFloat(),height.toFloat());path.lineTo(0f,height.toFloat());path.close()
        canvas.drawPath(path,body)
    }
}
