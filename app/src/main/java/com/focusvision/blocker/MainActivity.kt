package com.focusvision.blocker

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var toggleBtn: Button
    private lateinit var permBtn: Button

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

        val density = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B1120"))
        }

        ViewCompat.setOnApplyWindowInsetsListener(root) { view, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(insets.left, insets.top, insets.right, insets.bottom)
            WindowInsetsCompat.CONSUMED
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(Color.parseColor("#0B1120"))
            visibility = View.GONE
        }

        toggleBtn = Button(this).apply {
            textSize = 13f
            isAllCaps = false
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.WHITE)
            setPadding(dp(14), 0, dp(14), 0)
            minHeight = 0
            minimumHeight = 0
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener { handleToggleClick() }
        }

        permBtn = Button(this).apply {
            textSize = 13f
            isAllCaps = false
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(dp(14), 0, dp(14), 0)
            minHeight = 0
            minimumHeight = 0
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(40)
            )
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
                cacheMode = WebSettings.LOAD_NO_CACHE
                mediaPlaybackRequiresUserGesture = false
            }
            addJavascriptInterface(AndroidBridge(), "AndroidBlocker")
            clearCache(true)
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    CookieManager.getInstance().flush()
                    notifyWebState()
                }
            }
            loadUrl("https://focusvision.ai.studio/?v=${System.currentTimeMillis()}")
        }

        root.addView(topBar)
        root.addView(webView)
        setContentView(root)
        updateButtonUI()
    }

    inner class AndroidBridge {
        @JavascriptInterface
        fun openPermissions() {
            runOnUiThread { showPermissionGuide() }
        }

        @JavascriptInterface
        fun toggleBlocker() {
            runOnUiThread { handleToggleClick() }
        }

        @JavascriptInterface
        fun isBlockerActive(): Boolean {
            return getSharedPreferences("FocusVisionPrefs", Context.MODE_PRIVATE)
                .getBoolean("is_focus_active", false)
        }

        @JavascriptInterface
        fun hasAllPermissions(): Boolean {
            return this@MainActivity.hasAllPermissions()
        }

        @JavascriptInterface
        fun getInstalledApps(): String {
            val pm = packageManager
            val intent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val apps = pm.queryIntentActivities(intent, 0)
            val result = JSONArray()
            val seen = mutableSetOf<String>()

            for (resolveInfo in apps) {
                val pkg = resolveInfo.activityInfo.packageName
                if (pkg == packageName || !seen.add(pkg)) continue
                val label = resolveInfo.loadLabel(pm).toString()
                val obj = JSONObject().apply {
                    put("name", label)
                    put("packageName", pkg)
                }
                result.put(obj)
            }
            return result.toString()
        }

        @JavascriptInterface
        fun saveBlockedApps(jsonList: String) {
            try {
                val array = JSONArray(jsonList)
                val set = mutableSetOf<String>()
                for (i in 0 until array.length()) {
                    set.add(array.getString(i))
                }
                getSharedPreferences("FocusVisionPrefs", Context.MODE_PRIVATE)
                    .edit()
                    .putStringSet("blocked_packages", set)
                    .apply()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        @JavascriptInterface
        fun getBlockedApps(): String {
            val defaultSet = setOf(
                "com.google.android.youtube",
                "com.instagram.android",
                "com.facebook.katana",
                "com.snapchat.android"
            )
            val saved = getSharedPreferences("FocusVisionPrefs", Context.MODE_PRIVATE)
                .getStringSet("blocked_packages", defaultSet) ?: defaultSet
            return JSONArray(saved.toList()).toString()
        }
    }

    private fun makePillBackground(fillHex: String, strokeHex: String): GradientDrawable {
        val density = resources.displayMetrics.density
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 20f * density
            setColor(Color.parseColor(fillHex))
            setStroke((1f * density).toInt(), Color.parseColor(strokeHex))
        }
    }

    override fun onResume() {
        super.onResume()
        updateButtonUI()
        notifyWebState()
        val prefs = getSharedPreferences("FocusVisionPrefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("is_focus_active", false) && hasAllPermissions()) {
            startBlockerServiceSafely()
        }
    }

    private fun handleToggleClick() {
        val prefs = getSharedPreferences("FocusVisionPrefs", Context.MODE_PRIVATE)
        val currentlyActive = prefs.getBoolean("is_focus_active", false)

        if (currentlyActive) {
            prefs.edit().putBoolean("is_focus_active", false).commit()
            stopService(Intent(this, AppBlockerService::class.java))
            updateButtonUI()
            notifyWebState()
            Toast.makeText(this, "App Blocker OFF", Toast.LENGTH_SHORT).show()
            return
        }

        if (!hasAllPermissions()) {
            showPermissionGuide()
            notifyWebState()
            return
        }

        prefs.edit().putBoolean("is_focus_active", true).commit()
        startBlockerServiceSafely()
        updateButtonUI()
        notifyWebState()
    }

    private fun notifyWebState() {
        val active = getSharedPreferences("FocusVisionPrefs", Context.MODE_PRIVATE)
            .getBoolean("is_focus_active", false)
        val perms = hasAllPermissions()
        webView.post {
            webView.evaluateJavascript(
                "if(window.onFocusVisionNativeResume){ window.onFocusVisionNativeResume($active, $perms); }",
                null
            )
        }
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
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)) &&
            isIgnoringBatteryOptimizations()
    }

    private fun isIgnoringBatteryOptimizations(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(packageName)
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

    @SuppressLint("BatteryLife")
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
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !isIgnoringBatteryOptimizations()) {
            AlertDialog.Builder(this)
                .setTitle("3. Unrestricted Battery Required")
                .setMessage("Set Battery usage to 'Unrestricted' (Allow background activity) so Android does not stop the blocker during study sessions.")
                .setPositiveButton("Allow Unrestricted") { _, _ ->
                    try {
                        val intent = Intent(
                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:$packageName")
                        )
                        startActivity(intent)
                    } catch (e: Exception) {
                        startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }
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
            toggleBtn.text = "● Blocker Active  •  Tap to Stop"
            toggleBtn.setTextColor(Color.parseColor("#FECACA"))
            toggleBtn.background = makePillBackground("#7F1D1D", "#EF4444")
        } else {
            toggleBtn.text = "🛡️ Start App Blocker"
            toggleBtn.setTextColor(Color.parseColor("#A7F3D0"))
            toggleBtn.background = makePillBackground("#064E3B", "#10B981")
        }

        if (hasAllPermissions()) {
            permBtn.text = "✓ Ready"
            permBtn.setTextColor(Color.parseColor("#93C5FD"))
            permBtn.background = makePillBackground("#1E293B", "#334155")
        } else {
            permBtn.text = "⚙️ Permissions"
            permBtn.setTextColor(Color.parseColor("#DBEAFE"))
            permBtn.background = makePillBackground("#1E3A8A", "#3B82F6")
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
