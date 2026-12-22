package com.abrendan.webthings

import android.graphics.*
import android.graphics.drawable.Drawable
import android.util.LruCache
import java.time.LocalDate
import java.time.LocalTime

/** Original miniature objects, drawn in a 100-unit coordinate system. */
internal class Glassworks {
    private val cache = object : LruCache<String,Bitmap>(6*1024*1024) {
        override fun sizeOf(key:String,value:Bitmap) = value.byteCount
    }
    fun draw(kind:Motif, size:Int, key:String, original:()->Drawable):Bitmap {
        val stamp=when(kind) {
            Motif.FRAME -> key
            Motif.DATE -> LocalDate.now().toString()
            Motif.CLOCK -> LocalTime.now().toSecondOfDay().div(60).toString()
            else -> ""
        }
        val id="$kind:$size:$stamp"
        return cache.get(id) ?: when(kind) {
            Motif.PHONE -> dockArt(0,size)
            Motif.PEOPLE -> dockArt(1,size)
            Motif.MAIL -> dockArt(2,size)
            Motif.DATE -> dockArt(3,size)
            else -> Illustration(size).paint(kind,original)
        }.also { cache.put(id,it) }
    }
}

private class Illustration(size:Int) {
    private val bitmap=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
    private val c=Canvas(bitmap).apply { scale(size/100f,size/100f) }
    private val p=Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap=Paint.Cap.ROUND }
    private fun ink(color:String) { p.shader=null; p.color=Color.parseColor("#$color"); p.style=Paint.Style.FILL }
    private fun gradient(a:String,b:String,top:Int=8,end:Int=90) {
        ink("ffffff"); p.shader=LinearGradient(0f,top.toFloat(),0f,end.toFloat(),Color.parseColor("#$a"),Color.parseColor("#$b"),Shader.TileMode.CLAMP)
    }
    private fun box(x:Int,y:Int,w:Int,h:Int,r:Int=4) = c.drawRoundRect(x.toFloat(),y.toFloat(),(x+w).toFloat(),(y+h).toFloat(),r.toFloat(),r.toFloat(),p)
    private fun disc(x:Int,y:Int,r:Int) = c.drawCircle(x.toFloat(),y.toFloat(),r.toFloat(),p)
    private fun line(x:Int,y:Int,u:Int,v:Int,w:Int=3) { p.strokeWidth=w.toFloat(); c.drawLine(x.toFloat(),y.toFloat(),u.toFloat(),v.toFloat(),p) }
    private fun poly(vararg xy:Int) = c.drawPath(Path().apply {
        moveTo(xy[0].toFloat(),xy[1].toFloat()); for(i in 2 until xy.size step 2) lineTo(xy[i].toFloat(),xy[i+1].toFloat()); close()
    },p)
    private fun chrome() = gradient("ffffff","647184")
    private fun shine() { gradient("baffffff","00ffffff",9,51); c.drawOval(16f,9f,84f,54f,p) }
    private fun rim() {
        ink("202b38"); disc(50,50,46); chrome(); disc(50,49,44); ink("1c2734"); disc(50,49,40)
    }
    fun paint(kind:Motif, original:()->Drawable):Bitmap {
        for(i in 0..4) { ink("23000000"); c.drawOval(5f+i*4,82f+i,95f-i*4,99f-i,p) }
        when(kind) {
            Motif.CAMERA -> {
                ink("232934"); box(13,16,19,10); box(4,23,92,61,10)
                chrome(); box(5,21,90,59,9); gradient("48535b","111721"); box(5,39,90,36)
                ink("ffffdc"); box(70,26,17,8,2); ink("ec5630"); disc(17,31,3)
                chrome(); disc(51,53,29); ink("0f1a2d"); disc(51,53,25)
                gradient("063160","46cdfa",30,76); disc(51,53,19); ink("071526"); disc(51,53,12)
                ink("bcffffff"); disc(44,45,6); disc(60,60,2)
            }
            Motif.PHOTOS -> {
                c.rotate(10f,50f,50f); chrome(); box(10,13,80,77); c.rotate(-19f,50f,50f)
                gradient("ffffff","d9dbe1"); box(9,11,82,78); gradient("1577bd","b1f5fc",16,64); box(14,16,72,60,1)
                ink("ffdf57"); disc(66,33,10); ink("508663"); poly(14,68,35,36,61,69,86,48,86,76,14,76)
                gradient("bbdf45","3b831f",54,78); poly(14,56,86,70,86,76,14,76)
            }
            Motif.MUSIC, Motif.VIDEO -> {
                rim(); if(kind==Motif.MUSIC) gradient("fd8fb6","850c57") else gradient("bb9ef9","362088"); disc(50,49,38)
                chrome(); if(kind==Motif.VIDEO) poly(40,27,73,49,40,71) else {
                    poly(36,33,69,25,69,36,36,44); line(37,35,37,65,5); line(67,30,67,59,5); disc(31,65,9); disc(61,59,9)
                }; shine()
            }
            Motif.CHAT -> {
                chrome(); box(30,36,65,43,16); poly(65,72,85,91,83,70)
                gradient("beff63","218821",11,70); box(5,12,78,54,19); poly(18,54,12,81,45,58)
                gradient("adffffff","00ffffff",13,43); box(9,14,70,31,16)
                ink("ffffff"); for(x in 26..62 step 18) disc(x,40,5)
            }
            Motif.SETTINGS -> {
                for(i in 0..7) { c.rotate(45f,50f,50f); chrome(); box(41,4,18,22,3) }
                chrome(); disc(50,50,36); ink("364655"); disc(50,50,26); chrome(); disc(50,50,22)
                gradient("24354b","43b4c2",34,69); disc(50,50,16); ink("aaffffff"); disc(45,45,5)
            }
            Motif.CLOCK -> {
                rim(); gradient("ffffff","e3d9be"); disc(50,49,38)
                ink("222937"); repeat(12) { line(50,16,50,20); c.rotate(30f,50f,49f) }
                val now=LocalTime.now(); c.save(); c.rotate(now.hour*30f+now.minute*.5f,50f,49f); line(50,49,50,29,6); c.restore()
                c.save(); c.rotate(now.minute*6f,50f,49f); line(50,49,50,23,4); c.restore(); ink("d44726"); disc(50,49,5); shine()
            }
            Motif.FILES -> {
                gradient("ffe58a","ab520b"); box(6,16,39,18); box(6,25,86,61)
                chrome(); box(12,31,77,48); ink("ffffff"); box(10,36,77,40)
                gradient("ffdf71","da770b",42,86); poly(3,42,97,42,91,86,8,86); ink("fff5b9"); line(5,43,95,43,2)
            }
            Motif.CALC -> {
                chrome(); box(15,5,70,90,10); gradient("505964","151823"); box(18,7,64,84,8)
                gradient("839578","def2bc",14,32); box(24,14,52,18); ink("263529"); line(68,19,68,26)
                for(i in 0..8) { val y=38+i/3*17; if(i==8) gradient("ffc061","d85506",y,y+13) else gradient("ffffff","84929e",y,y+13); box(24+i%3*19,y,14,13,3) }
            }
            Motif.BROWSER -> {
                rim(); gradient("4cdff6","003680"); disc(50,49,38); ink("b3ffffff"); p.style=Paint.Style.STROKE; p.strokeWidth=2f
                c.drawOval(31f,12f,69f,86f,p); c.drawOval(13f,32f,87f,66f,p); line(50,13,50,85,2); line(14,49,86,49,2); shine()
            }
            Motif.NOTES -> {
                c.rotate(-7f,50f,50f); gradient("fff7aa","f8b82c"); box(14,12,72,80); ink("c48c35"); for(y in 35..79 step 11) line(21,y,78,y,1)
                ink("644433"); for(x in 25..78 step 12) line(x,8,x,21,5)
                gradient("ff7856","bd1c0a"); poly(46,71,78,21,89,29,57,78); ink("754720"); poly(46,71,57,78,42,85)
            }
            Motif.MAP -> {
                chrome(); poly(4,22,34,12,64,22,95,12,95,80,64,90,34,80,4,90)
                ink("9ecb57"); box(9,28,22,48,0); ink("70c9ff"); box(67,25,23,51,0); ink("ffffff"); line(9,68,89,38,6)
                gradient("ff7151","aa1405",10,71); poly(31,36,69,36,50,74); disc(50,30,20); ink("ffffff"); disc(50,29,8)
            }
            else -> {
                chrome(); box(5,5,90,90,23); gradient("364255","111827"); box(8,8,84,84,20)
                val icon=original(); val bounds=Rect(icon.bounds); icon.setBounds(13,13,87,87); icon.draw(c); icon.bounds=bounds
                gradient("60ffffff","00ffffff",8,48); box(9,8,82,42,20)
            }
        }
        return bitmap
    }
}
