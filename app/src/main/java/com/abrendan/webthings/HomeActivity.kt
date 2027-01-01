package com.abrendan.webthings

import android.app.Activity
import android.content.*
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.*
import java.util.concurrent.Executors
import kotlin.math.*

private data class Entry(val id: String, val label: String, val info: android.content.pm.ResolveInfo)

class HomeActivity : Activity() {
    internal val prefs by lazy { getSharedPreferences("home", MODE_PRIVATE) }
    // Resource qualifiers tell Android to re-inflate even on portrait-to-portrait folds.
    private val tablet by lazy { resources.getBoolean(R.bool.tablet_layout) }
    private val grid by lazy {HomeGrid(prefs)}
    private val gridHome get()=!rootEnabled && !checking && !prefs.getBoolean("root",false) && grid.enabled
    private val continuous get()=!prefs.getBoolean("pagedDrawer",false)
    private var listKey:Any?=null
    private var gridDragging:String?=null
    private val loader = Executors.newSingleThreadExecutor()
    private val recents by lazy { prefs.getString("recent", "").orEmpty().split('|').filter(String::isNotEmpty).toMutableList() }
    private val density get() = resources.displayMetrics.density
    private fun dp(n: Int) = (density * n).roundToInt()
    private val match = ViewGroup.LayoutParams.MATCH_PARENT
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    internal lateinit var panels:LauncherPanels
    private lateinit var quickSearch:TextView
    internal var stacked=false
    private lateinit var wall: ImageView
    private lateinit var zoom:CardZoom
    internal lateinit var stage: FrameLayout
    private lateinit var deck: FrameLayout
    private lateinit var tray: FrameLayout
    private lateinit var shelf:AppShelf
    private val shelfHeight get()=dp(40)
    private val drawerArea get()=max(1,stage.height-dp(20)-shelfHeight)
    private lateinit var pages: FrameLayout
    private lateinit var menu: TextView
    private lateinit var dockDrag:DockDrag
    private lateinit var dock: LinearLayout
    private lateinit var counter: TextView
    internal lateinit var search: EditText
    private var apps = listOf<Entry>()
    private var drawer = false
    private var page = 0
    private var card = 0
    private var maxPage = 0
    private var loaded = false
    private var prepared=false
    private var generation = 0
    private val categories = listOf(Intent.CATEGORY_APP_CONTACTS, Intent.CATEGORY_APP_EMAIL, Intent.CATEGORY_APP_CALENDAR)
    private val defaults = listOf(Intent(Intent.ACTION_DIAL)) + categories.map { Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, it) }
    private val labels = listOf("Phone", "Contacts", "Email", "Calendar")
    private fun glass(top: Long, bottom: Long, radius: Int) = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top.toInt(),bottom.toInt())).apply {
        cornerRadius = dp(radius).toFloat(); setStroke(1,0x55ffffff)
    }
    private fun row() = LinearLayout(this).apply { gravity = Gravity.CENTER }
    private fun label(value: String, size: Float = 14f) = TextView(this).apply {
        text = value; gravity = Gravity.CENTER; textSize = size; setTextColor(Color.WHITE)
        typeface = Typeface.DEFAULT_BOLD; setShadowLayer(4f,0f,2f,Color.BLACK)
        setSingleLine(); ellipsize = TextUtils.TruncateAt.END
    }
    private fun View.tap(action: () -> Unit) {
        isFocusable = true
        setOnClickListener { alpha = .55f; animate().alpha(1f).setDuration(140).start(); action() }
    }
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        editingIcon=state?.getString("editingIcon")
        initializeEdition()
        stacked=prefs.getBoolean("stacked",false)
        androidBar=prefs.getBoolean("androidStatusBar",false)
        if(android.os.Build.VERSION.SDK_INT>=30)window.setDecorFitsSystemWindows(false)
        window.statusBarColor=Color.BLACK
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val shell = row().apply { orientation = LinearLayout.VERTICAL }
        root.addView(shell,match,match)
        root.setOnApplyWindowInsetsListener { _, i ->
            val cut=if(android.os.Build.VERSION.SDK_INT>=28) i.displayCutout else null
            val bottom=if(android.os.Build.VERSION.SDK_INT>=30) i.getInsets(WindowInsets.Type.navigationBars() or WindowInsets.Type.ime()).bottom else i.systemWindowInsetBottom
            shell.setPadding(max(i.systemWindowInsetLeft,cut?.safeInsetLeft?:0),if(androidBar && android.os.Build.VERSION.SDK_INT>=30)i.getInsets(WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout()).top else cut?.safeInsetTop?:0,
                max(i.systemWindowInsetRight,cut?.safeInsetRight?:0),bottom); i
        }
        bar = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        // Size against the actual available width, not a previous autosize pass.
        menu = object:TextView(this){
            override fun onMeasure(widthMeasureSpec:Int,heightMeasureSpec:Int){
                val room=(MeasureSpec.getSize(widthMeasureSpec)/2-dp(35)).coerceAtLeast(dp(46))
                val pad=min(dp(10),room/12)
                setPadding(pad,0,pad,0)
                paint.textScaleX=1f
                val natural=paint.measureText(text.toString()).coerceAtLeast(1f)
                paint.textScaleX=min(1f,(room-2*pad-3)/natural)
                super.onMeasure(MeasureSpec.makeMeasureSpec(min(room,ceil(natural).toInt()+2*pad+3),MeasureSpec.EXACTLY),heightMeasureSpec)
            }
        }.apply {
            text="webThings ▾";gravity=Gravity.CENTER;typeface=Typeface.DEFAULT_BOLD
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP,12f);setTextColor(Color.WHITE)
            maxLines=1;ellipsize=null;includeFontPadding=false
            background=glass(0xff424446,0xff080809,10);tap {options()}
        }
        bar.addView(menu,FrameLayout.LayoutParams(wrap,match,Gravity.LEFT or Gravity.CENTER_VERTICAL).apply {
            setMargins(dp(7),dp(3),0,dp(4))
        })
        if(tablet){
            val reserved=if(androidBar)230 else 330
            bar.addView(label("Just type…",15f).apply {
                typeface=Typeface.create(Typeface.DEFAULT,Typeface.ITALIC);gravity=Gravity.CENTER_VERTICAL
                setPadding(dp(16),0,dp(10),0);background=glass(0xff223b54,0xff112234,16)
                setCompoundDrawablesWithIntrinsicBounds(0,0,android.R.drawable.ic_menu_search,0)
                tap {toggleSearch()}
            },FrameLayout.LayoutParams(min(dp(510),dp(resources.configuration.screenWidthDp-reserved)),dp(35),Gravity.CENTER))
        }
        if(!androidBar){
            // The webOS bar: clock (beside the indicators on tablets) and status.
            val clock=TextClock(this).apply { gravity=Gravity.CENTER;textSize=15f;typeface=Typeface.DEFAULT_BOLD;setTextColor(Color.WHITE);format12Hour="h:mm";format24Hour="HH:mm" }
            bar.addView(clock,FrameLayout.LayoutParams(wrap,match,if(tablet)Gravity.RIGHT else Gravity.CENTER).apply {if(tablet)rightMargin=dp(70)})
            bar.addView(StatusStrip(this).apply { tap { options() } },FrameLayout.LayoutParams(dp(56),match,Gravity.RIGHT).apply {rightMargin=dp(6)})
        }else if(!tablet){
            bar.addView(ImageView(this).apply {
                contentDescription="Search apps";setImageResource(android.R.drawable.ic_menu_search);tap {toggleSearch()}
            },FrameLayout.LayoutParams(dp(44),match,Gravity.RIGHT))
        }
        shell.addView(bar,match,dp(if(tablet)48 else 32))
        val screen=FrameLayout(this).apply {
            background=GradientDrawable().apply { setColor(Color.BLACK); cornerRadius=dp(21).toFloat() }
            clipToOutline=true
        }
        shell.addView(screen,LinearLayout.LayoutParams(match,0,1f))
        wall = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        wallpaper(); screen.addView(wall,match,match)
        val body=row().apply { orientation=LinearLayout.VERTICAL }
        screen.addView(body,match,match)
        search = EditText(this).apply {
            hint="Find apps"; setSingleLine(); textSize=16f; visibility=View.GONE; setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY)
            setBackgroundColor(0xde162638.toInt()); setPadding(dp(16),0,dp(16),0)
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?,start:Int,count:Int,after:Int) {}
                override fun onTextChanged(s: CharSequence?,start:Int,before:Int,count:Int) {}
                override fun afterTextChanged(s: android.text.Editable?) { page=0; render() }
            })
            setOnEditorActionListener { _,_,_ -> filtered().firstOrNull()?.let { launch(it) }; true }
        }
        val searchRow=row().apply {
            setBackgroundColor(0xff17222a.toInt());visibility=View.GONE
            addView(search,LinearLayout.LayoutParams(0,match,1f))
            addView(label("×",24f).apply {
                contentDescription="Clear search";tap {if(search.length()>0)search.text.clear() else show(true)}
            },dp(48),match)
        }
        body.addView(searchRow,match,dp(42))
        stage = FrameLayout(this).apply { addOnLayoutChangeListener { _,l,t,r,b,ol,ot,or,ob -> if (r-l!=or-ol || b-t!=ob-ot) render() } }
        body.addView(stage,LinearLayout.LayoutParams(match,0,1f))
        deck=FrameLayout(this); stage.addView(deck,match,match)
        quickSearch=label("Just type…",15f).apply {
            typeface=Typeface.create(Typeface.DEFAULT,Typeface.ITALIC); gravity=Gravity.CENTER_VERTICAL
            setPadding(dp(15),0,dp(10),0); background=glass(0x956b747c,0x6039434a,14)
            setCompoundDrawablesWithIntrinsicBounds(0,0,android.R.drawable.ic_menu_search,0)
            tap { toggleSearch() }; visibility=View.GONE
        }
        stage.addView(quickSearch,FrameLayout.LayoutParams(match,dp(37),Gravity.TOP).apply { setMargins(dp(12),dp(8),dp(12),0) })
        tray=FrameLayout(this).apply {
            visibility=View.GONE; isClickable=true
            background=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(0xd2adb9ba.toInt(),0xc07e8482.toInt(),0xce373b40.toInt()))
        }
        stage.addView(tray,match,match)
        shelf=AppShelf(this,::toggleSearch,::settingsPage){
            stopMotion();page=0;prepared=false;listKey=null;renderPages()
        }
        tray.addView(shelf,FrameLayout.LayoutParams(match,shelfHeight))
        pages=FrameLayout(this); tray.addView(pages,FrameLayout.LayoutParams(match,match).apply { topMargin=shelfHeight;bottomMargin=dp(20) })
        counter = label("",11f).apply { setPadding(0,0,dp(14),0); tap { move(if(page==maxPage) -page else 1) } }
        tray.addView(counter,FrameLayout.LayoutParams(wrap,dp(22),Gravity.BOTTOM or Gravity.END))
        dock = row().apply {
            background=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(0x80384047.toInt(),0x654f595e.toInt(),0x75424b50.toInt()))
        }
        if(tablet){
            val inset=dp(((resources.configuration.screenWidthDp-590)/2).coerceAtLeast(8))
            dock.setPadding(inset,0,inset,0)
            dock.background=glass(0x65112b50,0xa2081631,0)
        }
        body.addView(dock,match,dp(dockSize()+10))
        val handle=label("▼",11f).apply {
            background=glass(0xffaab6c3,0xff384659,6); contentDescription="Close launcher"; tap { show(false) }
        }
        tray.addView(handle,FrameLayout.LayoutParams(dp(48),dp(18),Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        panels=LauncherPanels(this,screen)
        dockDrag=DockDrag(screen,dock)
        zoom=CardZoom(this);root.addView(zoom,match,match)
        setContentView(root)
        applyStatusBar()
        if(state?.getBoolean("openSettings")==true)root.post {settingsPage()}
        if (android.os.Build.VERSION.SDK_INT >= 33) onBackInvokedDispatcher.registerOnBackInvokedCallback(0) { back() }
        drawDock()
        acceptHomeGesture(intent)
    }
    private var androidBar=false
    private var reopenSettings=false
    private lateinit var bar:FrameLayout
    private fun applyStatusBar(){
        // recreate() keeps the window, so showing the bar must be explicit too.
        if(androidBar){
            if(android.os.Build.VERSION.SDK_INT>=30) window.insetsController?.apply {
                systemBarsBehavior=WindowInsetsController.BEHAVIOR_DEFAULT
                show(WindowInsets.Type.statusBars())
            }
            else window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            return
        }
        if(android.os.Build.VERSION.SDK_INT>=30) window.insetsController?.apply {
            hide(WindowInsets.Type.statusBars())
            systemBarsBehavior=WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
    }
    override fun onWindowFocusChanged(hasFocus:Boolean){
        super.onWindowFocusChanged(hasFocus)
        if(hasFocus)applyStatusBar()
    }
    private var shadeArmed=false
    private var shadeX=0f
    private var shadeY=0f
    /** With Android's bar hidden the first system pull only peeks it, so open the
     * shade ourselves. Returns true once the rest of the pull belongs to it. */
    private var shadeOpened=false
    private fun shadeGesture(event:MotionEvent):Boolean {
        if(event.actionMasked==MotionEvent.ACTION_DOWN){
            val at=IntArray(2);bar.getLocationOnScreen(at)
            shadeOpened=false;shadeArmed=event.rawY<at[1]+bar.height
            shadeX=event.rawX;shadeY=event.rawY
        }
        if(shadeArmed && event.actionMasked==MotionEvent.ACTION_MOVE){
            val dy=event.rawY-shadeY
            if(event.pointerCount==1 && dy>dp(24) && dy>abs(event.rawX-shadeX)*1.5f){
                shadeArmed=false;shadeOpened=true
                val cancel=MotionEvent.obtain(event);cancel.action=MotionEvent.ACTION_CANCEL
                super.dispatchTouchEvent(cancel);cancel.recycle()
                openShade()
            }
        }
        return shadeOpened
    }
    @android.annotation.SuppressLint("WrongConstant","PrivateApi")
    private fun openShade(){
        runCatching {
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(getSystemService("statusbar"))
        }.onFailure {toast("Android blocked the notification shade. Choose the Android status bar in Settings.")}
    }
    private val backgrounds by lazy { WallpaperStore(this) }
    private var savingWallpaper=false
    private fun wallpaper(){
        if(backgrounds.current=="Prism"){
            loader.execute {val art=prism();runOnUiThread {if(!isDestroyed && backgrounds.current=="Prism")wall.setImageBitmap(art)}}
            return
        }
        wall.setImageResource(if(backgrounds.current=="Flowers") R.drawable.bloom else R.drawable.stones)
        if(backgrounds.current=="Photo") loader.execute {
            val saved=backgrounds.custom()
            runOnUiThread { if(!isDestroyed && backgrounds.current=="Photo" && saved!=null) wall.setImageBitmap(saved) }
        }
    }
    private fun wallpaperChoices(){
        loader.execute {
            val choices=mutableListOf("Pebbles" to backgrounds.picture("Pebbles"),"Flowers" to backgrounds.picture("Flowers"),"Prism" to prism())
            backgrounds.custom()?.let {choices.add("Photo" to it)}
            runOnUiThread {
                if(!isDestroyed && panels.visible) panels.wallpapers(choices,backgrounds.current,{
                    try {startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),131)}
                    catch(_:ActivityNotFoundException){toast("No photo picker available")}
                },::previewWallpaper)
            }
        }
    }
    private var editingIcon:String?=null
    override fun onSaveInstanceState(out:Bundle){out.putString("editingIcon",editingIcon);out.putBoolean("openSettings",reopenSettings);super.onSaveInstanceState(out)}
    @Deprecated("Framework photo picker callback")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode==201 || requestCode==202){
            if(resultCode!=RESULT_OK)return
            val uri=data?.data?.takeIf {it.scheme=="content"} ?: return toast("Choose a file from the Android picker")
            if(requestCode==201)transferSettings(uri,false)
            else panels.guide("Import",listOf("Replace portable settings?" to
                "This replaces your dock, icon choices, wallpaper and preferences. Your launcher mode, permissions and history stay unchanged. Settings unavailable in this edition are skipped."),
                listOf(Option("Import settings"){transferSettings(uri,true)},Option("Cancel"){settingsPage()}))
            return
        }
        if(requestCode==132){
            val id=editingIcon ?: return;editingIcon=null
            if(resultCode!=RESULT_OK)return
            val uri=data?.data ?: return
            loader.execute {
                val ok=runCatching {AppIcons.savePhoto(applicationContext,id,uri)}.isSuccess
                runOnUiThread {if(!isDestroyed){if(ok)refreshIcons() else toast("Could not read this image")}}
            };return
        }
        if(requestCode!=131 || resultCode!=RESULT_OK) return
        val uri=data?.data ?: return
        loader.execute {
            val image=runCatching {backgrounds.decode(uri)}.getOrNull()
            runOnUiThread {
                if(!isDestroyed) {
                    if(image==null) toast("Couldn’t open this image. Choose another photo.")
                    else previewWallpaper("Photo",image)
                }
            }
        }
    }
    private fun previewWallpaper(name:String,image:android.graphics.Bitmap){
        panels.previewWallpaper(image){lock ->
            if(!savingWallpaper){
                savingWallpaper=true
                loader.execute {
                    val saved=runCatching {backgrounds.save(name,image)}.isSuccess
                    val lockedToo=lock && saved && runCatching {backgrounds.lock(image)}.getOrDefault(false)
                    runOnUiThread {
                        savingWallpaper=false
                        if(!isDestroyed){
                            if(saved){wall.setImageBitmap(image); panels.hide()}
                            toast(when {
                                !saved -> "Couldn’t save the wallpaper"
                                lockedToo -> "Home and lock screens updated"
                                lock -> "Home updated. Android couldn’t set the lock screen."
                                else -> "Home wallpaper updated"
                            })
                        }
                    }
                }
            }
        }
    }
    // Quickstep owns the running task surface. Reply before the spring settles
    // and suppress our second fullscreen animation only when the send succeeds.
    private var nativeLanding=false
    private fun acceptHomeGesture(incoming:Intent){
        if(!prefs.getBoolean("root",false) || locked || !incoming.hasCategory(Intent.CATEGORY_HOME) ||
            !incoming.hasExtra(HomeContract.EXTRA))return
        fun reply(){
            if(isDestroyed || locked || drawer || stage.width<=0 || stage.height<=0)return
            if(HomeContract.respond(incoming,cardDestination(stage,stacked))){
                nativeLanding=true;entering=false
            }
        }
        if(stage.isLaidOut && !stage.isLayoutRequested)reply() else stage.addOnLayoutChangeListener(object:View.OnLayoutChangeListener {
            override fun onLayoutChange(v:View,l:Int,t:Int,r:Int,b:Int,ol:Int,ot:Int,or:Int,ob:Int){
                v.removeOnLayoutChangeListener(this);reply()
            }
        })
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent);panels.hide();setup=false
        show(HomeHandoff.drawer);HomeHandoff.drawer=false
        acceptHomeGesture(intent)
    }
    private val root by lazy { RootCards(applicationInfo.sourceDir) }
    internal var rootEnabled=false
    private var checking=false
    private var pendingTask=false
    private var tasks=listOf<RootCard>()
    private val cardCount get()=if(rootEnabled) tasks.size else recents.size
    internal val locked get()=(getSystemService(KEYGUARD_SERVICE) as android.app.KeyguardManager).isDeviceLocked
    internal var foreground=false

    override fun onResume() {
        super.onResume(); clearOpening();foreground=true;showHome()
        if(HomeHandoff.drawer){HomeHandoff.drawer=false;show(true)}
        if(setup){setup=false;plusGuide()}
        centerNew=true;entering=!nativeLanding && !HomeHandoff.pending
        val returning=HomeHandoff.take()
        if(returning!=null && !locked && rootEnabled && mode==Mode.PLUS && !drawer){
            entering=false
            allTasks=listOf(returning)+allTasks.filterNot {it.key==returning.key};rebuild(returning.key)
            renderCards()
        }
        refresh()
        if(!pendingTask && (checking || prefs.getBoolean("root",false))) readTasks()
    }
    override fun onPause(){
        if(resuming!=null){resuming=null;pendingTask=false}
        if(!launchCommitted)clearOpening();prepareDeparture()
        super.onPause();leaveHome()
    }
    override fun onStop() {
        if(closing)motion?.end()
        clearOpening();foreground=false;nativeLanding=false
        zoom.clear();dockDrag.cancel()
        if(panels.overview) panels.hide()
        if(rootEnabled && !pendingTask && !checking) root.cancel()
        allTasks=emptyList();tasks=emptyList()
        if(rootEnabled) { stopMotion(); deck.removeAllViews();dock.alpha=1f;expansion=0f }
        super.onStop()
    }
    private fun normalMode(message:String){
        stopMotion();zoom.clear();stopPlus();requested=Mode.NORMAL;root.cancel(); rootEnabled=false; checking=false; pendingTask=false
        prefs.edit().putBoolean("root",false).apply()
        allTasks=emptyList();tasks=emptyList(); card=0; render()
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        toast(message)
    }
    internal var setup=false
    private var requested=Mode.NORMAL
    private var centerNew=false
    private var entering=false
    private val order=CardOrder()
    private var allTasks=listOf<RootCard>()
    private val grouped get()=prefs.getBoolean("groups",true)
    internal val mode get()=when {
        !rootEnabled->Mode.NORMAL
        plusActive()->Mode.PLUS
        else->Mode.ROOT
    }
    internal fun enabled(item:Shortcut)=prefs.getBoolean(item.name,defaultGesture(item))
    internal fun chooseMode(){
        setup=false
        panels.modes(mode){target->when(target){
            Mode.NORMAL->{panels.hide();normalMode("Normal mode")}
            Mode.ROOT->if(rootEnabled){stopPlus();panels.hide();toast("Root mode")}else requestMode(target)
            Mode.PLUS->plusGuide()
        }}
    }
    internal fun gesturePage(plus:Boolean=mode==Mode.PLUS){
        panels.gestures(Shortcut.entries.filter {plus || it==Shortcut.OVERVIEW || it==Shortcut.EXPAND},::enabled){
            prefs.edit().putBoolean(it.name,!enabled(it)).apply()
        }
    }
    internal fun requestMode(target:Mode){
        if(android.os.Build.VERSION.SDK_INT<31){toast("Root requires Android 12 or newer");return}
        panels.guide("Superuser",listOf("Allow task access?" to "webThings will ask your root manager for access to this profile’s Android tasks and previews. It can open and dismiss tasks. Save work before swiping away cards.",
            "Your choice" to "Only grant access to builds you trust. Switch to Normal to stop using root. You can revoke the permission separately in your root manager."),listOf(
            Option("Request root"){
                if(locked || pendingTask){toast("Unlock and try again");return@Option}
                panels.hide();show(false);card=0;requested=target;checking=true;readTasks()
            },Option("Cancel"){chooseMode()}))
    }
    private fun readTasks(){
        if(locked){checking=false;return}
        root.execute("list",fail={normalMode("Root unavailable or denied. Using normal cards.")}) { result ->
            val enabling=checking
            checking=false
            if(!foreground || locked){if(enabling && !locked)checking=true;return@execute}
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            if(!rootEnabled){
                deck.removeAllViews();rootEnabled=true; prefs.edit().putBoolean("root",true).apply()
                if(enabling) toast(if(result.isEmpty()) "Root mode on · No recent tasks" else "Root mode on")
            }
            if(enabling && requested==Mode.PLUS){requested=Mode.NORMAL;plusGuide()}
            else restorePlus()
            val previous=tasks.map {it.key}
            val oldFrames=tasks.associateBy {it.key}
            val selected=if(centerNew)result.firstOrNull()?.key else tasks.getOrNull(card)?.key
            centerNew=false
            allTasks=mergePreviews(allTasks,result)
            rebuild(selected)
            val changed=previous!=tasks.map {it.key}
            panels.updateStatus(previewSummary())
            if(changed && panels.overview) panels.hide()
            if(changed || enabling || deck.childCount==0) {
                if(tracking) { tracking=false; velocity?.recycle(); velocity=null }
                render()
            } else for(i in tasks.indices){
                if(oldFrames[tasks[i].key]===tasks[i])continue
                if(panels.overview && tasks[i].image==null && oldFrames[tasks[i].key]?.image!=null)panels.hide()
                if(panels.overview) tasks[i].image?.let { panels.showPreview(i,it) }
                val view=deck.findViewWithTag<View>(i) as? LinearLayout ?: continue
                val image=view.findViewWithTag<ImageView>("preview") ?: continue
                val snapshot=tasks[i].image
                if(snapshot!=null){
                    val old=oldFrames[tasks[i].key]?.image
                    image.scaleType=ImageView.ScaleType.CENTER_CROP
                    if(old!=null && old!==snapshot && old.width==snapshot.width && old.height==snapshot.height){
                        val blend=android.graphics.drawable.TransitionDrawable(arrayOf(
                            android.graphics.drawable.BitmapDrawable(resources,old),android.graphics.drawable.BitmapDrawable(resources,snapshot)))
                        image.setImageDrawable(blend);blend.startTransition(100)
                        image.postDelayed({if(image.drawable===blend)image.setImageBitmap(snapshot)},125)
                    }else image.setImageBitmap(snapshot)
                } else {
                    val app=apps.find {it.info.activityInfo.packageName==tasks[i].key.pkg}
                    image.scaleType=ImageView.ScaleType.CENTER_INSIDE
                    if(app!=null) image.bindIcon(app,dp(64)) else image.setImageDrawable(packageManager.defaultActivityIcon)
                }
            }
            // The system has already brought Home forward. Never cover Home
            // again with a late fullscreen snapshot of the app we just left.
            if(entering && tasks.isNotEmpty()){
                entering=false
                if(!drawer && !panels.visible && !tracking && !pendingTask && motion==null){
                    deck.animate().cancel()
                    deck.scaleX=1.055f;deck.scaleY=deck.scaleX;deck.alpha=.6f
                    deck.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(140)
                        .setInterpolator(android.view.animation.DecelerateInterpolator()).start()
                }
            }
        }
    }
    private fun rebuild(focus:TaskKey?){
        val indexed=allTasks.associateBy {it.key}
        order.sync(indexed.keys.toList())
        tasks=order.visible(focus,grouped).mapNotNull {indexed[it]}
        card=tasks.indexOfFirst {it.key==focus}.takeIf {it>=0} ?: card.coerceIn(0,max(0,tasks.lastIndex))
    }
    private fun taskName(key:TaskKey)=apps.find {it.info.activityInfo.packageName==key.pkg}?.label ?: key.pkg
    private fun arrange(key:TaskKey?=tasks.getOrNull(card)?.key){
        if(key==null){toast("No open tasks");return}
        val actions=mutableListOf<Option>()
        fun select(item:TaskKey){panels.hide();rebuild(item);renderCards()}
        val keys=order.sync(allTasks.map {it.key})
        val n=keys.indexOf(key)
        if(n<0)return
        for(step in listOf(-1,1))if(n+step in keys.indices){
            actions.add(Option(if(step<0)"Move left" else "Move right"){order.move(key,step);select(key)})
        }
        if(grouped){
            val group=order.members(key)
            if(group.size>1){
                group.filter {it!=key}.forEach {item->actions.add(Option("Show ${taskName(item)} · ${item.number}"){select(item)})}
                actions.add(Option("Remove from group"){order.detach(key);select(key)})
            }
            if(keys.size>group.size)actions.add(Option("Group with…"){
                panels.guide("Group cards",listOf("Choose a card" to "Hold the group to change its front card or separate it."),keys.filterNot {it in group}.map {other->
                    Option("${taskName(other)} · ${other.number}"){order.join(key,other);select(key)}
                })
            })
        }
        panels.guide("Arrange",listOf(taskName(key) to "Hold any card to arrange it. Order and groups last for this launcher session."),actions)
    }
    private var expansion=0f
    private fun expand(fraction:Float){
        val panel=deck.findViewWithTag<View>(card) ?: return
        if(panel.width<=0 || panel.height<=0)return
        expansion=fraction.coerceIn(0f,1f)
        val pose=cardPose(0f,stage.width,stage.height,1,stacked)
        val rest=1-expansion
        val photo=panel.findViewWithTag<ImageView>("preview")
        val frame=tasks.getOrNull(card)?.image
        if(rootEnabled && frame!=null && photo!=null && android.os.Build.VERSION.SDK_INT>=31){
            if(expansion>0f)zoom.show(frame,photo,pose.rotation,expansion) else zoom.clear()
            panel.alpha=rest
        }else{
            zoom.clear()
            panel.translationX=pose.x*rest;panel.translationY=pose.y*rest;panel.rotation=pose.rotation*rest
            panel.scaleX=rest+expansion*stage.width/panel.width
            panel.scaleY=rest+expansion*stage.height/panel.height
        }
        panel.translationZ=dp(12)*expansion
        for(i in 0 until deck.childCount){
            val v=deck.getChildAt(i);if(v===panel)continue
            val index=v.tag as? Int ?: continue
            val p=cardPose((index-card).toFloat(),stage.width,stage.height,stride(false),stacked)
            v.alpha=p.alpha*rest;v.translationX=p.x+(index-card)*dp(40)*expansion
        }
        dock.alpha=1-.65f*expansion
        quickSearch.alpha=rest
        wall.scaleX=1+.08f*expansion;wall.scaleY=wall.scaleX
    }
    private var resuming:TaskKey?=null
    private fun resumeCard(task:RootCard){
        if(pendingTask || locked || !foreground)return
        root.cancel();entering=false;pendingTask=true;resuming=task.key
        val start=expansion
        var requested=false
        fun transfer(){
            if(requested || resuming!=task.key || !foreground || locked)return
            requested=true
            val sent=bringCardForward(this,task.key)
            // Only retry if the foreground never changed. A stopped/reclaimed
            // task may need the existing task-validated Recents path instead.
            stage.postDelayed({
                if(resuming==task.key){
                    resuming=null;pendingTask=false
                    if(foreground && hasWindowFocus() && !locked){
                        stopMotion();expand(0f);actOnTask(task.key,false)
                    }
                }
            },if(sent)340L else 0L)
        }
        // Start the real window switch before the last frames of the zoom.
        glide(0f,1f,{t->
            expand(start+(1-start)*t)
            if(t>=.87f)transfer()
        },165L){
            if(!requested){resuming=null;pendingTask=false;expand(0f)}
        }
    }
    private fun openCard(){
        val task=tasks.getOrNull(card)
        if(rootEnabled && task!=null){
            resumeCard(task)
        } else {
            val app=recents.getOrNull(card)?.let {id->apps.find {it.id==id}} ?: return
            glide(expansion,1f,::expand,165L){startEntry(app,true);expand(0f)}
        }
    }
    private fun closeGroup(keys:List<TaskKey>){
        if(keys.isEmpty() || pendingTask || !rootEnabled || locked || !foreground)return
        pendingTask=true
        fun next(remaining:List<TaskKey>){
            if(remaining.isEmpty() || locked || !foreground){
                pendingTask=false;rebuild(null);renderCards();if(foreground)readTasks();return
            }
            val target=remaining.first()
            root.execute("close",target,fail={toast("Android couldn’t remove ${taskName(target)}");next(emptyList())}){
                allTasks=allTasks.filterNot {it.key==target};next(remaining.drop(1))
            }
        }
        next(keys)
    }
    private fun actOnTask(key:TaskKey,close:Boolean){
        if(pendingTask || locked || !rootEnabled || tasks.none {it.key==key}) {render(); return}
        pendingTask=true
        root.execute(if(close) "close" else "resume",key,fail={
            pendingTask=false; toast(if(close) "Android couldn’t remove this task" else "Couldn’t resume this task")
            render(); if(foreground) readTasks()
        }) {
            pendingTask=false
            if(close){
                fun reconcile(){
                    if(!foreground || !rootEnabled)return
                    val previous=tasks
                    allTasks=allTasks.filterNot {it.key==key};rebuild(null)
                    renderCards(previous);readTasks()
                }
                if(closing){
                    pendingTask=true
                    val departing=motion
                    fun finishAfterMotion(){
                        if(motion===departing && closing)stage.postOnAnimation {finishAfterMotion()}
                        else {pendingTask=false;if(!isDestroyed)reconcile()}
                    }
                    finishAfterMotion()
                }else reconcile()
            }
        }
    }
    override fun onConfigurationChanged(newConfig:android.content.res.Configuration){
        super.onConfigurationChanged(newConfig)
        if(tablet!=resources.getBoolean(R.bool.tablet_layout) && !isFinishing && !isDestroyed)recreate()
    }
    override fun onDestroy() { root.shutdown(); loader.shutdownNow(); super.onDestroy() }
    private fun refresh() {
        val serial = ++generation
        loader.execute {
            val savedStyle=style
            val restored=if(savedStyle !in listOf("Glassworks","Default")) runCatching {IconPack.load(packageManager,savedStyle)}.getOrNull() else null
            val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val entries = packageManager.queryIntentActivities(query,0).filter { it.activityInfo.packageName != packageName }.map {
                Entry(ComponentName(it.activityInfo.packageName,it.activityInfo.name).flattenToString(),it.loadLabel(packageManager).toString(),it)
            }.distinctBy { it.id }.sortedBy { it.label.lowercase() }
            runOnUiThread {
                if (isDestroyed || generation!=serial) return@runOnUiThread
                if(savedStyle==style){
                    pack=restored
                    if(restored==null && savedStyle !in listOf("Glassworks","Default")) {
                        prefs.edit().putString("style","Default").remove("styleName").apply()
                        toast("Icon pack unavailable. Using default icons.")
                    }
                }
                apps=entries; loaded=true; recents.retainAll(entries.map { it.id }.toSet()); drawDock(); if(!tracking && motion==null && !pendingTask && !closing)render()
            }
        }
    }
    private fun previewSummary():String {
        if(gridHome)return "Normal mode · Swipe sideways for more home apps. Hold and drag an icon to move it."
        if(!rootEnabled) return "Normal mode shows launch shortcuts. Root mode shows available Android task snapshots."
        if(tasks.isEmpty()) return "No recent tasks."
        val states=tasks.groupingBy {it.status}.eachCount()
        return "Previews: "+states.entries.joinToString(" · ") { "${it.value} ${it.key}" }
    }
    private fun options() {
        panels.menu(listOf(
            Option(if(drawer) "Home" else "Launcher") { show(!drawer) },
            Option("Find apps") { toggleSearch() },
            Option("Settings") { settingsPage() }
        ))
    }
    private var transferring=false
    private fun chooseBackup(importing:Boolean){
        if(transferring)return
        val picker=Intent(if(importing)Intent.ACTION_OPEN_DOCUMENT else Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType(if(importing)"*/*" else "application/zip")
        if(!importing)picker.putExtra(Intent.EXTRA_TITLE,"webThings-settings.zip")
        try{startActivityForResult(picker,if(importing)202 else 201)}
        catch(_:ActivityNotFoundException){toast("No Android document picker available")}
    }
    private fun transferSettings(uri:Uri,importing:Boolean){
        if(transferring)return
        transferring=true
        panels.guide("Backup",listOf("Please wait" to if(importing)"Checking backup…" else "Saving backup…"),emptyList())
        loader.execute {
            val backup=SettingsBackup(applicationContext)
            val ok=runCatching {
                if(importing)requireNotNull(contentResolver.openInputStream(uri)).use(backup::restore)
                else requireNotNull(contentResolver.openOutputStream(uri,"wt")).use(backup::export)
            }.isSuccess
            runOnUiThread {
                transferring=false
                if(isDestroyed)return@runOnUiThread
                panels.hide()
                if(ok && importing){toast("Settings imported");recreate()}
                else if(ok)toast("Settings exported")
                else toast(if(importing)"Could not restore this backup. Check the file and available space." else "Could not save backup")
            }
        }
    }
    private fun settingsPage(){
        if(search.isShown) show(true)
        val appearance=mutableListOf<Option>()
        if(mode==Mode.NORMAL && !checking && !prefs.getBoolean("root",false)){
            appearance.add(Option("Home screen",if(gridHome)"App grid" else "Cards"){
                grid.toggle();card=0;shift=0f;render();settingsPage()
            })
            if(gridHome){
                appearance.add(Option("Choose home apps"){chooseHomeApps()})
                appearance.add(Option("Grid columns",if(grid.columns==0)"Automatic" else grid.columns.toString()){
                    panels.menu((listOf(0)+(2..8)).map {n->Option(if(n==0)"Automatic" else "$n columns"){
                        grid.columns(n);render();settingsPage()
                    }})
                })
            }
        }
        appearance.addAll(listOf(
            Option("App list",if(continuous)"Continuous" else "Pages") {
                prefs.edit().putBoolean("pagedDrawer",continuous).apply()
                prepared=false;listKey=null;render()
            },
            Option("Card style",if(stacked) "Stacked" else "Classic") {
                stacked=!stacked; prefs.edit().putBoolean("stacked",stacked).apply();render()
            },
            Option("Icon style",prefs.getString("styleName",null) ?: style) {iconChoices()},
            Option("Wallpaper",backgrounds.current) {wallpaperChoices()},
            Option("Status bar",if(androidBar) "Android" else "webOS") {
                prefs.edit().putBoolean("androidStatusBar",!androidBar).apply()
                reopenSettings=true;recreate()
            },
            Option("Reset dock") {
                panels.dockAction("Restore the four original dock shortcuts?", "Reset dock") {
                    saveSlots(DockSlots.defaults);toast("Dock restored")
                }
            }).filterNot {gridHome && it.title=="Card style"})
        val keyboard=Option("Type to search",if(prefs.getBoolean("typeSearch",true)) "Enabled" else "Disabled") {
            prefs.edit().putBoolean("typeSearch",!prefs.getBoolean("typeSearch",true)).apply()
        }
        val multitasking=mutableListOf(Option("Launcher mode",if(checking) "Cancel" else mode.title){
            if(checking){panels.hide();normalMode("Cancelled")}else chooseMode()
        },Option("Gestures"){gesturePage()})
        moduleOption()?.let {multitasking.add(it)}
        if(rootEnabled){
            multitasking.add(Option("Card groups",if(grouped)"Enabled" else "Disabled"){
                val focus=tasks.getOrNull(card)?.key
                prefs.edit().putBoolean("groups",!grouped).apply();rebuild(focus);renderCards()
            })
            multitasking.add(Option("Arrange cards"){arrange()})
        }
        if(rootEnabled) multitasking.add(Option("Refresh previews") {
            if(!pendingTask){ panels.updateStatus("Reading snapshots…"); readTasks() }
        })
        panels.settings(listOf("Appearance" to appearance,"Physical keyboard" to listOf(keyboard),"Multitasking" to multitasking,"Backup" to listOf(
            Option("Export settings"){chooseBackup(false)},Option("Import settings"){chooseBackup(true)}
        ),"System" to listOf(
            Option("Default home app") { open(Intent(Settings.ACTION_HOME_SETTINGS)) },
            Option("Android settings") { open(Intent(Settings.ACTION_SETTINGS)) }
        )),previewSummary())
    }
    private fun overview(){
        if(gridHome || cardCount==0 || drawer || pendingTask) return
        val items=(0 until cardCount).mapNotNull { i ->
            val task=if(rootEnabled)tasks.getOrNull(i) else null
            val entry=if(task!=null) apps.find {it.info.activityInfo.packageName==task.key.pkg} else apps.find {it.id==recents.getOrNull(i)}
            val title=entry?.label ?: task?.key?.pkg ?: return@mapNotNull null
            val image=ImageView(this).apply {
                tag="tile$i"
                if(task?.image!=null){setImageBitmap(task.image);scaleType=ImageView.ScaleType.CENTER_CROP}
                else {scaleType=ImageView.ScaleType.CENTER_INSIDE; if(entry!=null) bindIcon(entry,dp(54)) else setImageDrawable(packageManager.defaultActivityIcon)}
            }
            Tile(title,image){
                card=i;renderCards()
                deck.scaleX=.45f;deck.scaleY=.45f;deck.alpha=.45f
                deck.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(275).start()
            }
        }
        if(items.isNotEmpty()) panels.allCards(items)
    }
    private fun beginSearch(){
        show(true)
        dock.visibility=View.GONE
        (search.parent as View).visibility=View.VISIBLE
        search.visibility=View.VISIBLE;search.requestFocus()
    }
    private fun toggleSearch() {
        if(search.visibility==View.VISIBLE) { show(true); return }
        beginSearch()
        search.post { getSystemService(InputMethodManager::class.java).showSoftInput(search,0) }
    }
    private fun show(all: Boolean) {
        stopMotion()
        val changing=drawer!=all
        drawer=all; page=0
        if(search.visibility==View.VISIBLE) {
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(search.windowToken,0)
            dock.visibility=View.VISIBLE; search.visibility=View.GONE
            (search.parent as View).visibility=View.GONE;search.text.clear()
        }
        menu.text=if(all) "Launcher ▾" else "webThings ▾"
        menu.background=glass(0xff424446,0xff080809,10)
        if(!changing || stage.height==0) { render(); return }
        if(all) { renderPages(); reveal(0f) } else renderCards()
        settleTray(all)
    }
    private fun back() { if(opening!=null)clearOpening() else if(dockDrag.active) dockDrag.cancel() else if(panels.visible) panels.hide() else if(drawer) show(search.visibility==View.VISIBLE) else { card=0; render() } }
    @Deprecated("Legacy Android back") override fun onBackPressed() = back()
    internal fun open(intent: Intent): Boolean = try {
        if(launchCommitted)intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
        startActivity(intent); true } catch (_: ActivityNotFoundException) {
        toast("No compatible app installed"); false
    } catch (_: SecurityException) { toast("Android blocked this action"); false }
    internal fun toast(message: String) = Toast.makeText(this,message,Toast.LENGTH_SHORT).show()
    private fun saveRecent() { prefs.edit().putString("recent",recents.joinToString("|")).apply() }
    private var opening:View?=null
    private var launchCommitted=false
    private fun clearOpening(){
        val view=opening ?: return
        opening=null;launchCommitted=false;view.animate().cancel();(view.parent as? ViewGroup)?.removeView(view)
    }
    // Form a card, then expand the same surface through the Android handoff.
    private fun launchCard(icon:ImageView,name:String,start:()->Unit){
        if(opening!=null)return
        val host=requireNotNull(findViewById<FrameLayout>(android.R.id.content))
        if(!android.animation.ValueAnimator.areAnimatorsEnabled() || stage.width<=0 || host.width<=0){start();return}
        val rect=cardDestination(stage,stacked);val location=IntArray(2);host.getLocationOnScreen(location)
        val dx=rect.centerX()-location[0]-host.width*.5f;val dy=rect.centerY()-location[1]-host.height*.5f
        val w=rect.width().roundToInt().coerceAtLeast(1);val h=rect.height().roundToInt().coerceAtLeast(1)
        val tile=row().apply {
            orientation=LinearLayout.VERTICAL;clipToOutline=true;isClickable=true;elevation=dp(12).toFloat()
            background=glass(0xff495661,0xff131b22,14);contentDescription="Opening $name"
            addView(label(name,14f),match,dp(30));addView(icon,min(dp(76),w),min(dp(76),h/2))
            translationX=dx;translationY=dy+dp(26);scaleX=.57f;scaleY=.57f;alpha=0f
        }
        opening=tile;host.addView(tile,FrameLayout.LayoutParams(w,h,Gravity.CENTER))
        tile.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(dy).setDuration(98)
            .setInterpolator(android.view.animation.DecelerateInterpolator()).withEndAction {
                if(opening===tile)tile.animate().scaleX(1.05f*host.width/w).scaleY(1.05f*host.height/h)
                    .translationX(0f).translationY(0f).setDuration(112)
                    .setInterpolator(android.view.animation.AccelerateInterpolator()).withEndAction {
                        if(opening===tile){
                            if(foreground && hasWindowFocus() && !locked){launchCommitted=true;start()}
                            tile.postDelayed({if(opening===tile)clearOpening()},450)
                        }
                    }.start()
            }.start()
    }
    private fun launch(app:Entry){
        if(opening!=null)return
        launchCard(ImageView(this).apply {bindIcon(app,dp(76))},app.label){startEntry(app)}
    }
    private fun startEntry(app: Entry,fromCard:Boolean=false) {
        val component = ComponentName.unflattenFromString(app.id) ?: return
        val intent=Intent.makeMainActivity(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        if(fromCard)intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
        if(open(intent)) {
            recents.remove(app.id); recents.add(0,app.id); if(recents.size>16) recents.removeAt(16)
            card=0; saveRecent(); show(false)
        } else refresh()
    }
    private fun slots()=DockSlots.defaults.mapIndexed { index,role -> prefs.getString("slot$index",role) ?: role }
    private fun saveSlots(values:List<String>,changed:Int?=null){
        val editor=prefs.edit()
        values.forEachIndexed { index,value-> editor.putString("slot$index",value) }
        editor.apply();drawDock()
        if(changed!=null) dock.getChildAt(changed)?.apply {
            scaleX=.78f; scaleY=.78f
            animate().scaleX(1f).scaleY(1f).setDuration(210).setInterpolator(android.view.animation.OvershootInterpolator(1.3f)).start()
        }
    }
    private fun place(item:String,from:Int?,to:Int){
        saveSlots(DockSlots.drop(slots(),item,from,to),to)
    }
    private fun holdShortcut(icon:ImageView,item:String,from:Int?,target:DockDrag.Target?=null,onHold:()->Unit){
        if(!tracking || !dock.isShown || drag!=Drag.WAIT){onHold();return}
        tracking=false;velocity?.recycle();velocity=null;lastTap=-1000L
        dockDrag.begin(icon,x0,y0,target){ dest -> if(dest==null) onHold() else place(item,from,dest) }
    }
    private fun refreshIcons(){panels.hide();prepared=false;listKey=null;drawDock();render()}
    private fun editIcon(app:Entry){
        fun select(value:String?){AppIcons.set(this,app.id,value);refreshIcons()}
        val choices=Motif.entries.map {kind->
            val image=ImageView(this).apply {setImageBitmap(glassworks.draw(kind,dp(56),app.id){app.info.loadIcon(packageManager)})}
            Tile(kind.name.lowercase().replaceFirstChar {it.uppercase()},image){select(kind.name)}
        }
        panels.editIcon(app.label,AppIcons.choice(this,app.id),choices,{
            editingIcon=app.id
            try {startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),132)}
            catch(_:ActivityNotFoundException){editingIcon=null;toast("No image picker installed")}
        },{select("original")},{select(null)})
    }
    private fun pin(app:Entry){
        val home=if(!gridHome)emptyList() else {
            val ids=grid.ids(apps.map {it.id})
            listOf(Option(if(app.id in ids)"Remove from Home" else "Add to Home"){
                val slots=grid.slots(apps.map {it.id})
                grid.choose(if(app.id in ids)GridSlots.remove(slots,app.id) else GridSlots.add(slots,app.id));render()
            })
        }
        panels.menu(home+listOf(Option("Change icon"){editIcon(app)})+List(4){ i->Option("Dock · ${i+1}"){place(app.id,null,i)} } +
            Option("App info"){open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:${app.info.activityInfo.packageName}")))})
    }
    private val glassworks = Glassworks()
    private var pack:IconPack?=null
    private val style get()=prefs.getString("style",null) ?: if(prefs.getBoolean("glassworks",true)) "Glassworks" else "Default"
    private val themed get()=style=="Glassworks"
    private fun iconChoices(){
        loader.execute {
            val installed=IconPack.find(packageManager)
            runOnUiThread {
                if(isDestroyed || !panels.visible) return@runOnUiThread
                val classic=(0..3).map {slot->ImageView(this).apply {setImageBitmap(dockArt(slot,dp(48)))}}
                val original=apps.take(4).map {entry->ImageView(this).apply {setImageDrawable(entry.info.loadIcon(packageManager))}}
                panels.iconStyles(style,listOf("Glassworks" to classic,"Default" to original),installed) {id->
                    val custom=id!="Glassworks" && id!="Default"
                    if(custom) toast("Reading icon pack…")
                    loader.execute {
                        val chosen=if(custom) runCatching {IconPack.load(packageManager,id)}.getOrNull() else null
                        runOnUiThread applyPack@{
                            if(isDestroyed) return@applyPack
                            if(custom && chosen==null){toast("This pack has no readable appfilter icon map");return@applyPack}
                            pack=chosen
                            prefs.edit().putString("style",id).putString("styleName",installed.find {it.id==id}?.label ?: id).apply()
                            panels.hide();listKey=null;drawDock();render()
                        }
                    }
                }
            }
        }
    }
    override fun dispatchKeyEvent(event:KeyEvent):Boolean {
        if(event.action==KeyEvent.ACTION_DOWN && event.repeatCount==0 && !event.isCtrlPressed && !event.isMetaPressed &&
            !event.isAltPressed && event.isFromSource(InputDevice.SOURCE_KEYBOARD) && event.device?.isVirtual==false &&
            prefs.getBoolean("typeSearch",true) && !panels.visible && !search.isShown && !locked){
            val code=event.unicodeChar
            if(code>0 && Character.isValidCodePoint(code) && !Character.isISOControl(code) && !Character.isWhitespace(code)){
                beginSearch()
                search.setText(String(Character.toChars(code))); search.setSelection(search.length())
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }
    private fun ImageView.bindIcon(entry:Entry, size:Int, slot:Int?=null) {
        AppIcons.drawable(this@HomeActivity,entry.id,size,glassworks){entry.info.loadIcon(packageManager)}?.let {setImageDrawable(it);return}
        pack?.icon(entry.id)?.let {setImageDrawable(it);return}
        val motif=Motif.select(themed,entry.info.activityInfo.packageName,entry.label,slot)
        if(motif==null) setImageDrawable(entry.info.loadIcon(packageManager))
        else setImageBitmap(glassworks.draw(motif,size.coerceIn(1,512),entry.id) { entry.info.loadIcon(packageManager) })
    }

    private fun dockSize()=if(tablet)62 else resources.configuration.run { dockIconDp(screenWidthDp,screenHeightDp) }
    private fun drawDock() {
        dockDrag.cancel()
        val values=slots()
        dock.removeAllViews()
        for(i in 0..(if(tablet)5 else 4)) {
            val frame = FrameLayout(this)
            val image = ImageView(this).apply { scaleType=ImageView.ScaleType.FIT_CENTER }
            val side=dp(dockSize()).coerceAtMost(dp(resources.configuration.screenWidthDp/5-4))
            frame.addView(image,FrameLayout.LayoutParams(side,side,Gravity.CENTER))
            if(tablet && i==4){
                val gallery=apps.firstOrNull {it.info.activityInfo.packageName.substringAfterLast('.') in listOf("gallery3d","gallery","photos")}
                if(gallery!=null){
                    image.bindIcon(gallery,side);frame.contentDescription=gallery.label;frame.tap {launch(gallery)}
                }else{
                    image.setImageResource(android.R.drawable.ic_menu_search);frame.contentDescription="Search apps";frame.tap {toggleSearch()}
                }
            }else if(i==if(tablet)5 else 4) {
                image.setImageBitmap(dockArt(4,side))
                frame.contentDescription="Toggle launcher"; frame.tap { show(!drawer) }
            } else {
                val item=values[i]
                val role=DockSlots.defaults.indexOf(item).takeIf {it>=0}
                val intent=role?.let {defaults[it]}
                val resolved=intent?.resolveActivity(packageManager)
                val target=if(role==null) apps.find {it.id==item} else apps.find {it.id==resolved?.flattenToString()}
                    ?: apps.find {it.info.activityInfo.packageName==resolved?.packageName}
                if(role==null && target==null){
                    frame.contentDescription="Empty dock slot ${i+1}"
                    frame.tap { show(true);toast("Hold an app and drag it here") }
                } else {
                    val name=target?.label ?: labels[requireNotNull(role)]
                    frame.contentDescription=name
                    if(target!=null) image.bindIcon(target,side,role)
                    else if(themed) image.setImageBitmap(dockArt(requireNotNull(role),side))
                    else image.setImageDrawable(intent?.resolveActivityInfo(packageManager,0)?.loadIcon(packageManager)
                        ?: packageManager.defaultActivityIcon)
                    frame.tap {
                        if(target!=null && (role==null || target.id==resolved?.flattenToString())) launch(target)
                        else if(intent!=null) launchCard(ImageView(this@HomeActivity).apply {setImageDrawable(image.drawable?.constantState?.newDrawable())},name){open(intent)}
                    }
                    frame.setOnLongClickListener {
                        holdShortcut(image,item,i){
                            panels.dockAction(name,"Delete",change=target?.let {app->{editIcon(app)}}){
                                saveSlots(slots().toMutableList().apply { this[i]=DockSlots.EMPTY })
                            }
                        };true
                    }
                }
            }
            dock.addView(frame,LinearLayout.LayoutParams(0,match,1f))
        }
    }
    private fun filtered():List<Entry> {
        val term=search.text.toString().trim()
        val builtIn=android.content.pm.ApplicationInfo.FLAG_SYSTEM or android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
        return apps.filter {entry->
            shelf.group.includes(entry.info.activityInfo.applicationInfo.flags and builtIn != 0) &&
                entry.label.contains(term,ignoreCase=true)
        }
    }
    private fun emptyMessage()=when {
        !loaded->"Loading apps…"
        search.text.isNotBlank()->"No matching apps"
        shelf.group==AppGroup.INSTALLED->"No downloaded apps"
        else->"No apps here"
    }
    private fun render() {
        if(stage.width<=0 || stage.height<=0) return
        stopMotion()
        renderCards()
        prepared=false
        if(drawer) renderPages()
        else stage.post { if(!prepared && !drawer && !tracking && !isDestroyed && stage.height>0) renderPages() }
        reveal(if(drawer) 1f else 0f)
    }
    private var listQuery=""
    private fun renderPages() {
            if(prepared && page==0 && pages.tag==0) { (pages.getChildAt(0) as? ScrollView)?.scrollTo(0,0);offset(0f,true); return }
            prepared=true
            counter.visibility=if(continuous)View.GONE else View.VISIBLE
            if(continuous){renderList();return}
            listKey=null
            pages.removeAllViews()
            val sizing=Layout(stage.width,drawerArea,density,tablet)
            val results=filtered()
            maxPage=max(0,(results.size-1)/sizing.capacity); page=page.coerceIn(0,maxPage)
            pages.tag=page
            counter.text=if(maxPage<6) (0..maxPage).joinToString(" ") { if(it==page) "┃" else "│" } else "${page+1} / ${maxPage+1}"
            if(results.isEmpty()) {
                pages.addView(label(emptyMessage()),match,match); return
            }
            for(index in max(0,page-1)..min(maxPage,page+1)) {
            val grid=GridLayout(this).apply { columnCount=sizing.columns; rowCount=sizing.rows }
            results.drop(index*sizing.capacity).take(sizing.capacity).forEach { app ->
                val tile=appTile(app,sizing)
                grid.addView(tile,GridLayout.LayoutParams().apply { width=sizing.cellWidth; height=sizing.cellHeight })
            }
            grid.tag=index
            pages.addView(grid,match,match)
            }
            offset(0f,true)
    }
    /** One vertically scrolling list. Kept while unchanged, since it holds every app. */
    private fun renderList(){
        val sizing=Layout(stage.width,drawerArea,density,tablet)
        val results=filtered()
        val query=search.text.toString().trim()
        maxPage=0;page=0;pages.tag=0
        val key=listOf(shelf.group,query,results.map {Triple(it.id,it.label,it.info.activityInfo.applicationInfo.sourceDir)},sizing.width,sizing.height,style,pack!=null,loaded)
        if(key==listKey && pages.getChildAt(0)!=null)return
        listKey=key
        val kept=if(query==listQuery)(pages.getChildAt(0) as? ScrollView)?.scrollY ?: 0 else 0
        listQuery=query
        pages.removeAllViews()
        if(results.isEmpty()){
            pages.addView(label(emptyMessage()),match,match);return
        }
        val list=GridLayout(this).apply {columnCount=sizing.columns}
        val waiting=ArrayDeque<Pair<ImageView,Entry>>()
        results.forEachIndexed {index,app->
            val now=index<sizing.capacity*2
            val tile=appTile(app,sizing,now)
            if(!now)waiting.add(tile.getChildAt(0) as ImageView to app)
            list.addView(tile,GridLayout.LayoutParams().apply {width=sizing.cellWidth;height=sizing.cellHeight})
        }
        val scroll=ScrollView(this).apply {isVerticalScrollBarEnabled=true;addView(list)}
        pages.addView(scroll,match,match)
        if(kept>0)scroll.post {scroll.scrollTo(0,kept)}
        // Draw the rest of the icons a few at a time to keep the first swipe smooth.
        fun bind(){
            if(scroll.parent==null || isDestroyed)return
            repeat(min(8,waiting.size)){val (image,app)=waiting.removeFirst();image.bindIcon(app,sizing.iconSize)}
            if(waiting.isNotEmpty())pages.post {bind()}
        }
        if(waiting.isNotEmpty())pages.post {bind()}
    }
    private fun appTile(app:Entry,sizing:Layout,icon:Boolean=true,move:DockDrag.Target?=null)=row().apply {
                    orientation=LinearLayout.VERTICAL
                    addView(ImageView(this@HomeActivity).apply { if(icon)bindIcon(app,sizing.iconSize) },sizing.iconSize,sizing.iconSize)
                    addView(label(app.label,13f).apply { setPadding(dp(4),dp(5),dp(4),0); setShadowLayer(0f,0f,0f,Color.TRANSPARENT) },match,wrap)
                    tap { launch(app) }
                    setOnLongClickListener { holdShortcut(getChildAt(0) as ImageView,app.id,null,move){pin(app)};true }
                }

    private fun chooseHomeApps(){
        val entries=apps.map {it.id to it.label}
        val all=entries.map {it.first}
        panels.chooseGridApps(entries,grid.ids(all)){ids->grid.choose(GridSlots.select(grid.slots(all),ids));render()}
    }
    private fun renderHomeGrid(){
        deck.removeAllViews();quickSearch.visibility=View.GONE
        val sizing=Layout(stage.width,(stage.height-dp(19)).coerceAtLeast(1),density,tablet,grid.columns)
        val available=apps.associateBy {it.id}
        val slots=grid.slots(available.keys.toList())
        val chosen=slots.map {it?.let(available::get)}
        // A drag can also drop onto one new page.
        grid.lastPage=chosen.indexOfLast {it!=null}.coerceAtLeast(0)/sizing.capacity+if(gridDragging!=null)1 else 0
        grid.page=grid.page.coerceIn(0,grid.lastPage)
        shift=0f
        if(chosen.all {it==null} && gridDragging==null){
            if(loaded)deck.addView(label("Choose home apps").apply {
                background=glass(0xaa445364,0xaa18222d,14);tap {chooseHomeApps()}
            },FrameLayout.LayoutParams(dp(180),dp(46),Gravity.CENTER))
            return
        }
        for(i in max(0,grid.page-1)..min(grid.lastPage,grid.page+1)){
            val group=GridLayout(this).apply {tag=i;columnCount=sizing.columns;rowCount=sizing.rows}
            for(cell in 0 until sizing.capacity){
                val index=i*sizing.capacity+cell
                val app=chosen.getOrNull(index)
                val view=if(app==null)View(this) else appTile(app,sizing,move=GridMove(app.id,index,sizing))
                if(app!=null && app.id==gridDragging)view.alpha=.28f
                group.addView(view,GridLayout.LayoutParams().apply {width=sizing.cellWidth;height=sizing.cellHeight})
            }
            deck.addView(group,match,match)
        }
        if(grid.lastPage>0)deck.addView(label("${grid.page+1} / ${grid.lastPage+1}",12f),FrameLayout.LayoutParams(match,dp(19),Gravity.BOTTOM))
        offset(0f,false)
    }
    /** Drag a home icon to any cell, across pages, or onto the Remove strip. */
    private inner class GridMove(val id:String,val from:Int,val sizing:Layout):DockDrag.Target {
        private var cell:View?=null
        private var remove:TextView?=null
        private var edge=0
        private var destination:Int?=null
        private var removing=false
        private val flip=object:Runnable {
            override fun run(){
                val next=(grid.page+edge).coerceIn(0,grid.lastPage)
                if(edge!=0 && next!=grid.page){
                    grid.page=next;renderCards();cell?.visibility=View.INVISIBLE;destination=null
                    stage.postDelayed(this,800)
                }
            }
        }
        private fun show(){
            if(cell!=null)return
            gridDragging=id;renderCards()
            cell=View(this@HomeActivity).apply {background=glass(0x55d8f5ff,0x55367699,12);visibility=View.INVISIBLE}
            stage.addView(cell,FrameLayout.LayoutParams(sizing.cellWidth,sizing.cellHeight))
            remove=label("✕  Remove from Home",13f).apply {background=glass(0xe05b3a3a,0xe0331c1c,12)}
            stage.addView(remove,FrameLayout.LayoutParams(dp(210),dp(34),Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        }
        override fun move(x:Float,y:Float,overDock:Boolean){
            show()
            val at=IntArray(2);stage.getLocationOnScreen(at)
            // The dragged icon floats a little above the finger.
            val px=x-at[0];val py=y-at[1]-sizing.iconSize*.35f
            val inside=!overDock && y-at[1]<stage.height
            removing=inside && py<dp(38)
            remove?.alpha=if(removing)1f else .7f
            remove?.scaleX=if(removing)1.08f else 1f;remove?.scaleY=remove?.scaleX ?: 1f
            val side=if(!inside || removing)0 else if(px<dp(22))-1 else if(px>stage.width-dp(22))1 else 0
            if(side!=edge){edge=side;stage.removeCallbacks(flip);if(side!=0)stage.postDelayed(flip,600)}
            if(inside && !removing){
                val column=(px/sizing.cellWidth).toInt().coerceIn(0,sizing.columns-1)
                val line=(py/sizing.cellHeight).toInt().coerceIn(0,sizing.rows-1)
                destination=grid.page*sizing.capacity+line*sizing.columns+column
                cell?.apply {visibility=View.VISIBLE;translationX=(column*sizing.cellWidth).toFloat();translationY=(line*sizing.cellHeight).toFloat()}
            }else{destination=null;cell?.visibility=View.INVISIBLE}
        }
        override fun drop(x:Float,y:Float){
            val slots=grid.slots(apps.map {it.id})
            if(removing)grid.choose(GridSlots.remove(slots,id))
            else destination?.let {if(slots.getOrNull(from)==id)grid.arrange(GridSlots.move(slots,from,it))}
        }
        override fun end(){
            stage.removeCallbacks(flip)
            cell?.let(stage::removeView);remove?.let(stage::removeView)
            val shown=cell!=null;cell=null;remove=null
            gridDragging=null
            if(shown && !isDestroyed)renderCards()
        }
    }
    private fun renderCards(previous:List<RootCard> = emptyList()) {
            zoom.clear();expansion=0f;dock.alpha=1f
            if(!drawer){quickSearch.alpha=1f;wall.scaleX=1f;wall.scaleY=1f}
            if(gridHome){renderHomeGrid();return}
            val retained=mutableMapOf<TaskKey,View>()
            if(previous.isNotEmpty()){
                for(j in deck.childCount-1 downTo 0){
                    val v=deck.getChildAt(j);val key=previous.getOrNull(v.tag as Int)?.key
                    if(key!=null && tasks.any {it.key==key})retained[key]=v else deck.removeViewAt(j)
                }
            }else deck.removeAllViews()
            val sizing=Layout(stage.width,stage.height,density,tablet)
            val history=recents.mapNotNull { id -> apps.find { it.id==id } }
            val last=if(rootEnabled) tasks.lastIndex else history.lastIndex
            card=card.coerceIn(0,max(0,last))
            quickSearch.visibility=if(!tablet && stacked && stage.height>dp(155)) View.VISIBLE else View.GONE
            val width=if(stacked) min((stage.width*.56f).toInt(),(stage.height*.83f).toInt()) else sizing.cardWidth
            val height=if(stacked) min((stage.height*.7f).toInt(),width*3/2) else sizing.cardHeight
            val indices=if(stacked) min(last,card+3) downTo max(0,card-1) else max(0,card-2)..min(last,card+2)
            for(i in indices) {
                if(rootEnabled){
                    val task=tasks[i]
                    val kept=retained.remove(task.key)
                    if(kept!=null){kept.tag=i;if(stacked)kept.bringToFront();continue}
                    val entry=apps.find {it.info.activityInfo.packageName==task.key.pkg}
                    val count=if(grouped)order.members(task.key).size else 1
                    val title=(entry?.label ?: task.key.pkg)+if(count>1)"  ·  $count cards" else ""
                    val panel=row().apply {
                        tag=i; orientation=LinearLayout.VERTICAL; elevation=dp(7).toFloat(); clipToOutline=true
                        background=glass(0xff414b54,0xff15191f,14)
                        addView(label(title,13f).apply { setPadding(dp(8),0,dp(8),0) },match,dp(27))
                        val preview=ImageView(this@HomeActivity).apply {
                            tag="preview"
                            if(task.image!=null){ setImageBitmap(task.image); scaleType=ImageView.ScaleType.CENTER_CROP }
                            else {
                                scaleType=ImageView.ScaleType.CENTER_INSIDE
                                if(entry!=null) bindIcon(entry,dp(64)) else setImageDrawable(packageManager.defaultActivityIcon)
                            }
                        }
                        addView(preview,LinearLayout.LayoutParams(match,0,1f))
                        setOnClickListener { val index=it.tag as Int;if(index==card) openCard() else focusCard(index) }
                        setOnLongClickListener { arrange(task.key);true }
                    }
                    deck.addView(panel,FrameLayout.LayoutParams(width,height,Gravity.CENTER))
                    continue
                }
                val app=history[i]
                val panel=row().apply {
                    orientation=LinearLayout.VERTICAL; background=glass(0xf6f6f8fa,0xebc5cdd4,14); elevation=dp(7).toFloat(); clipToOutline=true
                    val accent=when(i%3) { 0 -> 0xff316d28; 1 -> 0xff225773; else -> 0xff68507b }
                    addView(label(app.label,16f).apply { background=glass(accent,0xff18252d,0); setPadding(dp(6),0,dp(6),0) },match,dp(38))
                    val icon=ImageView(this@HomeActivity).apply { bindIcon(app,dp(100)); scaleType=ImageView.ScaleType.FIT_CENTER; val p=dp(10);setPadding(p,p,p,p) }
                    addView(icon,LinearLayout.LayoutParams(min(dp(120),sizing.cardWidth),0,1f))

                    tag=i
                    tap { if(i==card) openCard() else focusCard(i) }
                    setOnLongClickListener { if(i==card) dismiss() else focusCard(i); true }
                }
                deck.addView(panel,FrameLayout.LayoutParams(width,height,Gravity.CENTER))
            }
            retained.values.forEach {deck.removeView(it)}
            offset(0f,false)
    }

    private var motion:android.animation.ValueAnimator?=null
    /** A page turn still animating: its final offset and how to commit it. */
    private var turn:Pair<Float,()->Unit>?=null
    private fun stopMotion() {
        motion?.apply { removeAllListeners(); cancel() }; motion=null;closing=false;turn=null
    }
    private fun glide(from:Float,to:Float,frame:(Float)->Unit,millis:Long?=null,done:()->Unit={}) {
        stopMotion()
        motion=android.animation.ValueAnimator.ofFloat(from,to).apply {
            duration=millis ?: if(drag==Drag.CARD) 220L else 310L
            interpolator=if(millis!=null)android.view.animation.PathInterpolator(.28f,.05f,.45f,1f) else if(drag==Drag.PAGE)android.animation.TimeInterpolator {snap(it)} else android.view.animation.PathInterpolator(.19f,.77f,.26f,1f)
            addUpdateListener { frame(it.animatedValue as Float) }
            addListener(object:android.animation.AnimatorListenerAdapter(){
                override fun onAnimationEnd(animation:android.animation.Animator){ motion=null; done() }
            }); start()
        }
    }
    private var progress=0f
    private fun reveal(value:Float){
        deck.animate().cancel()
        progress=value
        tray.visibility=if(value==0f) View.GONE else View.VISIBLE
        tray.translationY=(1-value)*stage.height
        tray.alpha=.48f+.52f*value
        wall.scaleX=1f+.035f*value;wall.scaleY=wall.scaleX
        quickSearch.alpha=1f-value
        deck.scaleX=1-.16f*value; deck.scaleY=deck.scaleX; deck.alpha=1-value
    }
    private fun settleTray(open:Boolean){
        drawer=open
        if(!open && shelf.group!=AppGroup.ALL){
            shelf.select(AppGroup.ALL);prepared=false;listKey=null
        }
        menu.text=if(open) "Launcher ▾" else "webThings ▾"
        menu.background=glass(0xff424446,0xff080809,10)
        glide(progress,if(open) 1f else 0f,::reveal)
    }
    private fun stride(grid:Boolean)=if(grid || gridHome) stage.width else if(stacked) stage.width/2 else Layout(stage.width,stage.height,density,tablet).cardWidth+dp(12)
    private var shift=0f
    private fun offset(distance:Float,grid:Boolean){
        if(grid==drawer) shift=distance
        val parent=if(grid) pages else deck
        val gap=stride(grid).coerceAtLeast(1)
        val current=if(grid) page else card
        for(j in 0 until parent.childCount){
            val view=parent.getChildAt(j)
            val index=view.tag as? Int ?: continue
            if(grid || gridHome) view.translationX=(index-(if(grid)current else this.grid.page))*gap+distance
            else {
                val pose=cardPose(index-current+distance/gap,stage.width,stage.height,gap,stacked)
                view.translationX=pose.x; view.translationY=pose.y; view.rotation=pose.rotation
                view.scaleX=pose.scale; view.scaleY=pose.scale; view.alpha=pose.alpha
                view.isClickable=pose.alpha>.01f; view.isLongClickable=view.isClickable
                view.visibility=if(pose.alpha<=0f) View.INVISIBLE else View.VISIBLE
            }
        }
    }
    private fun focusCard(index:Int){
        if(abs(index-card)<=1) move(index-card)
        else { card=index;renderCards();offset(stride(false)*.45f,false);move(0) }
    }
    private fun move(delta:Int){
        if(gridHome && !drawer){
            val next=(grid.page+delta).coerceIn(0,grid.lastPage)
            turnPage(((grid.page-next)*stage.width).toFloat(),false){grid.page=next;renderCards()}
            return
        }
        val grid=drawer
        val current=if(grid) page else card
        val next=(current+delta).coerceIn(0,if(grid) maxPage else max(0,cardCount-1))
        if(abs(next-current)>1){ page=next; renderPages(); return }
        turnPage(((current-next)*stride(grid)).toFloat(),grid) {
            if(grid){ page=next; renderPages() } else { card=next; renderCards() }
        }
    }
    private fun turnPage(target:Float,grid:Boolean,commit:()->Unit){
        glide(shift,target,{offset(it,grid)}){turn=null;commit()}
        // Without animations the glide has already finished.
        if(motion?.isRunning==true)turn=target to commit
    }
    private var closing=false
    private fun dismiss(){
        val panel=deck.findViewWithTag<View>(card) ?: return
        val task=if(rootEnabled) tasks.getOrNull(card) else null
        if(task!=null && grouped && order.members(task.key).size>1){
            val group=order.members(task.key);offset(0f,false)
            panels.dockAction("Dismiss all ${group.size} tasks? Unsaved work may be lost.","Dismiss group"){closeGroup(group)}
            return
        }
        val from=panel.translationY;val last=card==cardCount-1
        entering=false
        if(rootEnabled)root.cancel()
        // Interpolate each survivor's own position, not a second copy of the deck.
        glide(0f,1f,{t->
            panel.translationY=from-(stage.height+from)*t
            panel.alpha=1f-t*t
            for(j in 0 until deck.childCount){
                val v=deck.getChildAt(j);if(v===panel)continue
                val relative=(v.tag as Int)-card
                val delta=if(last)1 else if(relative>0)-1 else 0
                val p=cardPose(relative+delta*t,stage.width,stage.height,stride(false),stacked)
                v.translationX=p.x;v.translationY=p.y;v.rotation=p.rotation
                v.scaleX=p.scale;v.scaleY=p.scale;v.alpha=p.alpha
                if(p.alpha>0f)v.visibility=View.VISIBLE
            }
        }) {
            closing=false
            if(task==null){
                if(card in recents.indices){recents.removeAt(card);saveRecent()}
                renderCards()
            }
        }
        closing=motion!=null
        if(task!=null)actOnTask(task.key,true)
    }
    private var lastTap=-1000L
    private var lastX=0f
    private var lastY=0f
    private var emptyStart=false
    private fun hit(view:View,x:Float,y:Float):Boolean {
        if(!view.isShown || view.alpha<=.01f) return false
        val inverse=android.graphics.Matrix()
        if(!view.matrix.invert(inverse)) return false
        val pt=floatArrayOf(x-view.left,y-view.top);inverse.mapPoints(pt)
        return pt[0] in 0f..view.width.toFloat() && pt[1] in 0f..view.height.toFloat()
    }
    private var fromDock=false
    private var x0=0f
    private var y0=0f
    private var tracking=false
    private var onCard=false
    private var drag=Drag.WAIT
    private var velocity:VelocityTracker?=null
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if(opening!=null || closing)return true
        if(shadeGesture(event))return true
        if(dockDrag.active){
            if(event.actionMasked==MotionEvent.ACTION_DOWN) dockDrag.cancel()
            else {
                if(event.actionMasked!=MotionEvent.ACTION_MOVE || event.pointerCount>1){
                    val cancel=MotionEvent.obtain(event);cancel.action=MotionEvent.ACTION_CANCEL
                    super.dispatchTouchEvent(cancel);cancel.recycle()
                }
                dockDrag.handle(event);return true
            }
        }
        if(pendingTask)return true
        if(panels.visible) return super.dispatchTouchEvent(event)
        val x=event.rawX; val y=event.rawY
        if(event.actionMasked==MotionEvent.ACTION_DOWN) {
            val pos=IntArray(2); stage.getLocationOnScreen(pos)
            val dockPos=IntArray(2); dock.getLocationOnScreen(dockPos)
            fromDock=dock.isShown && y>=dockPos[1] && y<dockPos[1]+dock.height
            tracking=fromDock || (y>=pos[1]+(if(drawer)shelfHeight else 0) && y<pos[1]+stage.height)
            val dragBefore=drag
            drag=Drag.WAIT; x0=x; y0=y
            if(tracking){
                entering=false
                val unfinished=turn
                if(motion!=null && unfinished!=null && !pendingTask){
                    // Count this page now so quick swipes keep advancing, and
                    // carry the rest of its movement into the new touch.
                    val rest=shift-unfinished.first
                    stopMotion();unfinished.second();offset(rest,drawer);x0-=rest
                }else if(motion!=null && dragBefore==Drag.PAGE && !pendingTask){
                    stopMotion();x0-=shift
                }else motion?.end()
                val panel=deck.findViewWithTag<View>(card)
                val sx=x-pos[0]; val sy=y-pos[1]
                onCard=!gridHome && !fromDock && !pendingTask && !drawer && panel!=null && hit(panel,sx,sy)
                emptyStart=!gridHome && !drawer && !fromDock && !hit(quickSearch,sx,sy) && (0 until deck.childCount).none {hit(deck.getChildAt(it),sx,sy)}
                if(!emptyStart) lastTap=-1000L
                velocity?.recycle(); velocity=VelocityTracker.obtain()
            }
        }
        if(!tracking) return super.dispatchTouchEvent(event)
        velocity?.addMovement(event)
        val dx=x-x0; val dy=y-y0
        if(event.actionMasked==MotionEvent.ACTION_MOVE){
            if(drag==Drag.WAIT && max(abs(dx),abs(dy))>ViewConfiguration.get(this).scaledTouchSlop){
                // The continuous list scrolls itself; only a pull down from its top closes it.
                if(drawer && continuous && !fromDock && !(dy>abs(dx) && pages.getChildAt(0)?.canScrollVertically(-1)!=true)){
                    tracking=false;velocity?.recycle();velocity=null
                    return super.dispatchTouchEvent(event)
                }
                val cancel=MotionEvent.obtain(event); cancel.action=MotionEvent.ACTION_CANCEL; super.dispatchTouchEvent(cancel); cancel.recycle()
                lastTap=-1000L
                drag=if(onCard && dy>abs(dx) && enabled(Shortcut.EXPAND)) Drag.EXPAND else dragFor(fromDock,onCard,dx,dy)
                if(drag==Drag.TRAY && !drawer){ page=0; renderPages() }
            }
            when(drag){
                Drag.PAGE -> {
                    val edge=if(drawer) (dx>0 && page==0)||(dx<0 && page==maxPage) else if(gridHome) (dx>0 && grid.page==0)||(dx<0 && grid.page==grid.lastPage) else (dx>0 && card==0)||(dx<0 && card>=cardCount-1)
                    val limit=stride(drawer).toFloat()
                    offset(if(edge) dx*.2f else dx.coerceIn(-limit,limit),drawer)
                }
                Drag.EXPAND -> expand(dy/(stage.height*.40f).coerceAtLeast(1f))
                Drag.CARD -> deck.findViewWithTag<View>(card)?.apply { translationY=(if(stacked) stage.height*.045f else 0f)+min(0f,dy);rotation=(if(stacked)4f else 0f)+dx*.02f }
                Drag.TRAY -> reveal(((if(drawer) 1f else 0f)-dy/stage.height.coerceAtLeast(1)).coerceIn(0f,1f))
                else -> Unit
            }
        }
        if(event.actionMasked==MotionEvent.ACTION_UP || event.actionMasked==MotionEvent.ACTION_CANCEL){
            tracking=false
            val released=event.actionMasked==MotionEvent.ACTION_UP
            velocity?.computeCurrentVelocity(1000)
            val vx=velocity?.xVelocity?:0f; val vy=velocity?.yVelocity?:0f
            velocity?.recycle(); velocity=null
            if(released && drag==Drag.WAIT && emptyStart && event.eventTime-event.downTime<ViewConfiguration.getLongPressTimeout()){
                val near=hypot(x-lastX,y-lastY)<ViewConfiguration.get(this).scaledDoubleTapSlop
                if(enabled(Shortcut.OVERVIEW) && near && event.eventTime-lastTap<=ViewConfiguration.getDoubleTapTimeout()) {
                    lastTap=-1000L; super.dispatchTouchEvent(event); overview(); return true
                }
                lastTap=event.eventTime;lastX=x;lastY=y
            }
            when(drag){
                Drag.PAGE -> move(if(!released)0 else if(abs(vx)>dp(420)) -vx.sign.toInt() else if(abs(dx)>stride(drawer)*.2f) -dx.sign.toInt() else 0)
                Drag.EXPAND -> if(released && (expansion>.42f || vy>dp(450)))openCard() else glide(expansion,0f,::expand)
                Drag.CARD -> {
                    val panel=deck.findViewWithTag<View>(card) ?: return true
                    if(released && (dy< -dp(42) || vy< -dp(450))) dismiss()
                    else glide(panel.translationY,if(stacked) stage.height*.045f else 0f,{ panel.translationY=it }) {offset(0f,false)}
                }
                Drag.TRAY -> {
                    val change=released && (if(drawer) dy>dp(40)||vy>dp(450) else dy< -dp(40)||vy< -dp(450))
                    if(change && search.visibility==View.VISIBLE) show(false) else settleTray(if(change) !drawer else drawer)
                }
                else -> Unit
            }
        }
        if(drag==Drag.WAIT) {
            super.dispatchTouchEvent(event)
            if(!tracking && shift!=0f && motion==null && !panels.visible)move(0)
        }
        return true
    }
}
