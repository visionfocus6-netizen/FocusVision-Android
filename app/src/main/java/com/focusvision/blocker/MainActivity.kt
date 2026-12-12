package com.focusvision.blocker

import android.Manifest
import android.app.AlertDialog
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var toggleBtn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    1001
                )
            }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F172A"))
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(24, 16, 24, 16)
            setBackgroundColor(Color.parseColor("#1E293B"))
        }

        toggleBtn = Button(this).apply {
            textSize = 14f
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { handleToggleClick() }
        }

        val permBtn = Button(this).apply {
            text = "PERMISSION"
            textSize = 12f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#2563EB"))
            setPadding(24, 0, 24, 0)
            setOnClickListener { showPermissionGuide() }
        }

        topBar.addView(toggleBtn)
        topBar.addView(permBtn)

        webView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                cacheMode = WebSettings.LOAD_DEFAULT
                mediaPlaybackRequiresUserGesture = false
            }
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    CookieManager.getInstance().flush()
                }
            }
            loadUrl("https://focusvision.ai.studio/")
        }

        root.addView(topBar)
        root.addView(webView)
        setContentView(root)

        updateButtonUI()
    }

    override fun onResume() {
        super.onResume()
        updateButtonUI()
        val prefs = getSharedPreferences("FocusVisionPrefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("is_focus_active", false) && hasAllPermissions()) {
            startBlockerServiceSafely()
        }
    }

    private fun handleToggleClick() {
        val prefs = getSharedPreferences("FocusVisionPrefs", Context.MODE_PRIVATE)
        val currentlyActive = prefs.getBoolean("is_focus_active", false)

        if (currentlyActive) {
            prefs.edit().putBoolean("is_focus_active", false).apply()
            stopService(Intent(this, AppBlockerService::class.java))
            updateButtonUI()
            Toast.makeText(this, "App Blocker OFF", Toast.LENGTH_SHORT).show()
            return
        }

        if (!hasAllPermissions()) {
            showPermissionGuide()
            return
        }

        prefs.edit().putBoolean("is_focus_active", true).apply()
        startBlockerServiceSafely()
        updateButtonUI()
    }

    private fun startBlockerServiceSafely() {
        try {
            val serviceIntent = Intent(this, AppBlockerService::class.java)
            ContextCompat.startForegroundService(this, serviceIntent)
        } catch (e: Exception) {
            Toast.makeText(this, "Service Error: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun hasAllPermissions(): Boolean {
        return hasUsageStatsPermission() &&
                (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this))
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

    private fun showPermissionGuide() {
        if (!hasUsageStatsPermission()) {
            AlertDialog.Builder(this)
                .setTitle("1. Usage Access Required")
                .setMessage("FocusVision needs Usage Access to detect distracting apps during study sessions.")
                .setPositiveButton("Open Settings") { _, _ ->
                    startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                }
                .setNegativeButton("Cancel", null)
                .show()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            AlertDialog.Builder(this)
                .setTitle("2. Display Over Other Apps Required")
                .setMessage("Allow FocusVision to show the study reminder screen over distracting apps.")
                .setPositiveButton("Open Settings") { _, _ ->
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                    )
                }
                .setNegativeButton("Cancel", null)
                .show()
        } else {
            Toast.makeText(this, "All permissions granted!", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateButtonUI() {
        val active = getSharedPreferences("FocusVisionPrefs", Context.MODE_PRIVATE)
            .getBoolean("is_focus_active", false)
        if (active) {
            toggleBtn.text = "BLOCKER ACTIVE (TAP TO STOP)"
            toggleBtn.setBackgroundColor(Color.parseColor("#DC2626"))
        } else {
            toggleBtn.text = "START APP BLOCKER"
            toggleBtn.setBackgroundColor(Color.parseColor("#16A34A"))
        }
    }

    override fun onPause() {
        CookieManager.getInstance().flush()
        super.onPause()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }
}
