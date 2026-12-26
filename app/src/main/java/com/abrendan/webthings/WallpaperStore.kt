package com.abrendan.webthings

import android.app.WallpaperManager
import android.content.Context
import android.graphics.*
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.AtomicFile
import java.io.File

internal class WallpaperStore(private val context:Context) {
    private val photo=AtomicFile(File(context.filesDir,"wallpaper.jpg"))
    private val prefs=context.getSharedPreferences("home",Context.MODE_PRIVATE)
    val current get()=prefs.getString("background",null) ?: if(prefs.getBoolean("flowers",false)) "Flowers" else if(context.resources.configuration.run {tabletWindow(screenWidthDp,screenHeightDp)}) "Prism" else "Pebbles"
    fun custom():Bitmap?=runCatching {photo.openRead().use {BitmapFactory.decodeStream(it)}}.getOrNull()
    fun picture(name:String):Bitmap {
        if(name=="Prism")return prism()
        if(name=="Photo") custom()?.let {return it}
        return BitmapFactory.decodeResource(context.resources,if(name=="Flowers") R.drawable.bloom else R.drawable.stones)
    }
    fun decode(uri:Uri):Bitmap {
        require(uri.scheme=="content")
        val resolver=context.contentResolver
        if(Build.VERSION.SDK_INT>=28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver,uri)){decoder,info,_->
                decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
                val size=info.size
                val factor=minOf(1f,2048f/maxOf(size.width,size.height))
                decoder.setTargetSize((size.width*factor).toInt().coerceAtLeast(1),(size.height*factor).toInt().coerceAtLeast(1))
            }
        }
        fun stream()=requireNotNull(resolver.openInputStream(uri))
        val opts=BitmapFactory.Options().apply {inJustDecodeBounds=true; inSampleSize=1}
        stream().use {BitmapFactory.decodeStream(it,null,opts)}
        while(maxOf(opts.outWidth,opts.outHeight)/opts.inSampleSize>2048) opts.inSampleSize*=2
        opts.inJustDecodeBounds=false
        val bmp=stream().use {requireNotNull(BitmapFactory.decodeStream(it,null,opts))}
        val rotation=runCatching { stream().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION,1) } }.getOrDefault(1)
        val matrix=Matrix().apply {postRotate(when(rotation){6->90f;3->180f;8->270f;else->0f})}
        return Bitmap.createBitmap(bmp,0,0,bmp.width,bmp.height,matrix,true)
    }
    fun save(name:String,image:Bitmap) {
        if(name=="Photo"){
            val out=photo.startWrite()
            try {check(image.compress(Bitmap.CompressFormat.JPEG,94,out));photo.finishWrite(out)}
            catch(e:Exception){photo.failWrite(out);throw e}
        }
        prefs.edit().putString("background",name).apply()
    }
    fun lock(image:Bitmap):Boolean {
        val manager=WallpaperManager.getInstance(context)
        return manager.isWallpaperSupported && manager.isSetWallpaperAllowed && manager.setBitmap(image,null,false,WallpaperManager.FLAG_LOCK)>0
    }
}
