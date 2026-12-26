package com.abrendan.webthings.companion;

import android.app.KeyguardManager;
import android.app.Application;
import android.content.*;
import android.content.pm.*;
import android.graphics.RectF;
import android.os.*;
import android.util.DisplayMetrics;

/** Only accept a handshake from the currently selected webThings HOME uid. */
final class Session extends BroadcastReceiver {
    private static final String HOME="com.abrendan.webthings";
    private static final String LINK=HOME+".ROOT_PLUS_V2";
    private Application host;
    int features;
    private Messenger peer;
    private IBinder.DeathRecipient death;
    private int uid=-1;
    private final Handler handler=new Handler(Looper.getMainLooper());
    final RectF card=new RectF();
    boolean wave,recents,direct;
    private long lastDirect;
    void directMotion(){lastDirect=SystemClock.uptimeMillis();}
    boolean recentlyHandled(){return lastDirect!=0 && SystemClock.uptimeMillis()-lastDirect<440;}
    void attach(Application context){
        if(host!=null)detach();
        host=context;context.registerReceiver(this,new IntentFilter(LINK),Context.RECEIVER_EXPORTED);
    }
    void detach(){
        clear();if(host!=null)try{host.unregisterReceiver(this);}catch(IllegalArgumentException ignored){}
        host=null;
    }
    private void clear(){
        if(peer!=null && death!=null)try {peer.getBinder().unlinkToDeath(death,0);}catch(RuntimeException ignored){}
        peer=null;death=null;uid=-1;wave=false;recents=false;direct=false;card.setEmpty();
    }
    private boolean selected(int caller){
        if(host==null || caller<0)return false;
        try {
            ResolveInfo info=host.getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME),PackageManager.MATCH_DEFAULT_ONLY);
            return info!=null && info.activityInfo!=null && HOME.equals(info.activityInfo.packageName)
                && caller==info.activityInfo.applicationInfo.uid;
        }catch(RuntimeException ignored){return false;}
    }
    boolean connected(){return peer!=null && peer.getBinder().isBinderAlive();}
    boolean active(){
        if(!connected())return false;
        if(!selected(uid)){send(4,-1);clear();return false;}
        return !host.getSystemService(KeyguardManager.class).isKeyguardLocked();
    }
    DisplayMetrics metrics(){return host.getResources().getDisplayMetrics();}
    @Override public void onReceive(Context context,Intent intent){
        try{
            int sender=getSentFromUid();
            if(!LINK.equals(intent.getAction()) || !HOME.equals(getSentFromPackage()))return;
            if(sender==uid && intent.getBooleanExtra("stop",false)){clear();return;}
            if(!selected(sender))return;
            Messenger remote=intent.getParcelableExtra("peer",Messenger.class);
            RectF bounds=intent.getParcelableExtra("card",RectF.class);
            if(remote==null || bounds==null || !(bounds.left>=0 && bounds.top>=0 && bounds.width()>0 && bounds.height()>0
                && Float.isFinite(bounds.right) && Float.isFinite(bounds.bottom) && bounds.right<=16384 && bounds.bottom<=16384))return;
            clear();uid=sender;card.set(bounds);peer=remote;
            wave=intent.getBooleanExtra("wave",false);recents=intent.getBooleanExtra("recents",false);
            direct=recents && intent.getBooleanExtra("direct",false);
            death=()->handler.post(()->{if(peer==remote)clear();});
            peer.getBinder().linkToDeath(death,0);
            peer.send(Message.obtain(null,1,intent.getIntExtra("attempt",0),256|features));
        }catch(RemoteException | RuntimeException invalid){clear();}
    }
    boolean send(int event,int data){return send(event,data,0);}
    boolean send(int event,int data,int visual){
        if(!connected())return false;
        try{peer.send(Message.obtain(null,event,data,visual));return true;}
        catch(RemoteException error){clear();return false;}
    }
    boolean openHome(){
        if(!active())return false;
        try{
            host.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_NO_ANIMATION));return true;
        }catch(RuntimeException denied){return false;}
    }
}
