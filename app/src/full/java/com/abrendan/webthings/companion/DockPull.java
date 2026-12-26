package com.abrendan.webthings.companion;

import android.graphics.PointF;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.MotionEvent;

/** Only the already-claimed Quickstep upward gesture participates. Communicate
 * bounded pull progress and dock selection, not input events, to webThings. */
final class DockPull {
    private final Session session;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean showing,pending,direct;
    boolean direct(){return direct;}
    private int distance(float up){return Math.max(0,Math.min(512,Math.round(up/session.metrics().density)));}
    // Only the first move that Quickstep itself claimed may choose the axis.
    boolean begin(float dx,float up){
        if(!session.direct || up<=Math.abs(dx)*1.25f || !session.active())return false;
        direct=session.send(5,distance(up));if(direct)session.directMotion();return direct;
    }
    private int slot=-1,pose;
    private float anchor;
    private final Runnable pause=this::show;
    DockPull(Session session){this.session=session;}
    private void show(){
        pending=false;
        if(session.wave && session.active() && slot>=0)showing=session.send(2,slot,pose);
    }
    boolean consume(MotionEvent e,PointF down){
        if(direct)session.directMotion();
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_MOVE:
                DisplayMetrics dm=session.metrics();
                float up=down.y-e.getY();
                int index=up<18*dm.density?-1:Math.max(0,Math.min(4,(int)(5*e.getX()/dm.widthPixels)));
                if(showing && slot>=0 && index>=0 && Math.abs(e.getX()-(slot+.5f)*dm.widthPixels/5)<dm.widthPixels*.114f)index=slot;
                // Only bounded dock geometry, while the user is operating Wave.
                int nextPose=(Math.max(0,Math.min(255,(int)(256*e.getX()/dm.widthPixels)))<<8)
                        | Math.max(0,Math.min(255,(int)(up/dm.density)));
                if(showing){if(slot!=index || pose!=nextPose){slot=index;pose=nextPose;session.send(2,index,pose);}break;}
                pose=nextPose;
                if(direct && !session.send(5,distance(up))){cancel();break;}
                if(!session.wave || index<0 || up<19*dm.density || up>Math.min(dm.heightPixels*.32f,124*dm.density) || Math.abs(e.getX()-down.x)>up){
                    handler.removeCallbacks(pause);pending=false;break;
                }
                slot=index;
                if(!pending || Math.abs(up-anchor)>10*dm.density){
                    handler.removeCallbacks(pause);pending=true;anchor=up;handler.postDelayed(pause,190);
                }
                break;
            case MotionEvent.ACTION_UP:
                if(showing && down.y-e.getY()<=18*session.metrics().density)slot=-1;
                boolean handled=session.active() && (showing ? session.send(3,slot)
                        : direct && session.send(6,distance(down.y-e.getY())));
                if(handled){showing=false;direct=false;}
                cancel();return handled;
            default:cancel();
        }
        return false;
    }
    void cancel(){
        handler.removeCallbacks(pause);pending=false;
        if(showing)session.send(3,-1);else if(direct)session.send(6,-1);
        direct=false;
        showing=false;slot=-1;
    }
}
