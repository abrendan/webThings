package com.abrendan.webthings.companion;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.view.View;

/** Some Launcher3 builds inline gesture decisions. Only redirect a real,
 * foreground fallback Overview, never a background quick-switch animation. */
final class OverviewFallback implements Application.ActivityLifecycleCallbacks {
    private static final String OVERVIEW="com.android.quickstep.RecentsActivity";
    private final Session session;
    private Activity current;
    private final Runnable check=this::checkFocus;
    OverviewFallback(Session session){this.session=session;}
    static void register(Application app,Session session){
        try {
            if(!Activity.class.isAssignableFrom(app.getClassLoader().loadClass(OVERVIEW)))return;
            app.registerActivityLifecycleCallbacks(new OverviewFallback(session));
            session.features|=16;
        }catch(ClassNotFoundException | RuntimeException | LinkageError unsupported){ /* keep system Overview */ }
    }
    private void checkFocus(){
        Activity a=current;
        if(a==null || a.isFinishing() || a.isDestroyed() || a.isInMultiWindowMode() || !session.recents || !session.active())return;
        if(!a.hasWindowFocus())return;
        if(session.recentlyHandled()){
            // Do not start a second Home transition during a direct handoff.
            a.getWindow().getDecorView().postDelayed(check,450);return;
        }
        if(session.openHome())session.send(7,1);
    }
    @Override public void onActivityPostResumed(Activity a){
        if(!OVERVIEW.equals(a.getClass().getName()) || !session.recents || !session.connected())return;
        current=a;
        View decor=a.getWindow().getDecorView();
        decor.removeCallbacks(check);decor.postDelayed(check,96);
    }
    @Override public void onActivityPaused(Activity a){if(a==current){a.getWindow().getDecorView().removeCallbacks(check);current=null;}}
    @Override public void onActivityCreated(Activity a,Bundle b){}
    @Override public void onActivityStarted(Activity a){}
    @Override public void onActivityResumed(Activity a){}
    @Override public void onActivityStopped(Activity a){}
    @Override public void onActivitySaveInstanceState(Activity a,Bundle b){}
    @Override public void onActivityDestroyed(Activity a){if(a==current)current=null;}
}
