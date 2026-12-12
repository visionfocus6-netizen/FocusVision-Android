package com.focusvision.blocker

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var btnToggleBlock: Button
    private lateinit var btnPermission: Button
    private var wakeLock: PowerManager.WakeLock? = null

    @SuppressLint("SetJavaScriptEnabled", "WakelockTimeout")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        webView = findViewById(R.id.webView)
        btnToggleBlock = findViewById(R.id.btnToggleBlock)
        btnPermission = findViewById(R.id.btnPermission)

        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FocusVision::TimerWakeLock")

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)

        val settings: WebSettings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.loadWithOverviewMode = true
        settings.useWideViewPort = true
        settings.allowFileAccess = true

        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                CookieManager.getInstance().flush()
                view?.evaluateJavascript(
                    """
                    Object.defineProperty(document, 'hidden', { get: function() { return false; } });
                    Object.defineProperty(document, 'visibilityState', { get: function() { return 'visible'; } });
                    """.trimIndent(),
                    null
                )
            }
        }
        webView.webChromeClient = WebChromeClient()
        webView.loadUrl("https://focusvision.ai.studio/")

        val prefs = getSharedPreferences("FocusVisionPrefs", Context.MODE_PRIVATE)
        val initialActive = prefs.getBoolean("is_focus_active", false)
        updateButtonState(initialActive)
        if (initialActive) {
            startBlockerService()
        }

        btnToggleBlock.setOnClickListener {
            if (!hasUsageStatsPermission() || !hasOverlayPermission()) {
                showDisclosureDialog()
                return@setOnClickListener
            }

            val current = prefs.getBoolean("is_focus_active", false)
            val newState = !current
            prefs.edit().putBoolean("is_focus_active", newState).apply()
            updateButtonState(newState)
            CookieManager.getInstance().flush()

            if (newState) {
                startBlockerService()
                Toast.makeText(this, "App Blocker ON", Toast.LENGTH_SHORT).show()
            } else {
                stopBlockerService()
                Toast.makeText(this, "App Blocker OFF", Toast.LENGTH_SHORT).show()
            }
        }

        btnPermission.setOnClickListener {
            showDisclosureDialog()
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    moveTaskToBack(true)
                }
            }
        })
    }

    private fun showDisclosureDialog() {
        AlertDialog.Builder(this)
            .setTitle("Permissions Required")
            .setMessage(
                "FocusVision checks which app is currently open (Usage Access) and shows a reminder banner over distracting apps (Display Over Other Apps) during your study session. No personal data is collected or shared."
            )
            .setPositiveButton("Grant Permissions") { _, _ ->
                if (!hasUsageStatsPermission()) {
                    startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                } else if (!hasOverlayPermission()) {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                    startActivity(intent)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun hasUsageStatsPermission(): Boolean {
        val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun hasOverlayPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(this)
        } else {
            true
        }
    }

    private fun startBlockerService() {
        if (wakeLock?.isHeld == false) wakeLock?.acquire()
        val intent = Intent(this, AppBlockerService::class.java)
        ContextCompat.startForegroundService(this, intent)
    }

    private fun stopBlockerService() {
        if (wakeLock?.isHeld == true) wakeLock?.release()
        stopService(Intent(this, AppBlockerService::class.java))
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
        webView.resumeTimers()
    }

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
        webView.resumeTimers()
    }

    override fun onDestroy() {
        CookieManager.getInstance().flush()
        if (wakeLock?.isHeld == true) wakeLock?.release()
        super.onDestroy()
    }

    private fun updateButtonState(isActive: Boolean) {
        if (isActive) {
            btnToggleBlock.text = "Blocker Active (Tap to Stop)"
            btnToggleBlock.backgroundTintList = android.content.res.ColorStateList.valueOf(0xFFEF4444.toInt())
        } else {
            btnToggleBlock.text = "Start App Blocker"
            btnToggleBlock.backgroundTintList = android.content.res.ColorStateList.valueOf(0xFF10B981.toInt())
        }
    }
}
