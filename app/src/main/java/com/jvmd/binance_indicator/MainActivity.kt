package com.jvmd.binance_indicator

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

class MainActivity : AppCompatActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private val askNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { startPressure() }

    private lateinit var status: TextView
    private lateinit var stop: View

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            insets
        }
        status = findViewById(R.id.status)
        stop = findViewById(R.id.stop)
        val settings = Settings(this)
        val tickLayout = findViewById<TextInputLayout>(R.id.tick_layout)
        val tick = findViewById<TextInputEditText>(R.id.tick)
        val key = findViewById<TextInputEditText>(R.id.api_key)
        tick.setText(settings.tickContent)
        key.setText(settings.apiKey)
        tick.doAfterTextChanged { tickLayout.error = null }

        findViewById<View>(R.id.start).setOnClickListener {
            val text = tick.text.toString().trim()
            try {
                TickContent.parse(text)
            } catch (e: IllegalArgumentException) {
                tickLayout.error = e.message
                return@setOnClickListener
            }
            settings.tickContent = text
            settings.apiKey = key.text.toString().trim()
            val needAsk = Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
            if (needAsk) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) else startPressure()
        }
        stop.setOnClickListener { stopService(Intent(this, PressureService::class.java)) }
    }

    override fun onStart() {
        super.onStart()
        pollStatus()
    }

    override fun onStop() {
        handler.removeCallbacksAndMessages(null)
        super.onStop()
    }

    /** Сервис могли остановить кнопкой в шторке, поэтому статус обновляется, пока экран открыт. */
    private fun pollStatus() {
        status.setText(if (PressureService.running) R.string.status_running else R.string.status_stopped)
        stop.isEnabled = PressureService.running
        handler.postDelayed(::pollStatus, 500)
    }

    private fun startPressure() {
        if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            android.widget.Toast.makeText(this, R.string.need_notifications, android.widget.Toast.LENGTH_LONG).show()
            return
        }
        ContextCompat.startForegroundService(this, Intent(this, PressureService::class.java))
    }
}
