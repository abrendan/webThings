package com.abrendan.webthings

import android.graphics.*

/** Original blue glass wallpaper, with tall diagonal reflections. */
internal fun prism():Bitmap {
    val size=1440
    val image=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
    val canvas=Canvas(image)
    val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    val edge=size.toFloat()
    paint.shader=LinearGradient(0f,0f,edge,edge,intArrayOf(0xff143d80.toInt(),0xff136eb8.toInt(),0xff02103b.toInt()),null,Shader.TileMode.CLAMP)
    canvas.drawPaint(paint)
    canvas.skew(-.21f,0f)
    for((start,end,light) in listOf(Triple(.05f,.34f,0x803384fc),Triple(.33f,.48f,0x8866eaff),Triple(.47f,.76f,0x902f85e0),Triple(.75f,.81f,0xa050e4ff),Triple(.805f,1.12f,0x704160faL))){
        val x=start*edge;val right=end*edge
        paint.shader=LinearGradient(x,0f,right,0f,intArrayOf(0x78001032,0x1a244180,light.toInt(),0x4dceffff),floatArrayOf(0f,.23f,.965f,1f),Shader.TileMode.CLAMP)
        canvas.drawRect(x,0f,right,edge,paint)
    }
    return image
}
