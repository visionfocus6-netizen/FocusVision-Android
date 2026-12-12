package com.focusvision.blocker

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.TextView

class AppBlockerService : AccessibilityService() {

    private var lastShownTime = 0L
    private val handler = Handler(Looper.getMainLooper())
    private var bannerView: TextView? = null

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
            if (now - lastShownTime > 2500) {
                lastShownTime = now
                showGoalBanner()
            }
        }
    }

    private fun showGoalBanner() {
        handler.post {
            try {
                val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager

                bannerView?.let {
                    try { wm.removeView(it) } catch (_: Exception) {}
                }

                val tv = TextView(this).apply {
                    text = "🎯 Remember your goals"
                    setTextColor(Color.WHITE)
                    textSize = 18f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setPadding(56, 36, 56, 36)
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#DC2626"))
                        cornerRadius = 32f
                    }
                    elevation = 16f
                }

                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.CENTER
                }

                wm.addView(tv, params)
                bannerView = tv

                handler.postDelayed({
                    try {
                        wm.removeView(tv)
                        if (bannerView == tv) bannerView = null
                    } catch (_: Exception) {}
                }, 3000)
            } catch (_: Exception) {}
        }
    }

    override fun onInterrupt() {}
}
