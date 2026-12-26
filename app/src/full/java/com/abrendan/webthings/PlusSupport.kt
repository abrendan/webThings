package com.abrendan.webthings

import android.content.Intent
import android.net.Uri
import android.provider.Settings

internal fun HomeActivity.initializeEdition() = Unit
internal fun HomeActivity.plusActive()=prefs.getBoolean("plus",false) && Settings.canDrawOverlays(this) && WaveService.instance!=null
internal fun HomeActivity.showHome()=WaveService.visibility(true)
internal fun HomeActivity.leaveHome()=WaveService.visibility(false)
internal fun HomeActivity.prepareDeparture(){updateTarget();WaveService.instance?.companionLink?.connect()}
internal fun HomeActivity.restorePlus(){if(prefs.getBoolean("plus",false) && WaveService.instance==null)startPlus()}
internal fun HomeActivity.moduleOption():Option?=if(mode==Mode.PLUS)Option("LSPosed integration",WaveService.instance?.companionLink?.state ?: "Off"){companionGuide()} else null

internal fun HomeActivity.stopPlus(){
        prefs.edit().putBoolean("plus",false).apply()
        stopService(Intent(this,WaveService::class.java))
    }
internal fun HomeActivity.startPlus(){
        if(!rootEnabled || !Settings.canDrawOverlays(this) || !foreground || locked){stopPlus();return}
        prefs.edit().putBoolean("plus",true).apply()
        updateTarget()
        try {startForegroundService(Intent(this,WaveService::class.java))}
        catch(_:RuntimeException){stopPlus();toast("Handle blocked. Root mode is still available.")}
    }
internal fun HomeActivity.companionGuide(){
        val variant=CompanionLink.variant
        val legacy=CompanionLink.legacy(this)
        val service=WaveService.instance
        val enabled=prefs.getBoolean("companion",false)
        val status=when {
            variant==null->"Native integration requires Android 14 or 17. The regular Root+ handle, Root and Normal work independently."
            service==null->"Built in. Start Root+ first."
            else->"Built in · ${service.companionLink.state}"
        }
        val options=mutableListOf<Option>()
        if(variant!=null && service!=null){
            options.add(Option(if(enabled)"Disconnect module" else "Connect module"){
                prefs.edit().putBoolean("companion",!enabled).apply()
                updateTarget();service.companionLink.connect();companionGuide()
            })
            if(enabled){
                options.add(Option("Check connection"){updateTarget();service.companionLink.connect();companionGuide()})
                val native=prefs.getBoolean("nativeRecents",true)
                if(native){
                    val direct=prefs.getBoolean("directPull",true)
                    options.add(Option(if(direct)"Use system motion" else "Use direct pull"){
                        prefs.edit().putBoolean("directPull",!direct).apply();service.companionLink.connect();companionGuide()
                    })
                }
                options.add(Option(if(native)"Use Android Recents" else "Use webThings cards"){
                    prefs.edit().putBoolean("nativeRecents",!native).apply();service.companionLink.connect();companionGuide()
                })
            }
        }
        options.add(Option("Default home app"){open(Intent(Settings.ACTION_HOME_SETTINGS))})
        options.add(Option("Root+ setup"){plusGuide()})
        panels.guide("Integration",listOf("$status" to if(legacy)"Old companion detected. Disable and uninstall the standalone module first, then enable webThings itself and reboot." else "Included in Full. Android 14 (Q25) and 17 (P26) are selected automatically. No separate APK is needed.",
            "Last Home route" to ((service?.companionLink?.lastHome ?: "Not connected")+". Recents fallback is a backup, not a warning. If it appears here, Android showed Overview first."),
            "1 · Prepare" to "Set webThings as Home. Use LSPosed with modern API 101 or later. Enable webThings itself for com.android.launcher3 only. Restart the phone.",
            "2 · Connect" to "Start Root+ and tap Connect module. Direct pull lets webThings control movement after Android recognizes the swipe. Enable Pull for cards and Wave Launcher in Gestures. Pull up a little, pause for Wave, then slide across and release. Use system motion to revert. Recents fallback alone cannot replace the animation.",
            "Recovery" to "Disconnect here or switch to Root or Normal. If navigation fails, disable webThings in LSPosed and reboot. Never enable it for SystemUI or Android Framework."),options)
        if(service?.companionLink?.state=="Checking…")stage.postDelayed({if(panels.pageTitle=="Integration" && foreground && !isDestroyed)companionGuide()},3000)
    }
internal fun HomeActivity.updateTarget(){
        if(stage.width>0 && stage.height>0 && !search.isShown)CompanionLink.target=cardDestination(stage,stacked)
    }
internal fun HomeActivity.plusGuide(){
        val overlay=Settings.canDrawOverlays(this)
        val supported=android.os.Build.VERSION.SDK_INT>=31
        val status=when {
            !supported->"Android 12 or later required."
            !rootEnabled->"First approve webThings in your existing superuser manager."
            !overlay->"Choose webThings in Android Settings and enable Display over other apps, then come back."
            mode==Mode.PLUS->if(enabled(Shortcut.HINT))"Connected. The handle hides on Home and while locked." else "Connected. The hint is hidden. Hold just above the bottom center to open Wave."
            else->WaveService.problem.ifEmpty {"Ready to start. Android may ask to show a notification with a Stop action."}
        }
        val actions=mutableListOf<Option>()
        if(supported)actions.add(when {
            !rootEnabled->Option("1 · Request root"){requestMode(Mode.PLUS)}
            !overlay->Option("2 · Allow display over apps"){
                setup=true
                if(!open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName"))))setup=false
            }
            mode!=Mode.PLUS->Option("3 · Start Root+"){
                startPlus();panels.hide()
                if(android.os.Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
                    requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),140)
                stage.postDelayed({if(foreground && !isDestroyed)plusGuide()},550)
            }
            else->Option("Stop handle · use Root"){stopPlus();chooseMode()}
        })
        actions.add(Option("LSPosed integration"){companionGuide()})
        actions.add(Option("Customize gestures"){gesturePage(true)})
        actions.add(Option("All modes"){chooseMode()})
        panels.guide("Root+",listOf("Handle mode · no module needed" to status,
            "Root+ compatibility" to "Targets Zinwa Q25 and P26. Emulator checks only; not physically verified. For system gestures see LSPosed integration below.",
            "Above the navigation bar" to "Hold the center handle without swiping to open Wave, then slide up to an app. Start above Android’s navigation area. Pull up for cards at any distance or sideways to switch. Hide the hint or raise the handle in Gestures. Without the integration, Android controls system Recents.",
            "Privacy & recovery" to "Pulling requests a still Android task preview, not live video. Some apps hide overlays. Stop from the notification or choose Normal in Modes. Revoke display permission in Android Settings if needed."),actions)
    }
