package com.abrendan.webthings

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Xml
import org.xmlpull.v1.XmlPullParser

internal data class PackInfo(val id:String,val label:String,val logo:Drawable)

/** Read resource mappings only. No icon pack code is loaded. */
internal class IconPack private constructor(val id:String, private val res:Resources) {
    private val byActivity=mutableMapOf<ComponentName,String>()
    private val byPackage=mutableMapOf<String,String>()
    fun icon(component:String):Drawable? {
        val key=ComponentName.unflattenFromString(component) ?: return null
        val name=byActivity[key] ?: byPackage[key.packageName] ?: return null
        return runCatching {
            val resource=res.getIdentifier(name,"drawable",id)
            if(resource==0) null else res.getDrawable(resource,null)
        }.getOrNull()
    }
    private fun parse(parser:XmlPullParser) {
        while(parser.next()!=XmlPullParser.END_DOCUMENT){
            if(parser.eventType!=XmlPullParser.START_TAG || parser.name!="item") continue
            val raw=parser.getAttributeValue(null,"component") ?: continue
            val drawable=parser.getAttributeValue(null,"drawable")?.removePrefix("@drawable/") ?: continue
            val key=ComponentName.unflattenFromString(raw.removePrefix("ComponentInfo{").removeSuffix("}")) ?: continue
            byActivity[key]=drawable
            byPackage.putIfAbsent(key.packageName,drawable)
        }
        require(byActivity.isNotEmpty())
    }
    companion object {
        fun find(pm:PackageManager):List<PackInfo> {
            val queries=listOf("org.adw.launcher.THEMES","com.novalauncher.THEME","com.gau.go.launcherex.theme",
                "com.anddoes.launcher.THEME","com.teslacoilsw.launcher.THEME").map { Intent(it) } +
                Intent(Intent.ACTION_MAIN).addCategory("com.fede.launcher.THEME_ICONPACK")
            return queries.flatMap { pm.queryIntentActivities(it,0) }.distinctBy { it.activityInfo.packageName }
                .mapNotNull { result -> runCatching {
                    val app=result.activityInfo.applicationInfo
                    PackInfo(app.packageName,app.loadLabel(pm).toString(),app.loadIcon(pm))
                }.getOrNull() }.sortedBy { it.label.lowercase() }
        }
        fun load(pm:PackageManager,id:String):IconPack {
            val res=pm.getResourcesForApplication(id)
            val pack=IconPack(id,res)
            val xml=res.getIdentifier("appfilter","xml",id)
            if(xml!=0) res.getXml(xml).use { pack.parse(it) }
            else res.assets.open("appfilter.xml").use { stream ->
                val parser=Xml.newPullParser(); parser.setInput(stream,"UTF-8"); pack.parse(parser)
            }
            return pack
        }
    }
}
