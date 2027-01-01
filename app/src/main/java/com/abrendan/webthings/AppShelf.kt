package com.abrendan.webthings

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.*
import kotlin.math.roundToInt

internal enum class AppGroup(val title:String) {
    ALL("All"), INSTALLED("Downloaded"), BUILT_IN("System");

    fun includes(system:Boolean)=when(this){
        ALL->true
        INSTALLED->!system
        BUILT_IN->system
    }
}

/** One row of controls above the existing webThings list or pages. */
internal class AppShelf(context:Context, find:()->Unit, settings:()->Unit, changed:()->Unit):LinearLayout(context) {
    private fun px(dp:Int)=(dp*resources.displayMetrics.density).roundToInt()
    var group=AppGroup.ALL
        private set
    private val choices=AppGroup.entries.map {item->
        TextView(context).apply {
            text=item.title;gravity=Gravity.CENTER;typeface=Typeface.DEFAULT_BOLD
            isFocusable=true;setSingleLine();setTextColor(Color.WHITE)
            setAutoSizeTextTypeUniformWithConfiguration(9,14,1,android.util.TypedValue.COMPLEX_UNIT_DIP)
            setOnClickListener {if(group!=item){select(item);changed()}}
        }
    }
    private fun action(icon:Int,title:String,click:()->Unit){
        val button=ImageButton(context).apply {
            setImageResource(icon);setColorFilter(Color.WHITE);contentDescription=title
            background=null;scaleType=ImageView.ScaleType.FIT_CENTER
            setPadding(px(8),px(8),px(8),px(8));setOnClickListener {click()}
        }
        addView(button,LayoutParams(px(40),-1))
    }
    init {
        gravity=Gravity.CENTER;setPadding(px(4),0,px(4),0)
        background=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(0xff394954.toInt(),0xff17222a.toInt()))
        action(android.R.drawable.ic_menu_search,"Filter apps",find)
        choices.forEachIndexed {i,v->addView(v,LayoutParams(0,px(30),if(i==1)2.2f else if(i==0)1f else 1.5f))}
        action(android.R.drawable.ic_menu_manage,"Drawer settings",settings)
        select(group)
    }
    fun select(value:AppGroup){
        group=value
        choices.forEachIndexed {i,v->
            v.isSelected=i==value.ordinal
            v.background=if(!v.isSelected)null else GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xff4887ad.toInt(),0xff225675.toInt())).apply {
                cornerRadius=px(10).toFloat();setStroke(1,0x90ffffff.toInt())
            }
        }
    }
}
