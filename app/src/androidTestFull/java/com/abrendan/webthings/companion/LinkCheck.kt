package com.abrendan.webthings.companion

import android.app.Application
import android.app.BroadcastOptions
import android.content.Intent
import android.graphics.RectF
import android.os.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

// Test-only loopback checks Android 14 broadcast identity, the HOME role,
// a partial feature response and explicit disconnection, without a hook runtime.
fun checkLink(app:Application){
    val receiver=Session()
    receiver.features=5
    receiver.attach(app)
    val done=CountDownLatch(1)
    val hover=CountDownLatch(1);val picked=CountDownLatch(1);val home=CountDownLatch(1)
    val endpoint=Messenger(Handler(Looper.getMainLooper()){m->
        if(m.what==1 && m.arg1==42 && m.arg2==261)done.countDown()
        if(m.what==2 && m.arg1==2)hover.countDown()
        if(m.what==3 && m.arg1==2)picked.countDown()
        if(m.what==6 && m.arg1>100)home.countDown()
        true
    })
    fun send(intent:Intent)=app.sendBroadcast(intent.setAction(app.packageName+".ROOT_PLUS_V2").setPackage(app.packageName),
        null,BroadcastOptions.makeBasic().setShareIdentityEnabled(true).toBundle())
    try {
        send(Intent().putExtra("direct",true).putExtra("recents",true).putExtra("wave",true).putExtra("peer",endpoint).putExtra("attempt",42).putExtra("card",RectF(20f,100f,650f,600f)))
        check(done.await(4,TimeUnit.SECONDS)){"Missing companion handshake"}
        val pull=DockPull(receiver)
        val dm=app.resources.displayMetrics
        val down=android.graphics.PointF(dm.widthPixels*.5f,dm.heightPixels.toFloat())
        fun motion(kind:Int,dp:Int):Boolean {
            val now=SystemClock.uptimeMillis()
            val event=android.view.MotionEvent.obtain(now,now,kind,down.x,down.y-dp*dm.density,0)
            return try {pull.consume(event,down)} finally {event.recycle()}
        }
        check(!pull.begin(120f,40f)){"Sideways quick switch was claimed"}
        check(pull.begin(0f,42*dm.density));motion(android.view.MotionEvent.ACTION_MOVE,42)
        check(hover.await(2,TimeUnit.SECONDS)){"Stationary first move did not open Wave"}
        check(motion(android.view.MotionEvent.ACTION_UP,42))
        check(picked.await(2,TimeUnit.SECONDS) && home.count==1L){"Wave also triggered Home"}
        check(pull.begin(0f,120*dm.density));motion(android.view.MotionEvent.ACTION_MOVE,130)
        check(motion(android.view.MotionEvent.ACTION_UP,140))
        check(home.await(2,TimeUnit.SECONDS) && !pull.direct())
        send(Intent().putExtra("stop",true))
        repeat(30){if(!receiver.connected())return;Thread.sleep(50)}
        error("Companion did not disconnect")
    }finally{receiver.detach()}
}
