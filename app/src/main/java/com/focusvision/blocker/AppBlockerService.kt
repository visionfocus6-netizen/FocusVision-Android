package com.focusvision.blocker

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

class AppBlockerService : AccessibilityService() {

    private var lastToastTime = 0L
    private val handler = Handler(Looper.getMainLooper())

    private val blockedPackages = setOf(
        "com.google.android.youtube",
        "com.instagram.android",
        "com.facebook.katana",
        "com.facebook.lite",
        "com.whatsapp",
        "com.whatsapp.w4b",
        "com.snapchat.android",
        "com.twitter.android",
        "com.zhiliaoapp.musically"
    )

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val packageName = event?.packageName?.toString() ?: return
        if (packageName == "com.focusvision.blocker" || packageName == "com.android.systemui") return

        val prefs = getSharedPreferences("FocusVisionPrefs", Context.MODE_PRIVATE)
        val isFocusActive = prefs.getBoolean("is_focus_active", false)

        if (isFocusActive && blockedPackages.contains(packageName)) {
            performGlobalAction(GLOBAL_ACTION_HOME)
            handler.postDelayed({
                performGlobalAction(GLOBAL_ACTION_HOME)
            }, 150)

            val now = System.currentTimeMillis()
            if (now - lastToastTime > 2500) {
                lastToastTime = now
                Toast.makeText(
                    applicationContext,
                    "FocusVision: Stay focused on your study session!",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    override fun onInterrupt() {}
}
