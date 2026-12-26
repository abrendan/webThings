package com.abrendan.webthings

import android.content.Context
import android.graphics.*
import android.view.View

/** Morph a task's CENTER_CROP preview across the dock and header without
 * rescaling the underlying view tree, creating new bitmaps or changing aspect. */
internal class CardZoom(context:Context):View(context){
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bounds=RectF()
    private val start=RectF()
    private val transform=Matrix()
    private var rotationStart=0f
    private var amount=0f
    private var image:Bitmap?=null
    private val location=IntArray(2)
    init {visibility=GONE;importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO}
    fun clear(){visibility=GONE;image=null;paint.shader=null}
    fun show(frame:Bitmap,photo:View,angle:Float,value:Float){
        if(image!==frame){
            val xy=floatArrayOf(photo.width/2f,photo.height/2f)
            transform.reset();photo.transformMatrixToGlobal(transform);transform.mapPoints(xy)
            (parent as View).getLocationOnScreen(location)
            val left=xy[0]-location[0]-photo.width/2f;val top=xy[1]-location[1]-photo.height/2f
            start.set(left,top,left+photo.width,top+photo.height)
            rotationStart=angle;image=frame
            paint.shader=BitmapShader(frame,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP)
            visibility=VISIBLE
        }
        amount=value;invalidate()
    }
    override fun onDraw(canvas:Canvas){
        val frame=image ?: return
        val rest=1-amount
        bounds.set(start.left*rest,start.top*rest,start.right*rest+width*amount,start.bottom*rest+height*amount)
        val scale=maxOf(bounds.width()/frame.width,bounds.height()/frame.height)
        transform.setScale(scale,scale)
        transform.postTranslate(bounds.centerX()-frame.width*scale/2,bounds.centerY()-frame.height*scale/2)
        paint.shader?.setLocalMatrix(transform)
        val radius=resources.displayMetrics.density*14*rest
        canvas.save();canvas.rotate(rotationStart*rest,bounds.centerX(),bounds.centerY())
        canvas.drawRoundRect(bounds,radius,radius,paint);canvas.restore()
    }
}
