package com.focusvision.blocker

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var btnToggleBlock: Button
    private lateinit var btnPermission: Button

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        webView = findViewById(R.id.webView)
        btnToggleBlock = findViewById(R.id.btnToggleBlock)
        btnPermission = findViewById(R.id.btnPermission)

        val settings: WebSettings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.loadWithOverviewMode = true
        settings.useWideViewPort = true
        settings.allowFileAccess = true

        webView.webViewClient = WebViewClient()
        webView.webChromeClient = WebChromeClient()
        webView.loadUrl("https://focusvision.ai.studio/")

        val prefs = getSharedPreferences("FocusVisionPrefs", Context.MODE_PRIVATE)
        updateButtonState(prefs.getBoolean("is_focus_active", false))

        btnToggleBlock.setOnClickListener {
            val current = prefs.getBoolean("is_focus_active", false)
            val newState = !current
            prefs.edit().putBoolean("is_focus_active", newState).apply()
            updateButtonState(newState)
            val msg = if (newState) "App Blocker ON: Distracting apps blocked!" else "App Blocker OFF"
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }

        btnPermission.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    finish()
                }
            }
        })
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
