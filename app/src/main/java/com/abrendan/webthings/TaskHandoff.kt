package com.abrendan.webthings

import android.app.Activity
import android.app.ActivityManager
import android.app.ActivityOptions

/** For an already running task, Android can reorder it directly. Avoid waiting
 * for a new helper process and avoid stacking a platform slide on the card zoom.
 * The call is asynchronous and returns no success flag; the activity checks focus. */
internal fun bringCardForward(host:Activity,task:TaskKey):Boolean {
    if(task.number<=0 || task.number==host.taskId || !host.hasWindowFocus())return false
    return try {
        val options=ActivityOptions.makeCustomAnimation(host,0,0).toBundle()
        host.getSystemService(ActivityManager::class.java).moveTaskToFront(task.number,0,options)
        true
    }catch(_:RuntimeException){false}
}
