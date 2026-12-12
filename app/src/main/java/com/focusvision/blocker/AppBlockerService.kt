package com.focusvision.blocker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat

class AppBlockerService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var blockerOverlay: View? = null
    private var isRunning = false
    private var lastEventTime = 0L
    private var trackedTopPackage: String? = null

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

    private val checkRunnable = object : Runnable {
        override fun run() {
            if (!isRunning) return
            val prefs = getSharedPreferences("FocusVisionPrefs", Context.MODE_PRIVATE)
            if (prefs.getBoolean("is_focus_active", false)) {
                val topApp = getCurrentForegroundApp()
                if (topApp != null && blockedPackages.contains(topApp)) {
                    showFullScreenBlockOverlay()
                } else if (topApp != null && topApp != packageName) {
                    removeBlockOverlay()
                }
            } else {
                removeBlockOverlay()
            }
            handler.postDelayed(this, 300)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification: Notification = NotificationCompat.Builder(this, "FocusBlockerChannel")
            .setContentTitle("FocusVision Active")
            .setContentText("Distracting apps are blocked during your study session.")
            .setSmallIcon(R.drawable.ic_launcher_focus)
            .setOngoing(true)
            .build()

        startForeground(101, notification)
        if (!isRunning) {
            isRunning = true
            lastEventTime = System.currentTimeMillis() - 5_000
            handler.post(checkRunnable)
        }
        return START_STICKY
    }

    private fun getCurrentForegroundApp(): String? {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val queryStart = if (lastEventTime > 0L) lastEventTime - 1_000 else now - 10_000

        val events = usm.queryEvents(queryStart, now)
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            @Suppress("DEPRECATION")
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            ) {
                if (event.timeStamp >= lastEventTime) {
                    lastEventTime = event.timeStamp
                    trackedTopPackage = event.packageName
                }
            }
        }

        if (trackedTopPackage != null) {
            return trackedTopPackage
        }

        val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 60_000, now)
        if (!stats.isNullOrEmpty()) {
            val recent = stats.maxByOrNull { it.lastTimeUsed }
            if (recent != null && recent.lastTimeUsed > now - 15_000) {
                trackedTopPackage = recent.packageName
                return trackedTopPackage
            }
        }
        return null
    }

    private fun showFullScreenBlockOverlay() {
        if (blockerOverlay != null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) return

        handler.post {
            if (blockerOverlay != null) return@post
            try {
                val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager

                val container = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setBackgroundColor(Color.parseColor("#F70F172A"))
                    setPadding(64, 64, 64, 64)
                }

                val titleTv = TextView(this).apply {
                    text = "🎯 Remember your goals"
                    setTextColor(Color.WHITE)
                    textSize = 26f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                }

                val subTv = TextView(this).apply {
                    text = "This app is blocked during your FocusVision study session."
                    setTextColor(Color.parseColor("#CBD5E1"))
                    textSize = 16f
                    gravity = Gravity.CENTER
                    setPadding(0, 24, 0, 48)
                }

                val backBtn = Button(this).apply {
                    text = "Back to Study"
                    setTextColor(Color.WHITE)
                    textSize = 16f
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(64, 28, 64, 28)
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#DC2626"))
                        cornerRadius = 28f
                    }
                    setOnClickListener {
                        trackedTopPackage = null
                        removeBlockOverlay()
                        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                            addCategory(Intent.CATEGORY_HOME)
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        startActivity(homeIntent)
                    }
                }

                container.addView(titleTv)
                container.addView(subTv)
                container.addView(backBtn)

                val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }

                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    layoutType,
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.CENTER
                }

                wm.addView(container, params)
                blockerOverlay = container
            } catch (_: Exception) {}
        }
    }

    private fun removeBlockOverlay() {
        val view = blockerOverlay ?: return
        blockerOverlay = null
        handler.post {
            try {
                val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
                wm.removeView(view)
            } catch (_: Exception) {}
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "FocusBlockerChannel",
                "FocusVision Study Blocker",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        isRunning = false
        handler.removeCallbacks(checkRunnable)
        removeBlockOverlay()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
