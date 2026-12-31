package com.abrendan.webthings

import android.content.*
import android.graphics.*
import android.net.*
import android.os.BatteryManager
import android.view.View

/** Local status indicators while Android's own clock is hidden. */
internal class StatusStrip(context:Context): View(context) {
    private val network=context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val level=RectF()
    private val arc=RectF()
    private var battery=0
    private var wifi=false
    private var online=false
    private val receiver=object:BroadcastReceiver(){
        override fun onReceive(ctx:Context,intent:Intent){
            battery=(intent.getIntExtra(BatteryManager.EXTRA_LEVEL,0)*100 / intent.getIntExtra(BatteryManager.EXTRA_SCALE,100).coerceAtLeast(1)).coerceIn(0,100)
            invalidate()
        }
    }
    private val monitor=object:ConnectivityManager.NetworkCallback(){
        override fun onCapabilitiesChanged(n:Network,c:NetworkCapabilities) { post { update() } }
        override fun onLost(n:Network) { post { update() } }
    }
    private fun update(){
        val caps=network.getNetworkCapabilities(network.activeNetwork)
        online=caps!=null; wifi=caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)==true
        contentDescription=if(wifi) "Wi-Fi" else if(online) "Connected" else "Offline"
        invalidate()
    }
    override fun onAttachedToWindow(){
        super.onAttachedToWindow(); update()
        context.registerReceiver(receiver,IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        network.registerDefaultNetworkCallback(monitor)
    }
    override fun onDetachedFromWindow(){
        network.unregisterNetworkCallback(monitor); context.unregisterReceiver(receiver); super.onDetachedFromWindow()
    }
    override fun onDraw(c:Canvas){
        // One scale for both axes, so icons keep their shape on every bar height.
        val scale=minOf(width/56f,height/28f)
        c.translate(width-56f*scale,(height-28f*scale)/2);c.scale(scale,scale)
        paint.color=Color.WHITE; paint.style=Paint.Style.STROKE; paint.strokeWidth=1.6f
        c.drawRoundRect(37f,7f,46f,22f,1.5f,1.5f,paint); c.drawLine(40f,5f,43f,5f,paint)
        if(wifi){
            for(r in 6..15 step 4){ arc.set(21f-r,21f-r,21f+r,21f+r); c.drawArc(arc,226f,88f,false,paint) }
            paint.style=Paint.Style.FILL; c.drawCircle(21f,20f,1.8f,paint)
        } else {
            c.drawCircle(21f,14f,7f,paint)
            if(online){c.drawOval(18f,7f,24f,21f,paint);c.drawLine(14f,14f,28f,14f,paint)}
            else c.drawLine(14f,21f,28f,7f,paint)
        }
        paint.style=Paint.Style.FILL; paint.color=if(battery<16) 0xffff714a.toInt() else 0xff99e847.toInt()
        level.set(38.5f,20.5f-battery*.12f,44.5f,20.5f); c.drawRect(level,paint)
    }
}
