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
        val root = FrameLayout(this)
        wall = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        wallpaper(); root.addView(wall,match,match)
        val shell = row().apply { orientation = LinearLayout.VERTICAL }
        root.addView(shell,match,match)
        root.setOnApplyWindowInsetsListener { _, i ->
            shell.setPadding(i.systemWindowInsetLeft,i.systemWindowInsetTop,i.systemWindowInsetRight,i.systemWindowInsetBottom); i
        }
        val bar = FrameLayout(this).apply { setBackgroundColor(0xef080a0d.toInt()) }
        menu = label("webThings ▾").apply { setPadding(dp(10),0,dp(10),0); background = glass(0xff444b53,0xff111317,12); tap { options() } }
        bar.addView(menu,FrameLayout.LayoutParams(wrap,match,Gravity.START))
        val clock = TextClock(this).apply { gravity = Gravity.CENTER; textSize=15f; typeface=Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE); format12Hour="h:mm"; format24Hour="HH:mm" }
        bar.addView(clock, FrameLayout.LayoutParams(wrap,match,Gravity.CENTER))
        val find = ImageView(this).apply { setImageResource(android.R.drawable.ic_menu_search); contentDescription="Find apps"; setPadding(dp(6),dp(6),dp(6),dp(6)); tap { toggleSearch() } }
        bar.addView(find,FrameLayout.LayoutParams(dp(48),match,Gravity.END))
        shell.addView(bar,match,dp(36))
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
        shell.addView(search,match,dp(42))
        stage = FrameLayout(this).apply { addOnLayoutChangeListener { _,l,t,r,b,ol,ot,or,ob -> if (r-l!=or-ol || b-t!=ob-ot) render() } }
        shell.addView(stage,LinearLayout.LayoutParams(match,0,1f))
        counter = label("by abrendan",12f).apply { tap { if(drawer) move(if(page==maxPage) -page else 1) else options() } }
        shell.addView(counter,match,dp(24))
        dock = row().apply { background=glass(0x9944505a,0xe408101a,16) }
        shell.addView(dock,match,dp(if(resources.configuration.screenHeightDp<420) 56 else 72))
        setContentView(root)
        if (android.os.Build.VERSION.SDK_INT >= 33) onBackInvokedDispatcher.registerOnBackInvokedCallback(0) { back() }
        drawDock()
    }
    private fun wallpaper() { wall.setImageResource(if(prefs.getBoolean("flowers",false)) R.drawable.bloom else R.drawable.stones) }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); card=0; show(false) }
    override fun onResume() { super.onResume(); refresh() }
    override fun onDestroy() { loader.shutdownNow(); super.onDestroy() }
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
        AlertDialog.Builder(this).setTitle("webThings by abrendan").setItems(arrayOf("All apps", "Recent cards", "Change wallpaper", "Default home app", "Android settings", "Icon style", "Gestures")) { _,i ->
            when(i) {
                0 -> show(true)
                1 -> show(false)
                2 -> { prefs.edit().putBoolean("flowers",!prefs.getBoolean("flowers",false)).apply(); wallpaper() }
                3 -> open(Intent(Settings.ACTION_HOME_SETTINGS))
                4 -> open(Intent(Settings.ACTION_SETTINGS))
                5 -> chooseIcons()
                else -> AlertDialog.Builder(this).setTitle("Using webThings").setMessage("Swipe up on the wallpaper for apps. Swipe sideways for pages or recent cards. Tap a card to reopen its app, or flick it up to remove the shortcut. Hold an app to pin it. Hold a dock icon to reset it.").setPositiveButton("OK",null).show()
            }
        }.show()
    }
    private fun toggleSearch() {
        if(search.visibility==View.VISIBLE) { show(true); return }
        show(true); dock.visibility=View.GONE; search.visibility=View.VISIBLE; search.requestFocus()
        search.post { getSystemService(InputMethodManager::class.java).showSoftInput(search,0) }
    }
    private fun show(all: Boolean) {
        drawer=all; page=0
        if(search.visibility==View.VISIBLE) {
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(search.windowToken,0)
            dock.visibility=View.VISIBLE; search.visibility=View.GONE; search.text.clear()
        }
        menu.text=if(all) "Launcher ▾" else "webThings ▾"
        render(); stage.alpha=.25f; stage.animate().alpha(1f).setDuration(180).start()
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

    private fun drawDock() {
        dock.removeAllViews()
        for(i in 0..4) {
            val frame = FrameLayout(this)
            val image = ImageView(this).apply { scaleType=ImageView.ScaleType.FIT_CENTER }
            val side=dp(if(resources.configuration.screenHeightDp<420) 43 else 52).coerceAtMost(dp(resources.configuration.screenWidthDp/5-4))
            frame.addView(image,FrameLayout.LayoutParams(side,side,Gravity.CENTER))
            if(i==4) {
                image.setImageResource(R.drawable.launcher); image.background=glass(0xff111111,0xff000000,40); image.clipToOutline=true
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
        stage.removeAllViews()
        val sizing=Layout(stage.width,stage.height,density)
        stage.background=if(drawer) glass(0xc76893ba,0xe3142339,21) else null
        if(drawer) {
            val results=filtered()
            maxPage=max(0,(results.size-1)/sizing.capacity); page=page.coerceIn(0,maxPage)
            counter.text=if(maxPage<8) (0..maxPage).joinToString("  ") { if(it==page) "●" else "○" } else "${page+1} / ${maxPage+1}"
            if(results.isEmpty()) {
                stage.addView(label(if(loaded) "No matching apps" else "Loading apps…"),match,match); return
            }
            val grid=GridLayout(this).apply { columnCount=sizing.columns; rowCount=sizing.rows }
            results.drop(page*sizing.capacity).take(sizing.capacity).forEach { app ->
                val tile=row().apply {
                    orientation=LinearLayout.VERTICAL
                    addView(ImageView(this@HomeActivity).apply { bindIcon(app,sizing.iconSize) },sizing.iconSize,sizing.iconSize)
                    addView(label(app.label,13f).apply { setPadding(dp(4),dp(3),dp(4),0) },match,wrap)
                    tap { launch(app) }; setOnLongClickListener { pin(app); true }
                }
                grid.addView(tile,GridLayout.LayoutParams().apply { width=sizing.cellWidth; height=sizing.cellHeight })
            }
            stage.addView(grid,match,match)
        } else {
            counter.text="by abrendan"
            val history=recents.mapNotNull { id -> apps.find { it.id==id } }
            card=card.coerceIn(0,max(0,history.lastIndex))
            for(i in max(0,card-1)..min(history.lastIndex,card+1)) {
                val app=history[i]
                val panel=row().apply {
                    orientation=LinearLayout.VERTICAL; background=glass(0xf6f6f8fa,0xebc5cdd4,14); elevation=dp(7).toFloat(); clipToOutline=true
                    val accent=when(i%3) { 0 -> 0xff316d28; 1 -> 0xff225773; else -> 0xff68507b }
                    addView(label(app.label,16f).apply { background=glass(accent,0xff18252d,0); setPadding(dp(6),0,dp(6),0) },match,dp(38))
                    val icon=ImageView(this@HomeActivity).apply { bindIcon(app,dp(100)); scaleType=ImageView.ScaleType.FIT_CENTER; val p=dp(10);setPadding(p,p,p,p) }
                    addView(icon,LinearLayout.LayoutParams(min(dp(120),sizing.cardWidth),0,1f))
                    addView(label("Tap to reopen",13f).apply { setBackgroundColor(0xff283337.toInt()) },match,dp(32))
                    translationX=((i-card)*(sizing.cardWidth+dp(12))).toFloat()
                    if(i!=card) { scaleY=.92f; alpha=.87f }
                    tap { if(i==card) launch(app) else move(i-card) }
                    setOnLongClickListener { dismiss(); true }
                }
                stage.addView(panel,FrameLayout.LayoutParams(sizing.cardWidth,sizing.cardHeight,Gravity.CENTER))
            }
        }
    }
    private fun dismiss() {
        if(card !in recents.indices) return
        recents.removeAt(card); saveRecent(); render()
    }
    private fun move(delta: Int) {
        val old=if(drawer) page else card
        val next=(old+delta).coerceIn(0,if(drawer) maxPage else max(0,recents.lastIndex))
        if(next==old) return
        if(drawer) page=next else card=next
        render(); stage.translationX=(dp(52)*delta.sign).toFloat(); stage.animate().translationX(0f).setDuration(190).start()
    }
    private var x0=0f
    private var y0=0f
    private var tracking=false
    private var dragging=false
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val x=event.rawX; val y=event.rawY
        if(event.actionMasked==MotionEvent.ACTION_DOWN) {
            val pos=IntArray(2); stage.getLocationOnScreen(pos)
            tracking=y>=pos[1] && y<pos[1]+stage.height; dragging=false; x0=x; y0=y
        }
        if(!tracking) return super.dispatchTouchEvent(event)
        val dx=x-x0; val dy=y-y0
        if(!dragging && event.actionMasked==MotionEvent.ACTION_MOVE && max(abs(dx),abs(dy))>dp(12)) {
            dragging=true
            val cancel=MotionEvent.obtain(event); cancel.action=MotionEvent.ACTION_CANCEL; super.dispatchTouchEvent(cancel); cancel.recycle()
        }
        if(!dragging) { super.dispatchTouchEvent(event); return true }
        if(event.actionMasked==MotionEvent.ACTION_UP) {
            tracking=false
            when {
                abs(dx)>abs(dy) && abs(dx)>dp(32) -> move(if(dx<0) 1 else -1)
                dy>dp(36) -> show(false)
                dy< -dp(36) && !drawer -> {
                    val size=Layout(stage.width,stage.height,density)
                    if(loaded && recents.isNotEmpty() && abs(x0-stage.width/2)<size.cardWidth/2) dismiss() else show(true)
                }
            }
        }
        return true
    }
}
