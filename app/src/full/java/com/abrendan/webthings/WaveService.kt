package com.abrendan.webthings

import android.app.*
import android.content.*
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.*
import kotlin.math.*

/** Opt-in visible handle, not a replacement for SystemUI or an input monitor. */
class WaveService:Service(){
    companion object {
        internal var instance:WaveService?=null
            private set
        internal var homeVisible=false
        internal var problem=""
        internal fun visibility(visible:Boolean){homeVisible=visible;instance?.refresh()}
    }
    internal val companionLink by lazy {CompanionLink(this)}
    private val prefs by lazy {getSharedPreferences("home",MODE_PRIVATE)}
    private val wm by lazy {getSystemService(WindowManager::class.java)}
    private val locked get()=getSystemService(KeyguardManager::class.java).isKeyguardLocked
    private val root by lazy {RootCards(applicationInfo.sourceDir)}
    private val density get()=resources.displayMetrics.density
    private fun dp(n:Int)=(density*n).roundToInt()
    private lateinit var grip:FrameLayout
    private var layer:WaveLayer?=null
    private var x=0f; private var y=0f; private var startX=0f;private var startY=0f
    private var pressed=false;private var wave=false;private var previewing=false
    private var holdY=0f
    private var directPull=false
    private var landing:WaveLayer?=null
    private var frame:RootCard?=null
    private val up get()=startY-y
    private val height get()=resources.displayMetrics.heightPixels.toFloat()
    private fun enabled(action:Shortcut)=prefs.getBoolean(action.name,action!=Shortcut.RAISE)
    private val available get()=prefs.getBoolean("plus",false) && prefs.getBoolean("root",false) && Settings.canDrawOverlays(this)
    private val screen=object:BroadcastReceiver(){
        override fun onReceive(c:Context,i:Intent){if(i.action==Intent.ACTION_SCREEN_OFF){HomeHandoff.clear();hide()} else refresh()}
    }
    override fun onBind(i:Intent?)=null
    override fun onCreate(){
        super.onCreate()
        grip=FrameLayout(this).apply {
            contentDescription="webThings • swipe up for cards, hold for Wave"
            addView(View(this@WaveService).apply {
                background=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(Color.WHITE,0xffa3b5be.toInt())).apply {
                    cornerRadius=dp(4).toFloat();setStroke(dp(1),0x99000000.toInt())
                };elevation=dp(3).toFloat()
            },FrameLayout.LayoutParams(dp(56),dp(5),Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {bottomMargin=dp(2)})
            setOnTouchListener {_,event-> gesture(event);true}
        }
        registerReceiver(screen,IntentFilter(Intent.ACTION_SCREEN_OFF).apply {addAction(Intent.ACTION_USER_PRESENT);addAction(Intent.ACTION_SCREEN_ON)})
    }
    override fun onStartCommand(i:Intent?,flags:Int,id:Int):Int {
        if(i?.action=="stop" || !available){disable("");return START_NOT_STICKY}
        val manager=getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("wave","Root+ handle",NotificationManager.IMPORTANCE_LOW))
        val stop=PendingIntent.getService(this,0,Intent(this,WaveService::class.java).setAction("stop"),PendingIntent.FLAG_IMMUTABLE)
        val notice=Notification.Builder(this,"wave").setSmallIcon(R.drawable.launcher).setContentTitle("webThings · Root+")
            .setContentText("The gesture handle is active above navigation.").setOngoing(true)
            .addAction(Notification.Action.Builder(android.R.drawable.ic_delete,"Switch to Root",stop).build()).build()
        try {startForeground(140,notice);instance=this;problem="";refresh();companionLink.connect()} catch(_:RuntimeException){disable("Android blocked the gesture service.")}
        return START_NOT_STICKY
    }
    private fun params(w:Int,h:Int,touch:Boolean)=WindowManager.LayoutParams(w,h,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_SECURE or
            (if(touch) WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE),PixelFormat.TRANSLUCENT).apply {
        gravity=Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        if(Build.VERSION.SDK_INT>=30){
            setFitInsetsTypes(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or
                (if(touch) WindowInsets.Type.mandatorySystemGestures() else 0))
            if(touch)setFitInsetsIgnoringVisibility(true)
        }
        if(touch)y=dp(if(enabled(Shortcut.RAISE))24 else 0)
    }
    private fun refresh(){
        if(!available){disable("Display over other apps is off.");return}
        if(homeVisible && !locked && landing!=null && landing===layer){
            // Keep the retiring surface until the first Home draw, not the
            // beginning of onResume. The grip should no longer be interactive.
            if(grip.parent!=null)runCatching {wm.removeViewImmediate(grip)}
            val view=landing ?: return
            view.postDelayed({if(view===landing && homeVisible){
                view.animate().alpha(0f).setDuration(75).withEndAction {if(view===layer)cancel()}.start()
            }},68)
            return
        }
        if(homeVisible || locked){hide();return}
        if(landing!=null)cancel()
        grip.getChildAt(0).visibility=if(enabled(Shortcut.HINT))View.VISIBLE else View.INVISIBLE
        if(grip.parent==null)try {wm.addView(grip,params(dp(104),dp(if(enabled(Shortcut.RAISE))30 else 17),true))}catch(_:RuntimeException){disable("Android could not attach the handle.")}
    }
    private fun hide(){cancel();if(grip.parent!=null)runCatching {wm.removeViewImmediate(grip)}}
    private fun disable(reason:String){problem=reason;prefs.edit().putBoolean("plus",false).apply();hide();stopSelf()}
    override fun onDestroy(){companionLink.stop();if(instance===this)instance=null;unregisterReceiver(screen);hide();root.shutdown();super.onDestroy()}
    private fun cancel(){
        landing=null;directPull=false;grip.removeCallbacks(waveTimeout);frame=null;pressed=false;wave=false;previewing=false;grip.removeCallbacks(hold);root.cancel()
        layer?.let {v-> v.animate().cancel();if(v.parent!=null)runCatching{wm.removeViewImmediate(v)}};layer=null
    }
    private fun showLayer():Boolean {
        if(layer!=null)return true
        return try {layer=WaveLayer(this);wm.addView(layer,params(-1,-1,false));true}
        catch(_:RuntimeException){disable("Gesture overlay unavailable.");false}
    }
    private val hold=Runnable {
        val still=hypot(x-startX,y-startY)<=ViewConfiguration.get(this).scaledTouchSlop
        if(pressed && !locked && enabled(Shortcut.WAVE) && (still || up>dp(19)) && up<pullRange(height,density) && abs(y-holdY)<dp(14) && showLayer()) {
            wave=true;root.cancel();grip.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            layer?.wave(x,up)
        }
    }
    private val waveTimeout=Runnable {if(!pressed)cancel()}
    // The companion sends only bounded progress, once Quickstep owns a vertical pull.
    internal fun nativePull(release:Boolean,distanceDp:Int){
        if(pressed || !available || homeVisible || locked)return
        if(distanceDp<0){if(directPull)cancel();return}
        val distance=distanceDp*density
        val range=pullRange(height,density)
        // Pull length never selects the drawer inside an app.
        val action=pullAction(0f,distance,height,density){it==Shortcut.HOME && enabled(it)}
        grip.removeCallbacks(waveTimeout)
        if(!release){
            if(!directPull){
                cancel();directPull=true
                if(!showLayer())return
                root.execute("gesture",fail={if(directPull)layer?.fallback()}){cards->
                    if(directPull && !locked && !homeVisible){frame=cards.firstOrNull();layer?.snapshot(frame)}
                }
            }
            layer?.pull(distance,0f,action,range)
            grip.postDelayed(waveTimeout,5000)
            return
        }
        directPull=false;root.cancel()
        val current=layer
        val commit=action==Shortcut.HOME
        current?.settle(commit)
        if(commit){
            // Allow Quickstep to finish its cancel before asking Android to show HOME.
            grip.postOnAnimation {
                if(!pressed && !locked && !homeVisible && layer===current && available && companionLink.active)
                    home(false,true)
            }
        }
        grip.postDelayed({if(layer===current)cancel()},if(commit)650L else 170L)
    }
    internal fun nativeWave(release:Boolean,index:Int,pose:Int){
        if(pressed || !available || homeVisible || locked || !enabled(Shortcut.WAVE))return
        grip.removeCallbacks(waveTimeout)
        if(!release){
            if(directPull){directPull=false;root.cancel();frame=null}
            if(!showLayer())return
            val w=resources.displayMetrics.widthPixels
            if(pose in 1..65535)layer?.wave(((pose shr 8)+.5f)*w/256f,(pose and 255)*density,index.takeIf {it>=0})
            else layer?.wave((index+.5f)*w/5,if(index<0)0f else dp(54).toFloat())
            grip.postDelayed(waveTimeout,4000)
        }else{
            val choice=layer?.targets?.getOrNull(index);val shown=layer!=null
            cancel()
            if(shown && index>=0)grip.postDelayed({
                if(!locked && available && companionLink.active){if(index==4)home(true) else if(choice!=null)launch(choice)}
            },65)
        }
    }
    private fun gesture(e:MotionEvent){
        if(!available || locked || homeVisible || e.pointerCount>1 || e.actionMasked==MotionEvent.ACTION_CANCEL){cancel();return}
        x=e.rawX;y=e.rawY
        if(e.actionMasked==MotionEvent.ACTION_DOWN){
            cancel();pressed=true;startX=x;startY=y;holdY=y
            if(enabled(Shortcut.WAVE))grip.postDelayed(hold,270)
            return
        }
        if(!pressed)return
        val dx=x-startX
        val action=pullAction(dx,up,height,density,::enabled)
        if(e.actionMasked==MotionEvent.ACTION_MOVE){
            if(wave){layer?.wave(x,up);return}
            if(layer==null && (up>dp(10) || abs(dx)>dp(22))){
                if(!showLayer())return
            }
            if(abs(y-holdY)>dp(9) || (up>dp(19) && startY-holdY<=dp(19))){
                grip.removeCallbacks(hold);holdY=y
                if(up>dp(19))grip.postDelayed(hold,230)
            }
            if(!previewing && up>dp(16) && abs(dx)<up && enabled(Shortcut.HOME)){
                previewing=true
                root.execute("gesture",fail={if(pressed && !wave)layer?.fallback()}) {cards->
                    if(pressed && !wave && !locked){frame=cards.firstOrNull();layer?.snapshot(frame)}
                }
            }
            layer?.pull(up,dx,action,pullRange(height,density))
        } else if(e.actionMasked==MotionEvent.ACTION_UP){
            pressed=false;grip.removeCallbacks(hold)
            if(wave){
                val index=layer?.selection(x,up)
                val intent=index?.let {layer?.targets?.getOrNull(it)}
                cancel()
                if(index==4)home(true) else if(intent!=null)launch(intent)
            } else when(action){
                Shortcut.SWITCH->{cancel();root.execute(if(dx<0)"switchLeft" else "switchRight",fail={notice("No other task available")}){}}
                Shortcut.HOME->{
                    root.cancel();val current=layer
                    current?.settle(true);home(false)
                    grip.postDelayed({if(layer===current)cancel()},650)
                }
                else->{val current=layer;current?.settle(false);grip.postDelayed({if(layer===current)cancel()},170)}
            }
        }
    }
    private fun home(drawer:Boolean,direct:Boolean=false){
        if(!drawer)companionLink.homeRoute(if(direct)"Direct pull" else "webThings handle")
        if(!drawer && frame?.image!=null){
            landing=layer
            val view=landing
            view?.postDelayed({if(view===landing)cancel()},650)
        }
        HomeHandoff.begin(drawer,if(wave || drawer)null else frame)
        // Use the same Home task as the system. A component-only launch can
        // create a second, standard task with a separate activity transition.
        val home=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        if(home.resolveActivity(packageManager)?.packageName!=packageName)home.setClass(this,HomeActivity::class.java)
        launch(home.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION))
    }
    private fun launch(i:Intent){try{startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))}catch(_:RuntimeException){HomeHandoff.clear();notice("Could not open app")}}
    private fun notice(message:String)=Toast.makeText(this,message,Toast.LENGTH_SHORT).show()
}
internal object HomeHandoff {
    private var frame:RootCard?=null
    var drawer=false
    var pending=false
        private set
    private val timer=Handler(Looper.getMainLooper())
    private val expire=Runnable {clear()}
    fun begin(openDrawer:Boolean,card:RootCard?){
        clear();pending=true;drawer=openDrawer;frame=card?.takeIf {it.image!=null};timer.postDelayed(expire,1100)
    }
    fun take():RootCard?=frame.also {clear()}
    fun clear(){timer.removeCallbacks(expire);frame=null;drawer=false;pending=false}
}
