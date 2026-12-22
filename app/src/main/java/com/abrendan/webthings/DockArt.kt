package com.abrendan.webthings

import android.graphics.*
import java.util.Calendar

/** Draw at the actual dock resolution, including the local date on the calendar. */
internal fun dockArt(slot: Int, pixels: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(pixels,pixels,Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.scale(pixels/100f,pixels/100f)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap=Paint.Cap.ROUND; strokeJoin=Paint.Join.ROUND }
    fun color(value: String) { paint.shader=null; paint.color=Color.parseColor(value); paint.style=Paint.Style.FILL }
    fun gloss(start:String,end:String,y:Float=8f,bottom:Float=92f) {
        color("white"); paint.shader=LinearGradient(0f,y,0f,bottom,Color.parseColor(start),Color.parseColor(end),Shader.TileMode.CLAMP)
    }
    fun rect(x:Int,y:Int,r:Int,b:Int,radius:Float=5f) = canvas.drawRoundRect(x.toFloat(),y.toFloat(),r.toFloat(),b.toFloat(),radius,radius,paint)
    fun line(x:Int,y:Int,r:Int,b:Int,w:Float=3f) { paint.strokeWidth=w; canvas.drawLine(x.toFloat(),y.toFloat(),r.toFloat(),b.toFloat(),paint) }
    color("#77000000"); canvas.drawOval(8f,83f,92f,97f,paint)
    when(slot) {
        0 -> {
            gloss("#d4eece","#071c0c"); canvas.drawCircle(50f,50f,47f,paint)
            gloss("#89d24c","#052509"); canvas.drawCircle(50f,50f,43f,paint)
            gloss("#afffffff","#00ffffff",9f,54f); canvas.drawOval(14f,9f,86f,54f,paint)
            color("#ecffae")
            canvas.drawPath(Path().apply {
                moveTo(21f,40f); quadTo(26f,30f,33f,32f); lineTo(42f,46f); lineTo(36f,53f)
                quadTo(39f,62f,49f,65f); lineTo(56f,59f); lineTo(70f,68f); quadTo(71f,75f,61f,80f)
                quadTo(32f,78f,21f,40f); close()
            },paint)
            paint.style=Paint.Style.STROKE; paint.strokeWidth=5f
            for(r in listOf(12f,24f)) canvas.drawArc(48f-r,48f-r,48f+r,48f+r,-82f,74f,false,paint)
        }
        1 -> {
            canvas.rotate(-12f,50f,50f); gloss("#a6c6de","#30435b"); rect(14,10,86,87)
            color("#dae3ec"); rect(9,20,91,88); gloss("white","#c6ced6"); rect(5,29,95,88); color("#ffffff"); line(10,31,88,31,2f)
            color("#d27c20"); canvas.drawCircle(29f,48f,10f,paint); rect(15,60,43,74,7f)
            color("#698299"); for(y in listOf(45,55,65)) line(53,y,83,y)
            color("#222833"); rect(22,82,32,92); rect(68,82,78,92)
        }
        2 -> {
            canvas.rotate(-10f,50f,50f); gloss("white","#b3c5d5"); rect(5,22,95,82)
            color("#c47378"); for(x in 9..91 step 8) { line(x,24,x+3,24,2f); line(x,80,x+3,80,2f) }; color("#8394a4"); line(7,80,48,49); line(93,80,52,49)
            color("#627589"); line(7,28,50,60,5f); line(93,28,50,60,5f)
            gloss("#fafbff","#d8e3f1",22f,60f)
            canvas.drawPath(Path().apply { moveTo(5f,25f); lineTo(95f,25f); lineTo(50f,59f); close() },paint)
        }
        4 -> {
            gloss("#91949a","#0d1014"); canvas.drawCircle(50f,50f,46f,paint)
            gloss("#41464e","#191b21"); canvas.drawCircle(50f,50f,43f,paint)
            gloss("#cfffffff","#12ffffff",7f,49f); canvas.drawOval(10f,8f,90f,51f,paint)
            val arrow=Path().apply {
                moveTo(64f,73f); lineTo(48f,73f); quadTo(35f,73f,35f,60f)
                lineTo(35f,52f); lineTo(21f,52f); lineTo(50f,23f); lineTo(79f,52f)
                lineTo(65f,52f); lineTo(65f,59f)
            }
            color("#66000000"); paint.style=Paint.Style.STROKE; paint.strokeWidth=8f; canvas.drawPath(arrow,paint)
            paint.color=Color.WHITE; paint.strokeWidth=4.8f; canvas.drawPath(arrow,paint)
        }
        else -> {
            gloss("#cbd6dd","#808b97"); rect(9,15,91,92); gloss("white","#dfeaf3"); rect(9,15,91,86)
            gloss("#bdea84","#427625",15f,37f); rect(9,15,91,37)
            for(x in listOf(25,68)) { gloss("#202a34","#c1d0e1",6f,26f); rect(x,6,x+7,26) }
            color("#162330"); paint.textAlign=Paint.Align.CENTER; paint.typeface=Typeface.DEFAULT_BOLD; paint.textSize=42f
            canvas.drawText(Calendar.getInstance().get(Calendar.DAY_OF_MONTH).toString(),50f,77f,paint)
        }
    }
    return bitmap
}
