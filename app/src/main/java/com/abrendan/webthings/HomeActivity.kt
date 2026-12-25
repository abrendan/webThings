package com.abrendan.webthings

import android.app.Activity
import android.app.AlertDialog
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
    private val prefs by lazy { getSharedPreferences("home", MODE_PRIVATE) }
    private val loader = Executors.newSingleThreadExecutor()
    private val recents by lazy { prefs.getString("recent", "").orEmpty().split('|').filter(String::isNotEmpty).toMutableList() }
    private val density get() = resources.displayMetrics.density
    private fun dp(n: Int) = (density * n).roundToInt()
    private val match = ViewGroup.LayoutParams.MATCH_PARENT
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    private lateinit var wall: ImageView
    private lateinit var stage: FrameLayout
    private lateinit var deck: FrameLayout
    private lateinit var tray: FrameLayout
    private lateinit var pages: FrameLayout
    private lateinit var menu: TextView
    private lateinit var dock: LinearLayout
    private lateinit var counter: TextView
    private lateinit var search: EditText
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
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val shell = row().apply { orientation = LinearLayout.VERTICAL }
        root.addView(shell,match,match)
        root.setOnApplyWindowInsetsListener { _, i ->
            val cut=if(android.os.Build.VERSION.SDK_INT>=28) i.displayCutout else null
            val bottom=if(android.os.Build.VERSION.SDK_INT>=30) i.getInsets(WindowInsets.Type.navigationBars() or WindowInsets.Type.ime()).bottom else i.systemWindowInsetBottom
            shell.setPadding(max(i.systemWindowInsetLeft,cut?.safeInsetLeft?:0),cut?.safeInsetTop?:0,
                max(i.systemWindowInsetRight,cut?.safeInsetRight?:0),bottom); i
        }
        val bar = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        menu = label("webThings",14f).apply { setPadding(dp(9),0,dp(9),0); tap { options() } }
        bar.addView(menu,FrameLayout.LayoutParams(wrap,match,Gravity.START))
        val clock = TextClock(this).apply { gravity = Gravity.CENTER; textSize=15f; typeface=Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE); format12Hour="h:mm"; format24Hour="HH:mm" }
        bar.addView(clock, FrameLayout.LayoutParams(wrap,match,Gravity.CENTER))
        bar.addView(StatusStrip(this).apply { tap { options() } },FrameLayout.LayoutParams(dp(56),match,Gravity.END))
        shell.addView(bar,match,dp(28))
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
        body.addView(search,match,dp(42))
        stage = FrameLayout(this).apply { addOnLayoutChangeListener { _,l,t,r,b,ol,ot,or,ob -> if (r-l!=or-ol || b-t!=ob-ot) render() } }
        body.addView(stage,LinearLayout.LayoutParams(match,0,1f))
        deck=FrameLayout(this); stage.addView(deck,match,match)
        tray=FrameLayout(this).apply {
            visibility=View.GONE; isClickable=true
            background=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(0xcaa6caed.toInt(),0xcf49678d.toInt(),0xda1c314d.toInt()))
        }
        stage.addView(tray,match,match)
        pages=FrameLayout(this); tray.addView(pages,FrameLayout.LayoutParams(match,match).apply { bottomMargin=dp(20) })
        counter = label("",11f).apply { setPadding(0,0,dp(14),0); tap { move(if(page==maxPage) -page else 1) } }
        tray.addView(counter,FrameLayout.LayoutParams(wrap,dp(22),Gravity.BOTTOM or Gravity.END))
        dock = row().apply {
            background=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(0x99141b22.toInt(),0x88313a43.toInt(),0xb0151b22.toInt()))
        }
        body.addView(dock,match,dp(dockSize()+10))
        setContentView(root)
        if(android.os.Build.VERSION.SDK_INT>=30) {
            window.insetsController?.apply {
                hide(WindowInsets.Type.statusBars())
                systemBarsBehavior=WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        if (android.os.Build.VERSION.SDK_INT >= 33) onBackInvokedDispatcher.registerOnBackInvokedCallback(0) { back() }
        drawDock()
    }
    private fun wallpaper() { wall.setImageResource(if(prefs.getBoolean("flowers",false)) R.drawable.bloom else R.drawable.stones) }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); card=0; show(false) }
    private val root by lazy { RootCards(applicationInfo.sourceDir) }
    private var rootEnabled=false
    private var checking=false
    private var pendingTask=false
    private var tasks=listOf<RootCard>()
    private val cardCount get()=if(rootEnabled) tasks.size else recents.size
    private val locked get()=(getSystemService(KEYGUARD_SERVICE) as android.app.KeyguardManager).isDeviceLocked
    private var foreground=false

    override fun onResume() {
        super.onResume(); foreground=true
        refresh()
        if(!checking && !pendingTask && prefs.getBoolean("root",false)) readTasks()
    }
    override fun onStop() {
        foreground=false
        if(rootEnabled && !pendingTask && !checking) root.cancel()
        tasks=emptyList()
        if(rootEnabled) { stopMotion(); deck.removeAllViews() }
        super.onStop()
    }
    private fun normalMode(message:String){
        root.cancel(); rootEnabled=false; checking=false; pendingTask=false
        prefs.edit().putBoolean("root",false).apply()
        tasks=emptyList(); card=0; render()
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        toast(message)
    }
    private fun rootMenu(){
        if(rootEnabled || checking) { normalMode("Root mode off"); return }
        if(android.os.Build.VERSION.SDK_INT<31){ toast("Root mode requires Android 12 or newer"); return }
        AlertDialog.Builder(this).setTitle("Enable Root mode?")
            .setMessage("Only for already-rooted devices. Grant webThings superuser access to show this profile’s Android Recents tasks and available previews. Previews stay in memory. Swiping a card up removes the Android task and may discard unsaved work. This does not force-stop background services. Turn it off here at any time.")
            .setNegativeButton("Cancel",null).setPositiveButton("Request root"){_,_->
                show(false); card=0; checking=true; toast("Requesting root access…"); readTasks()
            }.show()
    }
    private fun readTasks(){
        if(locked){ checking=false; return }
        root.execute("list",fail={normalMode("Root unavailable or denied. Using normal cards.")}) { result ->
            val enabling=checking
            checking=false
            if(!foreground || locked) return@execute
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            if(!rootEnabled){
                rootEnabled=true; prefs.edit().putBoolean("root",true).apply()
                if(enabling) toast(if(result.isEmpty()) "Root mode on · No recent tasks" else "Root mode on")
            }
            val changed=tasks.map {it.key}!=result.map {it.key}
            tasks=result
            if(changed || enabling || deck.childCount==0) {
                if(tracking) { tracking=false; velocity?.recycle(); velocity=null }
                render()
            } else for(i in tasks.indices){
                val view=deck.findViewWithTag<View>(i) as? LinearLayout ?: continue
                val image=view.findViewWithTag<ImageView>("preview") ?: continue
                tasks[i].image?.let { image.setImageBitmap(it); image.scaleType=ImageView.ScaleType.CENTER_CROP }
            }
        }
    }
    private fun actOnTask(key:TaskKey,close:Boolean){
        if(pendingTask || locked || !rootEnabled || tasks.none {it.key==key}) {render(); return}
        pendingTask=true
        root.execute(if(close) "close" else "resume",key,fail={
            pendingTask=false; toast(if(close) "Android couldn’t remove this task" else "Couldn’t resume this task")
            render(); if(foreground) readTasks()
        }) {
            pendingTask=false
            if(close) {
                tasks=tasks.filterNot {it.key==key}; renderCards()
                if(tasks.isNotEmpty()) {offset(stride(false)*.35f,false); move(0)}
                if(foreground) readTasks()
            }
        }
    }
    override fun onDestroy() { root.shutdown(); loader.shutdownNow(); super.onDestroy() }
    private fun refresh() {
        val serial = ++generation
        loader.execute {
            val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val entries = packageManager.queryIntentActivities(query,0).filter { it.activityInfo.packageName != packageName }.map {
                Entry(ComponentName(it.activityInfo.packageName,it.activityInfo.name).flattenToString(),it.loadLabel(packageManager).toString(),it)
            }.distinctBy { it.id }.sortedBy { it.label.lowercase() }
            runOnUiThread {
                if (isDestroyed || generation!=serial) return@runOnUiThread
                apps=entries; loaded=true; recents.retainAll(entries.map { it.id }.toSet()); drawDock(); render()
            }
        }
    }
    private fun options() {
        AlertDialog.Builder(this).setTitle("webThings by abrendan").setItems(arrayOf("All apps", "Recent cards", "Change wallpaper", "Default home app", "Android settings", "Icon style", "Find apps", if(checking) "Cancel root request" else if(rootEnabled) "Root mode · On" else "Root mode · Off", "Gestures")) { _,i ->
            when(i) {
                0 -> show(true)
                1 -> show(false)
                2 -> { prefs.edit().putBoolean("flowers",!prefs.getBoolean("flowers",false)).apply(); wallpaper() }
                3 -> open(Intent(Settings.ACTION_HOME_SETTINGS))
                4 -> open(Intent(Settings.ACTION_SETTINGS))
                5 -> chooseIcons()
                6 -> toggleSearch()
                7 -> rootMenu()
                else -> AlertDialog.Builder(this).setTitle("Using webThings").setMessage("Select Find apps in this menu to search. Swipe up on the dock or wallpaper for apps. Swipe sideways for pages or recent cards. Tap a card to reopen its app, or flick it up to remove a shortcut (normal) or close its Android task (Root). Hold an app to pin it. Hold a dock icon to reset it.").setPositiveButton("OK",null).show()
            }
        }.show()
    }
    private fun toggleSearch() {
        if(search.visibility==View.VISIBLE) { show(true); return }
        show(true); dock.visibility=View.GONE; search.visibility=View.VISIBLE; search.requestFocus()
        search.post { getSystemService(InputMethodManager::class.java).showSoftInput(search,0) }
    }
    private fun show(all: Boolean) {
        stopMotion()
        val changing=drawer!=all
        drawer=all; page=0
        if(search.visibility==View.VISIBLE) {
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(search.windowToken,0)
            dock.visibility=View.VISIBLE; search.visibility=View.GONE; search.text.clear()
        }
        menu.text=if(all) "Launcher ▾" else "webThings"
        menu.background=if(all) glass(0xff343a44,0xff0b0c10,11) else null
        if(!changing || stage.height==0) { render(); return }
        if(all) { renderPages(); reveal(0f) } else renderCards()
        settleTray(all)
    }
    private fun back() { if(drawer) show(search.visibility==View.VISIBLE) else { card=0; render() } }
    @Deprecated("Legacy Android back") override fun onBackPressed() = back()
    private fun open(intent: Intent): Boolean = try { startActivity(intent); true } catch (_: ActivityNotFoundException) {
        toast("No compatible app installed"); false
    } catch (_: SecurityException) { toast("Android blocked this action"); false }
    private fun toast(message: String) = Toast.makeText(this,message,Toast.LENGTH_SHORT).show()
    private fun saveRecent() { prefs.edit().putString("recent",recents.joinToString("|")).apply() }
    private fun launch(app: Entry) {
        val component = ComponentName.unflattenFromString(app.id) ?: return
        if(open(Intent.makeMainActivity(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))) {
            recents.remove(app.id); recents.add(0,app.id); if(recents.size>16) recents.removeAt(16)
            card=0; saveRecent(); show(false)
        } else refresh()
    }
    private fun pin(app: Entry) {
        AlertDialog.Builder(this).setTitle(app.label).setItems(arrayOf("Dock · left", "Dock · second", "Dock · third", "Dock · fourth", "App info")) { _,i ->
            if(i==4) open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:${app.info.activityInfo.packageName}")))
            else { prefs.edit().putString("slot$i",app.id).apply(); drawDock() }
        }.show()
    }
    private val glassworks = Glassworks()
    private val themed get() = prefs.getBoolean("glassworks",true)

    private fun chooseIcons() {
        AlertDialog.Builder(this).setTitle("Icon style")
            .setSingleChoiceItems(arrayOf("Glassworks · webThings", "Default app icons"), if(themed) 0 else 1) { dialog, index ->
                prefs.edit().putBoolean("glassworks",index==0).apply()
                dialog.dismiss()
                drawDock()
                render()
            }.setNegativeButton("Cancel",null).show()
    }

    private fun ImageView.bindIcon(entry:Entry, size:Int, slot:Int?=null) {
        val motif=Motif.select(themed,entry.info.activityInfo.packageName,entry.label,slot)
        if(motif==null) setImageDrawable(entry.info.loadIcon(packageManager))
        else setImageBitmap(glassworks.draw(motif,size.coerceIn(1,512),entry.id) { entry.info.loadIcon(packageManager) })
    }

    private fun dockSize()=resources.configuration.run { dockIconDp(screenWidthDp,screenHeightDp) }
    private fun drawDock() {
        dock.removeAllViews()
        for(i in 0..4) {
            val frame = FrameLayout(this)
            val image = ImageView(this).apply { scaleType=ImageView.ScaleType.FIT_CENTER }
            val side=dp(dockSize()).coerceAtMost(dp(resources.configuration.screenWidthDp/5-4))
            frame.addView(image,FrameLayout.LayoutParams(side,side,Gravity.CENTER))
            if(i==4) {
                image.setImageBitmap(dockArt(4,side))
                frame.contentDescription="Toggle launcher"; frame.tap { show(!drawer) }
            } else {
                val pinned = apps.find { it.id==prefs.getString("slot$i",null) }
                val resolved = defaults[i].resolveActivity(packageManager)
                val target = pinned ?: apps.find { it.id==resolved?.flattenToString() }
                    ?: apps.find { it.info.activityInfo.packageName==resolved?.packageName }
                frame.contentDescription=target?.label ?: labels[i]
                if(target!=null) image.bindIcon(target,side,if(pinned==null) i else null)
                else if(themed) image.setImageBitmap(dockArt(i,side))
                else image.setImageDrawable(defaults[i].resolveActivityInfo(packageManager,0)?.loadIcon(packageManager)
                    ?: packageManager.defaultActivityIcon)
                frame.tap { if(target!=null && (pinned!=null || target.id==resolved?.flattenToString())) launch(target) else open(defaults[i]) }
                frame.setOnLongClickListener {
                    AlertDialog.Builder(this).setTitle("Restore ${labels[i]}?").setPositiveButton("Restore") { _,_ -> prefs.edit().remove("slot$i").apply(); drawDock() }.setNegativeButton("Cancel",null).show(); true
                }
            }
            dock.addView(frame,LinearLayout.LayoutParams(0,match,1f))
        }
    }
    private fun filtered() = apps.filter { it.label.contains(search.text.toString().trim(),ignoreCase=true) }
    private fun render() {
        if(stage.width<=0 || stage.height<=0) return
        stopMotion()
        renderCards()
        prepared=false
        if(drawer) renderPages()
        else stage.post { if(!prepared && !drawer && !tracking && !isDestroyed && stage.height>0) renderPages() }
        reveal(if(drawer) 1f else 0f)
    }
    private fun renderPages() {
            if(prepared && page==0 && pages.tag==0) { offset(0f,true); return }
            prepared=true
            pages.removeAllViews()
            val sizing=Layout(stage.width,max(1,stage.height-dp(20)),density)
            val results=filtered()
            maxPage=max(0,(results.size-1)/sizing.capacity); page=page.coerceIn(0,maxPage)
            pages.tag=page
            counter.text=if(maxPage<8) (0..maxPage).joinToString("  ") { if(it==page) "●" else "○" } else "${page+1} / ${maxPage+1}"
            if(results.isEmpty()) {
                pages.addView(label(if(loaded) "No matching apps" else "Loading apps…"),match,match); return
            }
            for(index in max(0,page-1)..min(maxPage,page+1)) {
            val grid=GridLayout(this).apply { columnCount=sizing.columns; rowCount=sizing.rows }
            results.drop(index*sizing.capacity).take(sizing.capacity).forEach { app ->
                val tile=row().apply {
                    orientation=LinearLayout.VERTICAL
                    addView(ImageView(this@HomeActivity).apply { bindIcon(app,sizing.iconSize) },sizing.iconSize,sizing.iconSize)
                    addView(label(app.label,13f).apply { setPadding(dp(4),dp(3),dp(4),0) },match,wrap)
                    tap { launch(app) }; setOnLongClickListener { pin(app); true }
                }
                grid.addView(tile,GridLayout.LayoutParams().apply { width=sizing.cellWidth; height=sizing.cellHeight })
            }
            grid.tag=index
            pages.addView(grid,match,match)
            }
            offset(0f,true)
    }
    private fun renderCards() {
            deck.removeAllViews()
            val sizing=Layout(stage.width,stage.height,density)
            val history=recents.mapNotNull { id -> apps.find { it.id==id } }
            val last=if(rootEnabled) tasks.lastIndex else history.lastIndex
            card=card.coerceIn(0,max(0,last))
            for(i in max(0,card-2)..min(last,card+2)) {
                if(rootEnabled){
                    val task=tasks[i]
                    val entry=apps.find {it.info.activityInfo.packageName==task.key.pkg}
                    val title=entry?.label ?: task.key.pkg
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
                        tap { if(i==card) actOnTask(task.key,false) else move(i-card) }
                    }
                    deck.addView(panel,FrameLayout.LayoutParams(sizing.cardWidth,sizing.cardHeight,Gravity.CENTER))
                    continue
                }
                val app=history[i]
                val panel=row().apply {
                    orientation=LinearLayout.VERTICAL; background=glass(0xf6f6f8fa,0xebc5cdd4,14); elevation=dp(7).toFloat(); clipToOutline=true
                    val accent=when(i%3) { 0 -> 0xff316d28; 1 -> 0xff225773; else -> 0xff68507b }
                    addView(label(app.label,16f).apply { background=glass(accent,0xff18252d,0); setPadding(dp(6),0,dp(6),0) },match,dp(38))
                    val icon=ImageView(this@HomeActivity).apply { bindIcon(app,dp(100)); scaleType=ImageView.ScaleType.FIT_CENTER; val p=dp(10);setPadding(p,p,p,p) }
                    addView(icon,LinearLayout.LayoutParams(min(dp(120),sizing.cardWidth),0,1f))
                    addView(label("Tap to reopen",13f).apply { setBackgroundColor(0xff283337.toInt()) },match,dp(32))
                    tag=i
                    tap { if(i==card) launch(app) else move(i-card) }
                    setOnLongClickListener { if(i==card) dismiss() else move(i-card); true }
                }
                deck.addView(panel,FrameLayout.LayoutParams(sizing.cardWidth,sizing.cardHeight,Gravity.CENTER))
            }
            offset(0f,false)
    }

    private var motion:android.animation.ValueAnimator?=null
    private fun stopMotion() {
        motion?.apply { removeAllListeners(); cancel() }; motion=null
    }
    private fun glide(from:Float,to:Float,frame:(Float)->Unit,done:()->Unit={}) {
        stopMotion()
        motion=android.animation.ValueAnimator.ofFloat(from,to).apply {
            duration=240L
            interpolator=android.view.animation.PathInterpolator(.18f,.76f,.25f,1f)
            addUpdateListener { frame(it.animatedValue as Float) }
            addListener(object:android.animation.AnimatorListenerAdapter(){
                override fun onAnimationEnd(animation:android.animation.Animator){ motion=null; done() }
            }); start()
        }
    }
    private var progress=0f
    private fun reveal(value:Float){
        progress=value
        tray.visibility=if(value==0f) View.GONE else View.VISIBLE
        tray.translationY=(1-value)*stage.height
        deck.scaleX=1-.085f*value; deck.scaleY=deck.scaleX; deck.alpha=1-.65f*value
    }
    private fun settleTray(open:Boolean){
        drawer=open
        menu.text=if(open) "Launcher ▾" else "webThings"
        menu.background=if(open) glass(0xff343a44,0xff0b0c10,11) else null
        glide(progress,if(open) 1f else 0f,::reveal)
    }
    private fun stride(grid:Boolean)=if(grid) stage.width else Layout(stage.width,stage.height,density).cardWidth+dp(12)
    private var shift=0f
    private fun offset(distance:Float,grid:Boolean){
        if(grid==drawer) shift=distance
        val parent=if(grid) pages else deck
        val gap=stride(grid).coerceAtLeast(1)
        val current=if(grid) page else card
        for(j in 0 until parent.childCount){
            val view=parent.getChildAt(j)
            val index=view.tag as? Int ?: continue
            view.translationX=(index-current)*gap+distance
            if(!grid){
                val depth=min(1f,abs(view.translationX)/gap)
                view.scaleY=1f-.08f*depth; view.alpha=1f-.13f*depth
            }
        }
    }
    private fun move(delta:Int){
        val grid=drawer
        val current=if(grid) page else card
        val next=(current+delta).coerceIn(0,if(grid) maxPage else max(0,cardCount-1))
        if(abs(next-current)>1){ page=next; renderPages(); return }
        glide(shift,((current-next)*stride(grid)).toFloat(),{offset(it,grid)}) {
            if(grid){ page=next; renderPages() } else { card=next; renderCards() }
        }
    }
    private fun dismiss(){
        val panel=deck.findViewWithTag<View>(card) ?: return
        val task=if(rootEnabled) tasks.getOrNull(card) else null
        glide(panel.translationY,-stage.height.toFloat(),{panel.translationY=it}) {
            if(task!=null) { actOnTask(task.key,true); return@glide }
            if(card in recents.indices){ recents.removeAt(card); saveRecent() }
            renderCards()
            if(recents.isNotEmpty()) { offset(stride(false)*.45f,false); move(0) }
        }
    }
    private var fromDock=false
    private var x0=0f
    private var y0=0f
    private var tracking=false
    private var onCard=false
    private var drag=Drag.WAIT
    private var velocity:VelocityTracker?=null
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val x=event.rawX; val y=event.rawY
        if(event.actionMasked==MotionEvent.ACTION_DOWN) {
            val pos=IntArray(2); stage.getLocationOnScreen(pos)
            val dockPos=IntArray(2); dock.getLocationOnScreen(dockPos)
            fromDock=dock.isShown && y>=dockPos[1] && y<dockPos[1]+dock.height
            tracking=fromDock || (y>=pos[1] && y<pos[1]+stage.height)
            drag=Drag.WAIT; x0=x; y0=y
            if(tracking){
                motion?.end()
                val panel=deck.findViewWithTag<View>(card)
                onCard=!fromDock && !pendingTask && !drawer && panel!=null && abs(x-pos[0]-stage.width/2)<panel.width/2 && abs(y-pos[1]-stage.height/2)<panel.height/2
                velocity?.recycle(); velocity=VelocityTracker.obtain()
            }
        }
        if(!tracking) return super.dispatchTouchEvent(event)
        velocity?.addMovement(event)
        val dx=x-x0; val dy=y-y0
        if(event.actionMasked==MotionEvent.ACTION_MOVE){
            if(drag==Drag.WAIT && max(abs(dx),abs(dy))>ViewConfiguration.get(this).scaledTouchSlop){
                val cancel=MotionEvent.obtain(event); cancel.action=MotionEvent.ACTION_CANCEL; super.dispatchTouchEvent(cancel); cancel.recycle()
                drag=dragFor(fromDock,onCard,dx,dy)
                if(drag==Drag.TRAY && !drawer){ page=0; renderPages() }
            }
            when(drag){
                Drag.PAGE -> {
                    val edge=if(drawer) (dx>0 && page==0)||(dx<0 && page==maxPage) else (dx>0 && card==0)||(dx<0 && card>=cardCount-1)
                    val limit=stride(drawer).toFloat()
                    offset(if(edge) dx*.2f else dx.coerceIn(-limit,limit),drawer)
                }
                Drag.CARD -> deck.findViewWithTag<View>(card)?.translationY=min(0f,dy)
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
            when(drag){
                Drag.PAGE -> move(if(released && (abs(dx)>stride(drawer)*.2f || abs(vx)>dp(420))) -dx.sign.toInt() else 0)
                Drag.CARD -> {
                    val panel=deck.findViewWithTag<View>(card) ?: return true
                    if(released && (dy< -dp(42) || vy< -dp(450))) dismiss()
                    else glide(panel.translationY,0f,{ panel.translationY=it })
                }
                Drag.TRAY -> {
                    val change=released && (if(drawer) dy>dp(40)||vy>dp(450) else dy< -dp(40)||vy< -dp(450))
                    if(change && search.visibility==View.VISIBLE) show(false) else settleTray(if(change) !drawer else drawer)
                }
                else -> Unit
            }
        }
        if(drag==Drag.WAIT) super.dispatchTouchEvent(event)
        return true
    }
}
