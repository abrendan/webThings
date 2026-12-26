package com.abrendan.webthings.companion;

import android.graphics.PointF;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.MotionEvent;

/** Only the already-claimed Quickstep upward gesture participates. Communicate
 * one of five dock slots, not input events, to the foreground dock renderer. */
final class DockPull {
    private final Session session;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean showing,pending;
    private int slot=-1;
    private float anchor;
    private final Runnable pause=this::show;
    DockPull(Session session){this.session=session;}
    private void show(){
        pending=false;
        if(session.wave && session.active() && slot>=0)showing=session.send(2,slot);
    }
    boolean consume(MotionEvent e,PointF down){
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_MOVE:
                DisplayMetrics dm=session.metrics();
                float up=down.y-e.getY();
                int index=up<18*dm.density?-1:Math.max(0,Math.min(4,(int)(5*e.getX()/dm.widthPixels)));
                if(showing){if(slot!=index){slot=index;session.send(2,index);}break;}
                if(index<0 || up<26*dm.density || up>dm.heightPixels*.34f || Math.abs(e.getX()-down.x)>up){cancel();break;}
                slot=index;
                if(!pending || Math.abs(up-anchor)>10*dm.density){
                    handler.removeCallbacks(pause);pending=true;anchor=up;handler.postDelayed(pause,350);
                }
                break;
            case MotionEvent.ACTION_UP:
                boolean handled=showing && session.active() && session.send(3,slot);
                if(handled)showing=false;
                cancel();return handled;
            default:cancel();
        }
        return false;
    }
    void cancel(){
        handler.removeCallbacks(pause);pending=false;
        if(showing)session.send(3,-1);
        showing=false;slot=-1;
    }
}
