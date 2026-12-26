package com.abrendan.webthings.companion;

import android.app.Application;
import android.app.KeyguardManager;
import android.app.Service;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.os.*;
import android.view.MotionEvent;
import java.lang.reflect.*;
import java.util.*;
import io.github.libxposed.api.XposedModule;

/** Optional, API-specific Quickstep UI adapter. Never runs inside SystemUI,
 * system_server or launched apps. No permissions, storage or network. */
public final class CardTransition extends XposedModule {
    private static final String QS="com.android.quickstep.", HOST="com.android.launcher3";
    private static final boolean A14=BuildConfig.QUICKSTEP_API==34;
    private Session session;
    private final List<HookHandle> installed=new ArrayList<>();
    private void install(Method method,Hooker h){
        installed.add(hook(method).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(h));
    }
    @Override public void onPackageReady(PackageReadyParam param){
        if(Build.VERSION.SDK_INT!=BuildConfig.QUICKSTEP_API || !param.isFirstPackage()
                || !HOST.equals(param.getPackageName()) || !HOST.equals(Application.getProcessName())
                || (param.getApplicationInfo().flags & ApplicationInfo.FLAG_SYSTEM)==0)return;
        ClassLoader cl=param.getClassLoader();
        session=new Session();
        // The control channel must not depend on any private Quickstep symbol.
        try {
            install(android.app.Instrumentation.class.getDeclaredMethod("callApplicationOnCreate",Application.class),chain->{
                Object result=chain.proceed();
                Application app=(Application)chain.getArg(0);
                if(HOST.equals(app.getPackageName())){
                    session.attach(app);OverviewFallback.register(app,session);
                }
                return result;
            });
        }catch(ReflectiveOperationException | RuntimeException | LinkageError unavailable){return;}
        feature(1,()->installSwipe(cl));
        feature(2,()->installAnimation(cl));
        feature(4,()->installWave(cl));
        if((session.features&4)!=0)session.features|=32;
        feature(8,()->installOverview(cl));
    }
    private interface Feature {void apply() throws ReflectiveOperationException;}
    private void feature(int bit,Feature feature){
        int start=installed.size();
        try {feature.apply();session.features|=bit;}
        catch(ReflectiveOperationException | RuntimeException | LinkageError mismatch){
            while(installed.size()>start)installed.remove(installed.size()-1).unhook();
        }
    }
    private void installSwipe(ClassLoader cl)throws ReflectiveOperationException {
            Class<?> handler=cl.loadClass(QS+"AbsSwipeUpHandler");
            Class<?> fallback=cl.loadClass(QS+"FallbackSwipeHandler");
            Method end=A14 ? handler.getDeclaredMethod("calculateEndTarget",PointF.class,float.class,boolean.class,boolean.class)
                    : handler.getDeclaredMethod("calculateEndTarget",PointF.class,float.class,boolean.class,boolean.class,boolean.class);
            Class<?> target=cl.loadClass(QS+"GestureState$GestureEndTarget");
            if(end.getReturnType()!=target)throw new NoSuchMethodException();
            // ART can inline the private decision into this one gesture caller.
            try {
                Method caller=A14 ? handler.getDeclaredMethod("handleNormalGestureEnd",float.class,boolean.class,PointF.class,boolean.class)
                        : handler.getDeclaredMethod("handleNormalGestureEnd",float.class,boolean.class,PointF.class,boolean.class,boolean.class);
                deoptimize(caller);
            }catch(NoSuchMethodException | RuntimeException ignored){ /* standard hook still applies */ }
            Object recents=target.getField("RECENTS").get(null),home=target.getField("HOME").get(null);
            install(end,chain->{
                Object original=chain.proceed();
                if(original==recents && fallback.isInstance(chain.getThisObject()) && !Boolean.TRUE.equals(chain.getArg(3))
                        && session.active() && session.recents){session.send(7,2);return home;}
                return original;
            });
    }
    private void installAnimation(ClassLoader cl)throws ReflectiveOperationException {
            Class<?> fallback=cl.loadClass(QS+"FallbackSwipeHandler");
            Class<?> animation=cl.loadClass(QS+"FallbackSwipeHandler$FallbackHomeAnimationFactory");
            Class<?> base=cl.loadClass(QS+"SwipeUpAnimationLogic$HomeAnimationFactory");
            Method rectangle=animation.getDeclaredMethod("getWindowTargetRect");
            Method alpha=base.getDeclaredMethod("getWindowAlpha",float.class);
            if(rectangle.getReturnType()!=RectF.class || alpha.getReturnType()!=float.class)throw new NoSuchMethodException();
            Field overHome=fallback.getDeclaredField("mRunningOverHome");overHome.setAccessible(true);
            Field handles=base.getEnclosingClass().getDeclaredField("mRemoteTargetHandles");handles.setAccessible(true);
            Field owner=null;
            for(Field f:animation.getDeclaredFields())if(f.getType()==fallback && f.isSynthetic()){owner=f;break;}
            if(owner==null)throw new NoSuchFieldException();
            owner.setAccessible(true);final Field outer=owner;
            Set<Object> landing=Collections.newSetFromMap(new WeakHashMap<>());
            install(rectangle,chain->{
                RectF stock=(RectF)chain.proceed();
                Object factory=chain.getThisObject();Object parent=outer.get(factory);
                if(!session.active() || stock==null || overHome.getBoolean(parent) || Array.getLength(handles.get(parent))!=1)return stock;
                stock.set(session.card);landing.add(factory);return stock;
            });
            install(alpha,chain->{
                if(!session.connected() || !landing.contains(chain.getThisObject()))return chain.proceed();
                // Keep Quickstep's running task visible until the final handoff.
                float progress=(Float)chain.getArg(0);
                return Math.min(1f,Math.max(0f,(1f-progress)*16f));
            });
    }
    private void installOverview(ClassLoader cl)throws ReflectiveOperationException {
        Class<?> command=cl.loadClass(QS+"OverviewCommandHelper$CommandInfo");
        Class<?> helper=cl.loadClass(QS+"OverviewCommandHelper");
        Method execute=A14?helper.getDeclaredMethod("executeCommand",command):helper.getDeclaredMethod("executeCommand",command,cl.loadClass("kotlin.jvm.functions.Function0"));
        Field type=command.getDeclaredField("type");type.setAccessible(true);
        Field display=A14?null:command.getDeclaredField("displayId");if(display!=null)display.setAccessible(true);
        if(execute.getReturnType()!=boolean.class)throw new NoSuchMethodException();
        install(execute,chain->{
            Object info=chain.getArg(0);Object kind=type.get(info);
            boolean button=A14 ? Integer.valueOf(4).equals(kind) || Integer.valueOf(1).equals(kind)
                    : display.getInt(info)==0 && ("TOGGLE".equals(kind.toString()) || "TOGGLE_WITH_FOCUS".equals(kind.toString()));
            if(button && session.recents && session.openHome())return true;
            return chain.proceed();
        });
    }
    private void installWave(ClassLoader cl)throws ReflectiveOperationException {
        Class<?> consumer=cl.loadClass(QS+"inputconsumers.OtherActivityInputConsumer");
        Field owned=consumer.getDeclaredField("mPassedPilferInputSlop");owned.setAccessible(true);
        Field origin=consumer.getDeclaredField("mDownPos");origin.setAccessible(true);
        DockPull pull=new DockPull(session);
        // Only during the first claimed move, Quickstep may apply a shift before
        // onMotionEvent returns. Keep its gesture bookkeeping, not that shift.
        ThreadLocal<Object> claiming=new ThreadLocal<>();
        try {
            Field interaction=consumer.getDeclaredField("mInteractionHandler");interaction.setAccessible(true);
            Method shift=cl.loadClass(QS+"SwipeUpAnimationLogic").getDeclaredMethod("updateDisplacement",float.class);
            install(shift,chain->{
                Object current=claiming.get();
                if(current!=null && owned.getBoolean(current) && interaction.get(current)==chain.getThisObject())return null;
                return chain.proceed();
            });
        }catch(ReflectiveOperationException | RuntimeException | LinkageError unavailable){ /* hand off after slop */ }

        install(consumer.getDeclaredMethod("onConsumerAboutToBeSwitched"),chain->{pull.cancel();return chain.proceed();});
        Method motion=consumer.getDeclaredMethod("onMotionEvent",MotionEvent.class);
        install(motion,chain->{
            MotionEvent event=(MotionEvent)chain.getArg(0);
            int action=event.getActionMasked();
            Object source=chain.getThisObject();
            if(!session.connected() || !(session.wave || session.direct) || event.getPointerCount()!=1
                    || !event.isFromSource(android.view.InputDevice.SOURCE_TOUCHSCREEN)
                    || (action!=MotionEvent.ACTION_MOVE && action!=MotionEvent.ACTION_UP)){
                pull.cancel();return chain.proceed();
            }
            PointF down=(PointF)origin.get(source);
            if(!owned.getBoolean(source)){
                // Android decides ownership, handles exclusion zones and checks slop.
                // Arm Wave on that very move: a stationary finger sends no next event.
                float up=down.y-event.getY(),dx=event.getX()-down.x;
                boolean vertical=action==MotionEvent.ACTION_MOVE && session.direct && up>Math.abs(dx)*1.25f;
                if(vertical)claiming.set(source);
                Object result;
                try{result=chain.proceed();}finally{if(vertical)claiming.remove();}
                if(action==MotionEvent.ACTION_MOVE && owned.getBoolean(source)){
                    pull.begin(event.getX()-down.x,down.y-event.getY());
                    if(session.wave || pull.direct())pull.consume(event,down);
                }
                return result;
            }
            if(!session.wave && !pull.direct())return chain.proceed();
            boolean handled=pull.consume(event,down);
            // Don't advance the system Recents transform underneath the webThings layer.
            if(action==MotionEvent.ACTION_MOVE && pull.direct())return null;
            if(!handled)return chain.proceed();
            MotionEvent cancel=MotionEvent.obtain(event);cancel.setAction(MotionEvent.ACTION_CANCEL);
            try{return chain.proceed(new Object[]{cancel});}finally{cancel.recycle();}
        });
    }
}
