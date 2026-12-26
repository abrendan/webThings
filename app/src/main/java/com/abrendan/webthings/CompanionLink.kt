package com.abrendan.webthings

import android.app.BroadcastOptions
import android.content.*
import android.content.pm.ApplicationInfo
import android.graphics.RectF
import android.os.*

/** The base APK never loads LSPosed. The framework side can only send a
 * version acknowledgement or a bounded dock selection to an active session. */
internal class CompanionLink(private val service:WaveService){
    companion object {
        const val HOST="com.android.launcher3"
        val variant get()=when(Build.VERSION.SDK_INT){34->"a14";37->"a17";else->null}
        val installedName get()="com.abrendan.webthings.companion.$variant"
        fun installed(context:Context)=variant!=null && runCatching {
            context.packageManager.getApplicationInfo(installedName,0).enabled
        }.getOrDefault(false)
        var target=RectF()
    }
    private val prefs=service.getSharedPreferences("home",Context.MODE_PRIVATE)
    private val main=Handler(Looper.getMainLooper())
    private var uid=-1
    private var attempt=0
    var lastHome="No Home gesture recorded yet"
        private set
    fun homeRoute(route:String){lastHome=route}
    var state="Off"
        private set
    var active=false
        private set
    private val timeout=Runnable {if(!active){state="No reply · check LSPosed scope and reboot";runCatching {broadcast(Intent().putExtra("stop",true))};uid=-1}}
    private val endpoint=Messenger(Handler(Looper.getMainLooper()){msg->
        if(uid<0 || msg.sendingUid!=uid || !prefs.getBoolean("companion",false) || !prefs.getBoolean("plus",false))return@Handler true
        when(msg.what){
            1->if(msg.arg1==attempt){main.removeCallbacks(timeout);val bits=msg.arg2
                val features=listOf("Bottom swipe","Home animation","Wave","Overview button","Recents fallback only","Direct pull").filterIndexed {i,_->
                    bits and (1 shl i)!=0 && (i!=4 || bits and 33==0)
                }
                active=bits==0 || features.isNotEmpty()
                state=when {
                    bits==0->"Connected · update companion"
                    !active->"Linked · no compatible Quickstep features"
                    else->"Connected · "+features.joinToString(" · ")
                }}
            2,3->if(active && msg.arg1 in -1..4)service.nativeWave(msg.what==3,msg.arg1,msg.arg2)
            5,6->if(active && msg.arg1 in -1..512 && prefs.getBoolean("nativeRecents",true))service.nativePull(msg.what==6,msg.arg1)
            7->if(active)when(msg.arg1){1->homeRoute("Recents fallback");2->homeRoute("Quickstep → Home")}
            4->{active=false;uid=-1;state="Set webThings as Home"}
        };true
    })
    private fun broadcast(intent:Intent){
        if(Build.VERSION.SDK_INT>=34)service.sendBroadcast(intent.setAction("com.abrendan.webthings.ROOT_PLUS_V1").setPackage(HOST),
            null,BroadcastOptions.makeBasic().setShareIdentityEnabled(true).toBundle())
    }
    fun connect(){
        if(!prefs.getBoolean("companion",false)){stop();return}
        if(!installed(service) || target.isEmpty){stop();state="Not available";return}
        try {
            if(!service.getSystemService(android.app.role.RoleManager::class.java).isRoleHeld(android.app.role.RoleManager.ROLE_HOME)){
                stop();state="Set webThings as Home";return
            }
            val info=service.packageManager.getApplicationInfo(HOST,0)
            if(!info.enabled || info.flags and ApplicationInfo.FLAG_SYSTEM==0){stop();state="Unsupported launcher";return}
            uid=info.uid;attempt++;active=false;state="Checking…"
            main.removeCallbacks(timeout);main.postDelayed(timeout,2800)
            broadcast(Intent().putExtra("peer",endpoint).putExtra("card",target).putExtra("attempt",attempt)
                .putExtra("direct",prefs.getBoolean("HOME",true) && prefs.getBoolean("directPull",true))
                .putExtra("wave",prefs.getBoolean("WAVE",true)).putExtra("recents",prefs.getBoolean("nativeRecents",true)))
        }catch(_:Exception){stop();state="Launcher unavailable"}
    }
    fun stop(){
        main.removeCallbacks(timeout)
        if(uid>=0)runCatching {broadcast(Intent().putExtra("stop",true))}
        uid=-1;active=false;state="Off";lastHome="No Home gesture recorded yet"
    }
}
