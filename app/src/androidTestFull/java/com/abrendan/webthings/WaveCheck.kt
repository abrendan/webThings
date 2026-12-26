package com.abrendan.webthings

import android.app.Instrumentation
import android.app.Activity
import android.content.*
import android.os.*
import android.view.*
import android.view.inspector.WindowInspector
import android.widget.*

/** Runs in the test APK only. Exercise the real foreground service and WindowManager
 * independently of su; the helper's frame protocol is checked in square.sh. */
class WaveCheck:Instrumentation(){
    private var settingsTask=-1
    override fun onCreate(arguments:Bundle?){ super.onCreate(arguments);settingsTask=arguments?.getString("settingsTask")?.toIntOrNull() ?: -1;start() }
    private fun views(view:View):List<View> = listOf(view) + if(view is ViewGroup)
        (0 until view.childCount).flatMap {views(view.getChildAt(it))} else emptyList()
    private fun find(predicate:(View)->Boolean):View? {
        var result:View?=null
        runOnMainSync {result=WindowInspector.getGlobalWindowViews().flatMap {views(it)}.firstOrNull {it.isShown && it.width>0 && predicate(it)}}
        return result
    }
    private fun waitFor(name:String,condition:()->Boolean){
        repeat(60){if(condition())return;Thread.sleep(100)}
        error("Timeout: $name")
    }
    override fun onStart(){
        val prefs=targetContext.getSharedPreferences("home",Context.MODE_PRIVATE)
        val original=prefs.all
        val service=Intent(targetContext,WaveService::class.java)
        val result=runCatching {
            val home=startActivitySync(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            waitFor("home"){home.hasWindowFocus()}
            checkBackup(targetContext)
            com.abrendan.webthings.companion.checkLink(home.application)
            fun click(label:String){
                var button:View?=null
                waitFor(label){button=find {it.isClickable && (it.contentDescription==label || it is TextView && it.text.toString()==label)};button!=null}
                runOnMainSync {check(checkNotNull(button).performClick())}
            }
            fun changeIcon(label:String){
                var cell:View?=null
                waitFor("app icon"){cell=find {it.parent is GridLayout && it.isLongClickable};cell!=null}
                runOnMainSync {check(checkNotNull(cell).performLongClick())}
                click("Change icon");click(label)
            }
            click("Toggle launcher");Thread.sleep(400)
            changeIcon("Camera")
            check(prefs.all.any {it.key.startsWith("icon:") && it.value=="CAMERA"})
            changeIcon("Use launcher style")
            check(prefs.all.none {it.key.startsWith("icon:")})
            click("Toggle launcher");Thread.sleep(400)
            val title=find {it is TextView && it.text.toString()=="webThings ▾"} as TextView
            runOnMainSync {check(title.textSize<=12.1f*home.resources.displayMetrics.density && title.layout.getEllipsisCount(0)==0 && title.layout.getLineEnd(0)==title.text.length)}
            // Simulate Quickstep's v1 callback, including its correlation token.
            val token=ParcelUuid(java.util.UUID.randomUUID())
            val target=android.graphics.RectF(60f,80f,600f,650f)
            val received=java.util.concurrent.CountDownLatch(1)
            val reply=Messenger(Handler(Looper.getMainLooper()){msg->
                if(msg.obj==token && msg.data.getParcelable("gesture_nav_contract_icon_position",android.graphics.RectF::class.java)==target)received.countDown()
                true
            })
            val request=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).putExtra(HomeContract.EXTRA,Bundle().apply {
                putParcelable("android.intent.extra.USER",android.os.Process.myUserHandle())
                putParcelable("android.intent.extra.COMPONENT_NAME",ComponentName("com.android.settings","com.android.settings.Settings"))
                putParcelable("android.intent.extra.REMOTE_CALLBACK",Message.obtain().apply {obj=token;replyTo=reply})
            })
            check(HomeContract.respond(request,target));check(received.await(2,java.util.concurrent.TimeUnit.SECONDS))
            check(!HomeContract.respond(request,target))
            if(settingsTask>0){
                var requested=false
                runOnMainSync {requested=bringCardForward(home,TaskKey(settingsTask,"com.android.settings"))}
                check(requested)
                waitFor("live Settings task"){uiAutomation.rootInActiveWindow?.packageName=="com.android.settings"}
                check(uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME))
                waitFor("return from Settings"){
                    uiAutomation.rootInActiveWindow?.packageName==targetContext.packageName &&
                        find {it is TextView && it.hasWindowFocus() && it.text.toString()=="webThings ▾"}!=null
                }
            }
            // Only the throwaway emulator test profile is used. No root grants or device changes.
            prefs.edit().putBoolean("HINT",true).putBoolean("RAISE",false).putBoolean("root",true).putBoolean("plus",true).putBoolean("WAVE",true).putBoolean("HOME",false).commit()
            runOnMainSync {targetContext.startForegroundService(service)}
            waitFor("foreground service"){WaveService.instance!=null}
            check(find {it.contentDescription?.startsWith("webThings •")==true}==null)
            runOnMainSync {WaveService.visibility(false)}
            var handle:View?=null
            waitFor("handle"){handle=find {it.contentDescription?.startsWith("webThings •")==true};handle!=null}
            val xy=IntArray(2)
            runOnMainSync {val v=checkNotNull(handle);v.getLocationOnScreen(xy);xy[0]+=v.width/2;xy[1]+=v.height/2}
            var start=SystemClock.uptimeMillis()
            fun send(action:Int,dx:Int,dy:Int){
                val event=MotionEvent.obtain(start,SystemClock.uptimeMillis(),action,(xy[0]+dx).toFloat(),(xy[1]+dy).toFloat(),0)
                event.source=InputDevice.SOURCE_TOUCHSCREEN
                sendPointerSync(event);event.recycle();Thread.sleep(40)
            }
            send(MotionEvent.ACTION_DOWN,0,0)
            send(MotionEvent.ACTION_MOVE,0,-120)
            waitFor("Wave icons"){find {it is ImageView && it.contentDescription=="Launcher"}!=null}
            send(MotionEvent.ACTION_MOVE,272,-125)
            waitFor("selected arrow"){find {it is TextView && it.text.toString()=="Launcher"}!=null}
            val arrow=checkNotNull(find {it is ImageView && it.contentDescription=="Launcher"})
            var before=0f
            runOnMainSync {before=arrow.translationY}
            send(MotionEvent.ACTION_MOVE,272,-175)
            runOnMainSync {check(arrow.translationY<before-20f){"Wave did not follow vertical drag"}}
            send(MotionEvent.ACTION_MOVE,0,0);send(MotionEvent.ACTION_UP,0,0)
            waitFor("cancel dock"){find {it is ImageView && it.contentDescription=="Launcher"}==null}
            runOnMainSync {WaveService.visibility(true)}
            waitFor("hidden handle"){find {it.contentDescription?.startsWith("webThings •")==true}==null}
            val oldY=xy[1]
            check(checkNotNull(handle).height<=18*home.resources.displayMetrics.density)
            prefs.edit().putBoolean("HINT",false).putBoolean("RAISE",true).commit()
            runOnMainSync {WaveService.visibility(false)}
            waitFor("invisible touch zone"){handle=find {it.contentDescription?.startsWith("webThings •")==true};handle!=null}
            runOnMainSync {
                val v=checkNotNull(handle) as ViewGroup
                check(!v.getChildAt(0).isShown);v.getLocationOnScreen(xy);xy[0]+=v.width/2;xy[1]+=v.height/2
                check(xy[1]<oldY)
            }
            start=SystemClock.uptimeMillis();send(MotionEvent.ACTION_DOWN,0,0)
            waitFor("stationary Wave hold"){find {it is ImageView && it.contentDescription=="Launcher"}!=null}
            send(MotionEvent.ACTION_UP,0,0)
            waitFor("cancel after hold"){find {it is ImageView && it.contentDescription=="Launcher"}==null}
            runOnMainSync {WaveService.visibility(true)}
        }
        targetContext.stopService(service)
        val restore=prefs.edit()
        for(key in listOf("root","plus","WAVE","HOME","RAISE","HINT")){
            val saved=original[key] as? Boolean
            if(saved==null)restore.remove(key) else restore.putBoolean(key,saved)
        }
        restore.commit()
        finish(if(result.isSuccess)Activity.RESULT_OK else Activity.RESULT_CANCELED,Bundle().apply {
            putString("result",result.exceptionOrNull()?.stackTraceToString() ?: "WAVE_CHECK_OK")
        })
    }
}
