package com.sheshield.sos.core

import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

/**
 * SYLLABUS: App & View lifecycle. Attach to an Activity (or ProcessLifecycleOwner)
 * and watch Logcat (tag "Lifecycle") to see the order of callbacks.
 */
class LifecycleLogger(private val owner: String) : DefaultLifecycleObserver {
    private fun log(event: String) { Log.d("Lifecycle", "$owner -> $event") }
    override fun onCreate(owner: LifecycleOwner) { log("onCreate") }
    override fun onStart(owner: LifecycleOwner) { log("onStart") }
    override fun onResume(owner: LifecycleOwner) { log("onResume") }
    override fun onPause(owner: LifecycleOwner) { log("onPause") }
    override fun onStop(owner: LifecycleOwner) { log("onStop") }
    override fun onDestroy(owner: LifecycleOwner) { log("onDestroy") }
}
