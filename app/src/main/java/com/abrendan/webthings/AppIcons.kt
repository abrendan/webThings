package com.abrendan.webthings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.util.AtomicFile
import android.util.LruCache
import java.io.File

/** Component-specific choices are independent of the global icon theme. */
internal object AppIcons {
    private val images=LruCache<String,Bitmap>(20)
    fun invalidate(){images.evictAll()}
    private fun key(id:String)="icon:$id"
    fun image(c:Context,id:String)=AtomicFile(File(c.filesDir,"icon-"+java.util.UUID.nameUUIDFromBytes(id.toByteArray())+".png"))
    fun choice(c:Context,id:String)=c.getSharedPreferences("home",0).getString(key(id),null)
    fun set(c:Context,id:String,value:String?){
        c.getSharedPreferences("home",0).edit().putString(key(id),value).apply()
        if(value!="photo"){images.remove(id);image(c,id).delete()}
    }
    fun savePhoto(c:Context,id:String,uri:Uri){
        val source=WallpaperStore(c).decode(uri)
        val ratio=192f/maxOf(source.width,source.height)
        val bmp=Bitmap.createScaledBitmap(source,(source.width*ratio).toInt().coerceAtLeast(1),(source.height*ratio).toInt().coerceAtLeast(1),true)
        val file=image(c,id);val out=file.startWrite()
        try {check(bmp.compress(Bitmap.CompressFormat.PNG,100,out));file.finishWrite(out)}
        catch(e:Exception){file.failWrite(out);throw e}
        images.put(id,bmp);set(c,id,"photo")
    }
    fun drawable(c:Context,id:String,size:Int,art:Glassworks,original:()->Drawable):Drawable? {
        val value=choice(c,id) ?: return null
        if(value=="original")return original()
        val bitmap=if(value=="photo")images.get(id) ?: runCatching {
            image(c,id).openRead().use { BitmapFactory.decodeStream(it) }?.also {images.put(id,it)}
        }.getOrNull() else Motif.entries.find {it.name==value}?.let {art.draw(it,size.coerceIn(1,512),id,original)}
        return bitmap?.let {BitmapDrawable(c.resources,it)}
    }
}
