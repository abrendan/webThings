package com.abrendan.webthings

import android.content.Context
import android.graphics.Bitmap
import java.io.ByteArrayOutputStream

// Run only on CI's fresh emulator profile.
internal fun checkBackup(c:Context){
    val prefs=c.getSharedPreferences("home",0)
    val before=prefs.all
    val backup=SettingsBackup(c)
    val wallpaper=java.io.File(c.filesDir,"wallpaper.jpg")
    check(!wallpaper.exists())
    val id="com.android.settings/com.android.settings.Settings"
    try {
        val bitmap=Bitmap.createBitmap(48,48,Bitmap.Config.ARGB_8888)
        WallpaperStore(c).save("Photo",bitmap)
        AppIcons.image(c,id).baseFile.outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
        prefs.edit().putBoolean("stacked",true).putString("slot0",id).putString("icon:$id","photo").putBoolean("WAVE",false).commit()
        val out=ByteArrayOutputStream();backup.export(out)
        prefs.edit().putBoolean("stacked",false).remove("slot0").remove("icon:$id").putString("recent","keep").putBoolean("WAVE",true).commit()
        wallpaper.delete();AppIcons.image(c,id).delete()
        backup.restore(out.toByteArray().inputStream())
        check(prefs.getBoolean("stacked",false) && !prefs.getBoolean("WAVE",true))
        check(prefs.getString("slot0",null)==id && prefs.getString("recent",null)=="keep")
        check(WallpaperStore(c).custom()?.width==48 && AppIcons.image(c,id).baseFile.exists())
        val saved=prefs.all
        check(runCatching {backup.restore(byteArrayOf(1,2,3).inputStream())}.isFailure)
        check(prefs.all==saved && wallpaper.exists())
    }finally{
        val edit=prefs.edit().clear()
        for((key,value) in before)when(value){is String->edit.putString(key,value);is Boolean->edit.putBoolean(key,value)}
        edit.commit();wallpaper.delete();AppIcons.image(c,id).delete()
    }
}
