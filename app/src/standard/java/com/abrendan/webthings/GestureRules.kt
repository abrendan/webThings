package com.abrendan.webthings

internal const val extraTitle=""
internal const val extraDetail=""
internal enum class Shortcut(val title:String,val help:String){
    EXPAND("Pull a card down","Drag down on the center card to expand it. Swipe up to dismiss."),
    OVERVIEW("Double-tap overview","Double-tap empty wallpaper to see all cards.")
}
internal fun defaultGesture(item:Shortcut)=true
