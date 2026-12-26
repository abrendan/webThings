package com.abrendan.webthings

// A downgrade keeps ordinary Root but never reactivates privileged gestures.
internal fun HomeActivity.initializeEdition(){prefs.edit().remove("plus").remove("companion").apply()}
internal fun HomeActivity.plusActive()=false
internal fun HomeActivity.showHome()=Unit
internal fun HomeActivity.leaveHome()=Unit
internal fun HomeActivity.prepareDeparture()=Unit
internal fun HomeActivity.restorePlus()=Unit
internal fun HomeActivity.stopPlus()=Unit
internal fun HomeActivity.plusGuide()=Unit
internal fun HomeActivity.moduleOption():Option?=null
internal object HomeHandoff {
    var drawer=false
    const val pending=false
    fun take():RootCard?=null
}
