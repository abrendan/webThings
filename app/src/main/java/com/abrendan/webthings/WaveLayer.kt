package com.abrendan.webthings

import android.content.*
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.view.*
import android.widget.*
import kotlin.math.*

/** Secure non-interactive animation layer, present only for a pull. */
internal class WaveLayer(c:Context):FrameLayout(c){
    private val prefs=c.getSharedPreferences("home",Context.MODE_PRIVATE)
    private val density=resources.displayMetrics.density
    private fun dp(n:Int)=(n*density).roundToInt()
    private val backdrop=ImageView(c).apply {scaleType=ImageView.ScaleType.CENTER_CROP;alpha=0f}
    private val photo=ImageView(c).apply {scaleType=ImageView.ScaleType.CENTER_CROP;clipToOutline=true;visibility=GONE}
    private val shape=GradientDrawable().apply {setColor(Color.BLACK)}
    private val message=TextView(c).apply {
        setTextColor(Color.WHITE);textSize=14f;gravity=Gravity.CENTER;setTypeface(null,Typeface.BOLD)
        background=GradientDrawable().apply {setColor(0xd2172027.toInt());cornerRadius=dp(14).toFloat()}
        setPadding(dp(14),dp(6),dp(14),dp(6));visibility=GONE
    }
    private val crop=Rect()
    private var radius=0f
    private var image=false
    private var amount=0f
    private var horizontal=0f
    private val ribbon=WaveRibbon(c)
    private var hasWave=false
    private var hasLabel=false
    private var selected:Int?=null
    private var slots=listOf<ImageView>()
    val targets=mutableListOf<Intent?>()
    init {
        addView(backdrop,-1,-1);photo.background=shape;addView(photo,-1,-1)
        photo.outlineProvider=object:ViewOutlineProvider(){
            override fun getOutline(view:View,outline:Outline){outline.setRoundRect(crop,radius)}
        }
        addView(message,LayoutParams(-2,-2,Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {topMargin=dp(10)})
        java.util.concurrent.ForkJoinPool.commonPool().execute {
            val store=WallpaperStore(c);val bitmap=runCatching {store.picture(store.current)}.getOrNull()
            post {if(isAttachedToWindow)backdrop.setImageBitmap(bitmap)}
        }
    }
    fun fallback(){photo.visibility=GONE;image=false;backdrop.alpha=0f}
    fun snapshot(card:RootCard?){
        if(hasWave)return
        val frame=card?.image ?: return fallback()
        image=true;photo.setImageBitmap(frame);photo.visibility=VISIBLE;transform(amount)
    }
    private fun transform(value:Float){
        amount=value
        if(!image)return
        val w=width.coerceAtLeast(1);val h=height.coerceAtLeast(1)
        val area=(h-dp(32+dockIconDp(resources.configuration.screenWidthDp,resources.configuration.screenHeightDp)+10)).coerceAtLeast(1)
        val layout=Layout(w,area,density)
        val stacked=prefs.getBoolean("stacked",false)
        val cw=if(stacked) min(w*.56f,area*.83f) else layout.cardWidth.toFloat()
        val ch=if(stacked) min(area*.7f,cw*1.5f) else layout.cardHeight.toFloat()
        val pose=cardPose(0f,w,area,1,stacked)
        backdrop.alpha=(value*3).coerceIn(0f,1f)
        val sx=1f-(1-cw/w)*value;val sy=1f-(1-ch/h)*value
        // Match Home's CENTER_CROP instead of stretching square displays.
        val scale=max(sx,sy)
        photo.scaleX=scale;photo.scaleY=scale
        val padX=(w*(1-sx/scale)*.5f).roundToInt();val padY=(h*(1-sy/scale)*.5f).roundToInt()
        crop.set(padX,padY,w-padX,h-padY);radius=dp(14)*value/scale
        photo.translationX=(pose.x+horizontal*.12f)*value;photo.translationY=(dp(32)+area*.5f-h*.5f+pose.y)*value
        photo.rotation=pose.rotation*value;photo.invalidateOutline()
    }
    fun pull(up:Float,dx:Float,action:Shortcut?,range:Float){
        horizontal=dx;transform((up/(range*.8f)).coerceIn(0f,1f))
        message.text=when(action){
            Shortcut.HOME->"Release for cards"
            Shortcut.DRAWER->"Release for all apps"
            Shortcut.SWITCH->if(dx<0)"Previous app" else "Next app"
            else->"Release to cancel"
        };message.visibility=VISIBLE
    }
    fun settle(home:Boolean){
        message.visibility=GONE
        if(image)android.animation.ValueAnimator.ofFloat(amount,if(home)1f else 0f).apply {
            duration=155;addUpdateListener {transform(it.animatedValue as Float)};start()
        }
    }
    private fun buildDock(){
        hasWave=true;fallback();setBackgroundColor(0x30000000);addView(ribbon,2,LayoutParams(-1,-1))
        val side=min(dp(58),resources.displayMetrics.widthPixels/6)
        val defaults=listOf(Intent(Intent.ACTION_DIAL))+listOf(Intent.CATEGORY_APP_CONTACTS,Intent.CATEGORY_APP_EMAIL,Intent.CATEGORY_APP_CALENDAR).map {Intent.makeMainSelectorActivity(Intent.ACTION_MAIN,it)}
        val style=prefs.getString("style","Glassworks")
        val pack=if(style!=null && style!="Glassworks" && style!="Default")runCatching {IconPack.load(context.packageManager,style)}.getOrNull() else null
        val art=Glassworks()
        slots=(0..4).map {i->
            val icon=ImageView(context);val token=prefs.getString("slot$i","@$i") ?: ""
            val role=DockSlots.defaults.indexOf(token)
            val target=if(i==4)null else defaults.getOrNull(role) ?: ComponentName.unflattenFromString(token)?.let {Intent.makeMainActivity(it)}
            targets.add(target)
            val info=target?.resolveActivityInfo(context.packageManager,0)
            val name=info?.loadLabel(context.packageManager)?.toString() ?: if(i==4)"Launcher" else if(role>=0)listOf("Phone","Contacts","Email","Calendar")[role] else "Empty"
            icon.contentDescription=name
            val packed=target?.resolveActivity(context.packageManager)?.let {component->
                val id=component.flattenToString()
                val mainId=context.packageManager.getLaunchIntentForPackage(component.packageName)?.component?.flattenToString()
                val chosen=if(role>=0 && AppIcons.choice(context,id)==null && mainId!=null)mainId else id
                AppIcons.drawable(context,chosen,side,art){info?.loadIcon(context.packageManager) ?: context.packageManager.defaultActivityIcon} ?: pack?.icon(id)
            }
            when {
                i==4->icon.setImageBitmap(dockArt(4,side))
                packed!=null->icon.setImageDrawable(packed)
                role>=0 && style=="Glassworks"->icon.setImageBitmap(dockArt(role,side))
                info!=null->{val motif=Motif.select(style=="Glassworks",info.packageName,name,null)
                    if(motif!=null)icon.setImageBitmap(art.draw(motif,side,token){info.loadIcon(context.packageManager)})
                    else icon.setImageDrawable(info.loadIcon(context.packageManager))}
                else->icon.alpha=.25f
            }
            addView(icon,LayoutParams(side,side,Gravity.BOTTOM or Gravity.LEFT));icon
        }
    }
    fun selection(x:Float,up:Float):Int? {
        val w=resources.displayMetrics.widthPixels
        val next=waveIndex(x,w,up,density) ?: return null
        val current=selected ?: return next
        return if(abs(x-(current+.5f)*w/5)<w*.114f)current else next
    }
    fun wave(x:Float,up:Float,index:Int?=selection(x,up)){
        if(!hasWave)buildDock()
        val w=resources.displayMetrics.widthPixels
        if(selected!=index)performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        if(selected!=index || !hasLabel){
            selected=index;message.text=index?.let {slots[it].contentDescription} ?: "Cancel";message.visibility=VISIBLE;hasLabel=true
        }
        ribbon.position(x,up,w,slots.first().layoutParams.width)
        slots.forEachIndexed {i,icon->
            val center=(i+.5f)*w/5;val peak=ribbon.weight(center)
            icon.translationX=center-icon.layoutParams.width/2
            icon.translationY=-dp(7)-ribbon.offset(center)
            icon.scaleX=1+.14f*peak;icon.scaleY=icon.scaleX
            icon.alpha=if(i!=4 && targets[i]==null).22f else if(i==index)1f else .85f
        }
    }
}
