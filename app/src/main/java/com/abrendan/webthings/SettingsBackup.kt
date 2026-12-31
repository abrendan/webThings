package com.abrendan.webthings

import android.content.ComponentName
import android.content.Context
import android.graphics.BitmapFactory
import android.util.AtomicFile
import org.json.JSONObject
import java.io.*
import java.util.zip.*

/** Portable settings, not a dump of preferences. Never restore permissions,
 * enabled privilege modes, connection consent, history or task snapshots. */
internal class SettingsBackup(private val context:Context) {
    private val prefs=context.getSharedPreferences("home",0)
    private val common=setOf("androidStatusBar","homeGrid","gridAuto","pagedDrawer","groups","typeSearch","stacked","flowers","glassworks","EXPAND","OVERVIEW")
    private val optional=setOf("HINT","RAISE","HOME","WAVE","SWITCH","nativeRecents","directPull")
    private val strings=setOf("gridApps","gridColumns","background","style","styleName","slot0","slot1","slot2","slot3")
    private val wallpaper=AtomicFile(File(context.filesDir,"wallpaper.jpg"))
    private fun portable(key:String)=key in common || (BuildConfig.FLAVOR=="full" && key in optional) || key in strings || key.startsWith("icon:")
    private fun current()=prefs.all.filterKeys(::portable).mapValues {requireNotNull(it.value)}
    private fun photos(values:Map<String,Any>)=values.filter {it.key.startsWith("icon:") && it.value=="photo"}.keys.associate {key->
        val file=AppIcons.image(context,key.removePrefix("icon:"));file.baseFile.name to file
    }
    private fun validate(key:String,value:Any){
        require(key.length<=600)
        if(key in common || key in optional){require(value is Boolean);return}
        require(value is String)
        if(key=="gridApps"){
            require(value.isEmpty() || value.split('|').all {it=="-" || (it.length in 3..600 && ComponentName.unflattenFromString(it)!=null)})
            return
        }
        require(value.length<=600)
        when {
            key=="gridColumns"->require(value in listOf("0","2","3","4","5","6","7","8"))
            key=="background"->require(value in listOf("Prism","Pebbles","Flowers","Photo"))
            key.startsWith("slot")->require(value.isEmpty() || value in DockSlots.defaults || ComponentName.unflattenFromString(value)!=null)
            key.startsWith("icon:")->{
                require(ComponentName.unflattenFromString(key.substring(5))!=null)
                require(value=="photo" || value=="original" || Motif.entries.any {it.name==value})
            }
            key=="style"->require(value.matches(Regex("[A-Za-z0-9_.]+")))
            else->require(key=="styleName")
        }
    }
    fun export(output:OutputStream){
        val values=current()
        val json=JSONObject().put("format","webThings").put("version",1).put("settings",JSONObject(values))
        val files=photos(values).toMutableMap()
        if(wallpaper.baseFile.exists() || values["background"]=="Photo")files["wallpaper.jpg"]=wallpaper
        val document=json.toString().toByteArray()
        require(document.size<=1024*1024 && files.size<=1024 && files.values.sumOf {it.baseFile.length()}<=48L*1024*1024)
        ZipOutputStream(BufferedOutputStream(output)).use {zip->
            zip.putNextEntry(ZipEntry("settings.json"));zip.write(document);zip.closeEntry()
            for((name,file) in files){
                zip.putNextEntry(ZipEntry(name));file.openRead().use {it.copyTo(zip)};zip.closeEntry()
            }
        }
    }
    private fun validatePicture(file:File,limit:Int){
        val opts=BitmapFactory.Options().apply {inJustDecodeBounds=true}
        BitmapFactory.decodeFile(file.path,opts)
        require(opts.outWidth in 1..limit && opts.outHeight in 1..limit)
        require(opts.outMimeType==if(limit==192)"image/png" else "image/jpeg")
        requireNotNull(BitmapFactory.decodeFile(file.path)).recycle()
    }
    private fun write(values:Map<String,Any>){
        val edit=prefs.edit()
        current().keys.forEach {edit.remove(it)}
        for((key,value) in values)when(value){
            is Boolean->edit.putBoolean(key,value)
            is String->edit.putString(key,value)
        }
        check(edit.commit())
    }
    private fun replace(file:AtomicFile,source:File){
        val out=file.startWrite()
        try {source.inputStream().use {it.copyTo(out)};file.finishWrite(out)}
        catch(e:Exception){file.failWrite(out);throw e}
    }
    fun restore(input:InputStream){
        val staging=File(context.cacheDir,"settings-"+java.util.UUID.randomUUID());check(staging.mkdir())
        try {
            val staged=mutableMapOf<String,File>()
            ZipInputStream(BufferedInputStream(input)).use {zip->
                var remaining=49*1024*1024
                val buffer=ByteArray(16384)
                while(true){
                    val name=zip.nextEntry?.name ?: break
                    require(name=="settings.json" || name=="wallpaper.jpg" || name.matches(Regex("icon-[0-9a-f-]{36}\\.png")))
                    require(name !in staged && staged.size<1025)
                    val file=File(staging,name);staged[name]=file
                    var allowance=when(name){"settings.json"->1048576;"wallpaper.jpg"->12582912;else->262144}
                    file.outputStream().use {out->
                        while(true){val n=zip.read(buffer);if(n<0)break
                            remaining-=n;allowance-=n;require(remaining>=0 && allowance>=0);out.write(buffer,0,n)}
                    }
                }
            }
            val json=JSONObject(requireNotNull(staged.remove("settings.json")).readText())
            require(json.getString("format")=="webThings" && json.getInt("version")==1)
            val data=json.getJSONObject("settings");val values=mutableMapOf<String,Any>()
            for(key in data.keys()){
                if(key in optional && !portable(key))continue
                require(portable(key));val v=data.get(key);validate(key,v);values[key]=v
            }
            val files=photos(values).toMutableMap()
            if("wallpaper.jpg" in staged || values["background"]=="Photo")files["wallpaper.jpg"]=wallpaper
            require(files.keys==staged.keys)
            for((name,file) in staged)validatePicture(file,if(name=="wallpaper.jpg")2048 else 192)
            // All input is validated before altering any launcher files.
            val before=current();val changed=mutableMapOf<AtomicFile,File?>()
            try {
                for((name,target) in files){
                    changed[target]=if(target.baseFile.exists())target.baseFile.copyTo(File(staging,"old-$name")) else null
                    replace(target,staged.getValue(name))
                }
                write(values)
            }catch(e:Exception){
                for((file,old) in changed)if(old==null)file.delete() else replace(file,old)
                write(before);throw e
            }
            photos(before).filterKeys {it !in files}.values.forEach {it.delete()}
            AppIcons.invalidate()
        }finally{staging.deleteRecursively()}
    }
}
