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
    val endpoint=Messenger(Handler(Looper.getMainLooper()){m->
        if(m.what==1 && m.arg1==42 && m.arg2==261)done.countDown()
        true
    })
    fun send(intent:Intent)=app.sendBroadcast(intent.setAction(app.packageName+".ROOT_PLUS_V1").setPackage(app.packageName),
        null,BroadcastOptions.makeBasic().setShareIdentityEnabled(true).toBundle())
    try {
        send(Intent().putExtra("peer",endpoint).putExtra("attempt",42).putExtra("card",RectF(20f,100f,650f,600f)))
        check(done.await(4,TimeUnit.SECONDS)){"Missing companion handshake"}
        send(Intent().putExtra("stop",true))
        repeat(30){if(!receiver.connected())return;Thread.sleep(50)}
        error("Companion did not disconnect")
    }finally{receiver.detach()}
}
