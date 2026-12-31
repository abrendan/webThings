package com.abrendan.webthings

import android.app.Activity
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.view.*
import android.widget.*
import kotlin.math.roundToInt

internal data class Option(val title:String,val value:String="",val select:()->Unit)
internal data class Tile(val title:String,val image:ImageView,val select:()->Unit)

/** The menu, preferences and overview are native layers inside the rounded display. */
internal class LauncherPanels(private val host:Activity,private val screen:FrameLayout) {
    private val layer=FrameLayout(host).apply { isClickable=true; visibility=View.GONE }
    private val fill=-1
    private val wrap=-2
    val visible get()=layer.visibility==View.VISIBLE
    var overview=false
        private set
    var pageTitle=""
        private set
    private var status:TextView?=null
    fun updateStatus(value:String){ status?.text=value }
    init { screen.addView(layer,fill,fill) }
    private fun dp(n:Int)=(host.resources.displayMetrics.density*n).roundToInt()
    private fun surface(a:Long,b:Long,r:Int=12)=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(a.toInt(),b.toInt())).apply {
        cornerRadius=dp(r).toFloat(); setStroke(1,0x66808080)
    }
    private fun text(value:String,size:Int,light:Boolean=false)=TextView(host).apply {
        text=value; textSize=size.toFloat(); gravity=Gravity.CENTER_VERTICAL
        typeface=Typeface.DEFAULT_BOLD; setTextColor(if(light) Color.WHITE else 0xff28373b.toInt())
        if(light) setShadowLayer(3f,0f,2f,Color.BLACK)
    }
    private fun column()=LinearLayout(host).apply { orientation=LinearLayout.VERTICAL }
    private fun View.action(block:()->Unit){
        isFocusable=true; setOnClickListener { block() }
        foreground=android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x453d9bd7),null,android.graphics.drawable.ColorDrawable(Color.WHITE))
    }
    fun hide(){
        layer.animate().cancel(); layer.visibility=View.GONE; layer.removeAllViews(); status=null; overview=false;pageTitle=""
    }
    private fun begin(shade:Long){
        hide(); layer.visibility=View.VISIBLE; layer.setBackgroundColor(shade.toInt()); layer.setOnClickListener { hide() }
    }
    fun dockAction(prompt:String,caption:String,change:(()->Unit)?=null,confirm:()->Unit){
        begin(0x63000000)
        val sheet=column().apply {
            background=surface(0xff58636b,0xff161b20,16)
            setPadding(dp(12),dp(10),dp(12),dp(12))
            addView(text(prompt,16,true).apply {gravity=Gravity.CENTER; maxLines=2; ellipsize=android.text.TextUtils.TruncateAt.END},fill,wrap)
            if(change!=null)spaced(button("Change icon"){change()})
            spaced(button(caption){hide();confirm()}.apply {background=surface(0xffed6156,0xff94241c,10)})
            spaced(button("Cancel"){hide()})
        }
        val scroll=ScrollView(host).apply {addView(sheet,fill,wrap)}
        layer.addView(scroll,FrameLayout.LayoutParams(minOf(screen.width-dp(16),dp(360)),wrap,Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {bottomMargin=dp(8)})
        scroll.translationY=dp(100).toFloat();scroll.alpha=0f
        scroll.animate().translationY(0f).alpha(1f).setDuration(200).start()
    }
    fun menu(items:List<Option>){
        begin(0x44000000)
        val list=column()
        val scroll=ScrollView(host).apply {
            background=surface(0xff4e565e,0xff111518,14); clipToOutline=true; elevation=dp(12).toFloat()
            addView(list,fill,wrap)
        }
        items.forEachIndexed { index,item ->
            if(index>0) list.addView(View(host).apply { setBackgroundColor(0x44ffffff) },fill,1)
            list.addView(text(item.title,16,true).apply {
                setPadding(dp(18),0,dp(12),0); action { hide(); item.select() }
            },fill,dp(46))
        }
        layer.addView(scroll,FrameLayout.LayoutParams(minOf(dp(226),screen.width-dp(18)),wrap,Gravity.TOP or Gravity.LEFT).apply {leftMargin=dp(7)})
        scroll.translationY=-dp(42).toFloat();scroll.alpha=0f
        scroll.animate().translationY(0f).alpha(1f).setDuration(190).start()
    }
    private fun page(title:String,dark:Boolean):LinearLayout {
        begin(if(dark) 0xa4081016 else 0xffddddda);pageTitle=title
        val body=column()
        val tablet=host.resources.getBoolean(R.bool.tablet_layout)
        if(tablet){
            layer.setBackgroundColor(0x78040e24)
            body.background=surface(if(dark)0xff253447 else 0xfff6f6f4,if(dark)0xff081528 else 0xffddddda,14)
            body.clipToOutline=true;body.isClickable=true;body.elevation=dp(14).toFloat()
            layer.addView(body,FrameLayout.LayoutParams(minOf(dp(560),screen.width-dp(44)),screen.height*9/10,Gravity.CENTER))
        }else layer.addView(body,fill,fill)
        val header=FrameLayout(host).apply { background=surface(0xff646e71,0xff222b30,0) }
        header.addView(text(title,17,true).apply { gravity=Gravity.CENTER },fill,fill)
        header.addView(text("Done",14,true).apply {
            gravity=Gravity.CENTER; background=surface(0xff96c651,0xff36691c,8); action { hide() }
        },FrameLayout.LayoutParams(dp(59),dp(32),Gravity.CENTER_VERTICAL or Gravity.END).apply {rightMargin=dp(9)})
        body.addView(header,fill,dp(45))
        val scroller=ScrollView(host).apply { isFillViewport=true }
        body.addView(scroller,LinearLayout.LayoutParams(fill,0,1f))
        val content=column().apply { setPadding(dp(12),dp(6),dp(12),dp(20)) }
        scroller.addView(content,fill,wrap)
        body.alpha=.3f; body.scaleX=if(dark)1.28f else .9f; body.scaleY=body.scaleX
        body.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(270).setInterpolator(android.view.animation.DecelerateInterpolator(2f)).start()
        return content
    }
    private fun LinearLayout.note(body:String){
        spaced(text(body,14).apply {typeface=Typeface.DEFAULT;setPadding(dp(6),dp(4),dp(6),dp(4));setLineSpacing(0f,1.1f)})
    }
    fun chooseGridApps(entries:List<Pair<String,String>>,selected:List<String>,save:(List<String>)->Unit){
        val content=page("Home apps",false)
        content.note("Tap apps to add or remove them. New selections appear at the end. Changes save automatically.")
        val ids=selected.toMutableList()
        content.spaced(button("Clear selection"){save(emptyList());chooseGridApps(entries,emptyList(),save)})
        content.spaced(button("Select all"){val all=entries.map {it.first};save(all);chooseGridApps(entries,all,save)})
        for((id,title) in entries){
            val item=text(title,16).apply {
                minimumHeight=dp(48);gravity=Gravity.CENTER_VERTICAL;setPadding(dp(12),0,dp(12),0)
            }
            fun update(){
                item.text=if(id in ids)"✓   $title" else title
                item.background=if(id in ids)surface(0xffeff9df,0xffcde4ae) else surface(0xffffffff,0xffedeeeb)
            }
            update();item.action {if(!ids.remove(id))ids.add(id);update();save(ids)}
            content.spaced(item)
        }
    }
    fun modes(current:Mode,select:(Mode)->Unit){
        val content=page("Modes",false)
        content.note("Choose how webThings handles open apps. You can switch back at any time.")
        Mode.entries.filter {it.title.isNotEmpty()}.forEach {mode->
            val active=mode==current
            val box=column().apply {
                background=if(active)surface(0xfffafff2,0xffdae8c7) else surface(0xffffffff,0xffedeeeb)
                setPadding(dp(12),dp(12),dp(12),dp(13))
                addView(text(mode.title+if(active)"   ·   Active" else "",18).apply {if(active)setTextColor(0xff386c22.toInt())},fill,wrap)
                note(mode.detail)
                if(!active || mode==Mode.PLUS)spaced(button(if(mode==Mode.PLUS)"${mode.title} setup" else "Use ${mode.title}",!active){select(mode)})
            }
            content.spaced(box)
        }
        content.note("Root features use still previews kept in memory. Protected apps show an icon instead. This app cannot root your phone.")
    }
    fun guide(title:String,steps:List<Pair<String,String>>,actions:List<Option>){
        val content=page(title,false)
        for((head,body) in steps){
            content.spaced(text(head,16).apply {setTextColor(0xff366479.toInt())});content.note(body)
        }
        actions.forEachIndexed {i,item->content.spaced(button(item.title,i==0,item.select))}
    }
    fun gestures(items:List<Shortcut>,enabled:(Shortcut)->Boolean,toggle:(Shortcut)->Unit){
        val content=page("Gestures",false)
        for(item in items){
            val row=column().apply {
                background=surface(0xffffffff,0xffedeeeb);setPadding(dp(12),dp(9),dp(12),dp(10))
                addView(text(item.title,16),fill,wrap);note(item.help)
                val switch=android.widget.Switch(host).apply {
                    text="Enabled";isChecked=enabled(item);minimumHeight=dp(42);setTextColor(0xff335447.toInt());contentDescription=item.title
                    setOnCheckedChangeListener {_,_->toggle(item)}
                }
                addView(switch,fill,wrap)
            };content.spaced(row)
        }
    }
    fun settings(groups:List<Pair<String,List<Option>>>,summary:String){
        val content=page("Settings",false)
        val edition=host.getString(R.string.edition_name)
        content.addView(text(edition,15).apply {
            gravity=Gravity.CENTER;setTextColor(0xff355a68.toInt());setPadding(dp(6),dp(6),dp(6),dp(5))
        },fill,wrap)
        for((heading,items) in groups){
            content.addView(text(heading,13).apply { setTextColor(0xff52656d.toInt());setPadding(dp(5),dp(12),0,dp(5)) },fill,wrap)
            val group=column().apply { background=surface(0xffffffff,0xfff1f1ed); clipToOutline=true }
            content.addView(group,fill,wrap)
            items.forEachIndexed { i,item ->
                if(i>0) group.addView(View(host).apply {setBackgroundColor(0x33808080)},fill,1)
                val line=LinearLayout(host).apply { gravity=Gravity.CENTER_VERTICAL; minimumHeight=dp(48);setPadding(dp(13),dp(7),dp(12),dp(7)) }
                line.addView(text(item.title,16),LinearLayout.LayoutParams(0,wrap,1f))
                val value=text(item.value.ifBlank { "›" },if(item.value.isBlank()) 22 else 14).apply {
                    setTextColor(0xff367698.toInt());maxWidth=screen.width*2/5; gravity=Gravity.END or Gravity.CENTER_VERTICAL
                }
                line.addView(value,wrap,wrap)
                line.action { item.select(); val next=when(value.text.toString()){
                    "Classic"->"Stacked"; "Stacked"->"Classic"; "Continuous"->"Pages"; "Pages"->"Continuous"; "Enabled"->"Disabled"; "Disabled"->"Enabled"; else->null }
                    if(next!=null) value.text=next
                }
                group.addView(line,fill,wrap)
            }
            if(heading=="Multitasking") {
                status=text(summary,13).apply { typeface=Typeface.DEFAULT; setPadding(dp(5),dp(7),dp(5),0) }
                content.addView(status,fill,wrap)
            }
        }
        content.addView(text("Double-tap empty wallpaper to see all cards. Swipe up on a card to dismiss it, or on the dock for apps. Hold and drag an app to pin it or swap dock slots. Hold and release a dock shortcut to delete it.\n\nwebThings ${BuildConfig.VERSION_NAME} by abrendan${if(BuildConfig.DEBUG)" · Debug" else ""}",13).apply { typeface=Typeface.DEFAULT; setPadding(dp(6),dp(18),dp(6),0) },fill,wrap)
    }
    private fun button(caption:String,green:Boolean=false,click:()->Unit)=text(caption,15,true).apply {
        gravity=Gravity.CENTER; minimumHeight=dp(45)
        background=if(green) surface(0xff9bc75f,0xff396819,10) else surface(0xff78858d,0xff303a42,10)
        action(click)
    }
    private fun LinearLayout.spaced(view:View,height:Int=wrap){
        addView(view,LinearLayout.LayoutParams(fill,height).apply { topMargin=dp(9) })
    }
    fun wallpapers(choices:List<Pair<String,Bitmap>>,current:String,browse:()->Unit,select:(String,Bitmap)->Unit){
        val content=page("Wallpaper",false)
        val strip=LinearLayout(host)
        for((name,bitmap) in choices){
            val cell=FrameLayout(host).apply {
                background=surface(0xffc0c4c6,0xff555f67,13);clipToOutline=true
                addView(ImageView(host).apply { setImageBitmap(bitmap);scaleType=ImageView.ScaleType.CENTER_CROP },fill,fill)
                addView(text(name,14,true).apply {
                    gravity=Gravity.CENTER
                    background=if(current==name) surface(0xde86b64a,0xf0356319,0) else surface(0x8c26333c,0xec141e26,0)
                },FrameLayout.LayoutParams(fill,dp(34),Gravity.BOTTOM))
                contentDescription=if(current==name) "$name, selected" else name
                action {select(name,bitmap)}
            }
            strip.addView(cell,LinearLayout.LayoutParams(0,fill,1f).apply {setMargins(dp(3),0,dp(3),0)})
        }
        content.spaced(strip,(screen.height/2).coerceIn(dp(106),dp(246)))
        content.spaced(button("Choose a photo…",true,browse))
        content.spaced(text("Tap a wallpaper to preview it and choose where to apply it.",13).apply {typeface=Typeface.DEFAULT})
    }
    fun previewWallpaper(bitmap:Bitmap,apply:(Boolean)->Unit){
        val content=page("Preview",false)
        val preview=ImageView(host).apply {
            setImageBitmap(bitmap); scaleType=ImageView.ScaleType.CENTER_CROP
            background=surface(0xff212729,0xff485661,14); clipToOutline=true
        }
        val w=(screen.width-dp(34)).coerceAtLeast(1)
        val h=(screen.height-dp(188)).coerceAtLeast(dp(110))
        val scale=minOf(w.toFloat()/screen.width,h.toFloat()/screen.height)
        content.addView(preview,LinearLayout.LayoutParams((screen.width*scale).toInt(),(screen.height*scale).toInt()).apply {gravity=Gravity.CENTER_HORIZONTAL; topMargin=dp(6)})
        content.spaced(button("Set home screen",true){apply(false)})
        content.spaced(button("Set home and lock screens"){apply(true)})
    }
    fun editIcon(name:String,current:String?,tiles:List<Tile>,photo:()->Unit,original:()->Unit,reset:()->Unit){
        val content=page("Change icon",false)
        content.note(name)
        content.spaced(button("Choose image"+if(current=="photo")"  ✓" else "",true,photo))
        content.spaced(button("Original app icon"+if(current=="original")"  ✓" else "",false,original))
        content.spaced(button("Use launcher style"+if(current==null)"  ✓" else "",false,reset))
        content.note("Glassworks")
        val columns=(screen.width/dp(78)).coerceIn(2,5)
        for(group in tiles.chunked(columns)){
            val line=LinearLayout(host).apply {weightSum=columns.toFloat()}
            for(item in group){
                val tile=column().apply {
                    background=if(current==item.title.uppercase())surface(0xff668f45,0xff355924) else surface(0xff66727b,0xff303841)
                    gravity=Gravity.CENTER;contentDescription=item.title
                    addView(item.image,dp(46),dp(46))
                    addView(text(item.title,12,true).apply {gravity=Gravity.CENTER},fill,wrap)
                    action(item.select)
                }
                line.addView(tile,LinearLayout.LayoutParams(0,dp(80),1f).apply {setMargins(dp(2),dp(2),dp(2),dp(2))})
            }
            content.addView(line,fill,wrap)
        }
    }
    fun iconStyles(current:String,styles:List<Pair<String,List<ImageView>>>,installed:List<PackInfo>,select:(String)->Unit){
        val content=page("Icon style",false)
        fun choice(id:String,name:String,images:List<ImageView>){
            val selected=current==id
            val block=column().apply {
                background=if(selected) surface(0xfffbfff4,0xffdfedce) else surface(0xffffffff,0xffe7e9e9)
                clipToOutline=true
                addView(text(if(selected) "$name   ✓" else name,16).apply {
                    gravity=Gravity.CENTER; setPadding(dp(8),dp(8),dp(8),dp(6)); if(selected) setTextColor(0xff3c7127.toInt())
                },fill,wrap)
                val sample=LinearLayout(host).apply { gravity=Gravity.CENTER; background=surface(0xff758185,0xff3b434b,0) }
                for(image in images) sample.addView(image,LinearLayout.LayoutParams(0,dp(48),1f).apply{setMargins(dp(3),dp(6),dp(3),dp(6))})
                addView(sample,fill,wrap); action {select(id)}
            }
            content.spaced(block)
        }
        for((name,icons) in styles) choice(name,name,icons)
        content.spaced(text("Installed icon packs",14))
        for(pack in installed) choice(pack.id,pack.label,listOf(ImageView(host).apply {setImageDrawable(pack.logo)}))
        content.spaced(text(if(installed.isEmpty()) "No compatible icon packs found. Install an ADW or Nova-style pack and reopen this page." else "Apps not included in a pack keep their default icons.",13).apply{typeface=Typeface.DEFAULT})
    }
    fun showPreview(index:Int,bitmap:Bitmap){
        layer.findViewWithTag<ImageView>("tile$index")?.apply {setImageBitmap(bitmap);scaleType=ImageView.ScaleType.CENTER_CROP}
    }
    fun allCards(items:List<Tile>){
        val content=page("Cards",true); overview=true
        val cols=overviewColumns(screen.width,dp(100),items.size)
        val height=(screen.height/2-dp(43)).coerceIn(dp(78),dp(178))
        for(group in items.chunked(cols)){
            val line=LinearLayout(host).apply {weightSum=cols.toFloat()}
            for(item in group){
                val tile=column().apply {setPadding(dp(5),dp(6),dp(5),dp(3))}
                tile.addView(item.image.apply { background=surface(0xff576069,0xff17232c,10);clipToOutline=true },fill,height)
                tile.addView(text(item.title,13,true).apply {gravity=Gravity.CENTER; maxLines=1;ellipsize=android.text.TextUtils.TruncateAt.END},fill,dp(25))
                tile.action { hide();item.select() }; line.addView(tile,LinearLayout.LayoutParams(0,wrap,1f))
            }
            content.addView(line,fill,wrap)
        }
    }
}
