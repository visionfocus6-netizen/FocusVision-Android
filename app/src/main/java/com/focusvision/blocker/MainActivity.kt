package com.focusvision.blocker

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.CountDownTimer
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private var timer: CountDownTimer? = null
    private var isRunning = false
    private val defaultTimeMillis = 25 * 60 * 1000L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val tvTimer = findViewById<TextView>(R.id.tvTimer)
        val btnToggle = findViewById<Button>(R.id.btnToggleTimer)
        val btnPermission = findViewById<Button>(R.id.btnPermission)
        val prefs = getSharedPreferences("FocusVisionPrefs", Context.MODE_PRIVATE)

        btnPermission.setOnClickListener {
            Toast.makeText(
                this,
                "Find 'FocusVision Blocker' in Installed Services and turn it ON",
                Toast.LENGTH_LONG
            ).show()
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        btnToggle.setOnClickListener {
            if (!isRunning) {
                isRunning = true
                prefs.edit().putBoolean("is_focus_active", true).apply()
                btnToggle.text = "Stop Focus Session"

                timer = object : CountDownTimer(defaultTimeMillis, 1000) {
                    override fun onTick(millisUntilFinished: Long) {
                        val minutes = (millisUntilFinished / 1000) / 60
                        val seconds = (millisUntilFinished / 1000) % 60
                        tvTimer.text = String.format(Locale.US, "%02d:%02d", minutes, seconds)
                    }

                    override fun onFinish() {
                        isRunning = false
                        prefs.edit().putBoolean("is_focus_active", false).apply()
                        tvTimer.text = "25:00"
                        btnToggle.text = "Start Focus Session"
                        Toast.makeText(
                            this@MainActivity,
                            "Study session complete!",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }.start()
            } else {
                timer?.cancel()
                isRunning = false
                prefs.edit().putBoolean("is_focus_active", false).apply()
                tvTimer.text = "25:00"
                btnToggle.text = "Start Focus Session"
            }
        }
    }
}
