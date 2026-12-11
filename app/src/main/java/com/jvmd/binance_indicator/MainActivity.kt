package com.jvmd.binance_indicator

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.TextView
import android.widget.Toast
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
import com.jvmd.binance_indicator.settings.Settings
import com.jvmd.binance_indicator.settings.TickContent
import com.jvmd.binance_indicator.settings.TickContentException

class MainActivity : AppCompatActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private val settings by lazy { Settings(this) }
    private val askNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { startPressure() }

    private lateinit var status: TextView
    private lateinit var stop: View
    private lateinit var tickLayout: TextInputLayout
    private lateinit var tick: TextInputEditText
    private lateinit var apiKey: TextInputEditText

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        bindViews()
        applyInsets()
        showSettings()
        setListeners()
    }

    override fun onStart() {
        super.onStart()
        pollStatus()
    }

    override fun onStop() {
        handler.removeCallbacksAndMessages(null)
        super.onStop()
    }

    private fun bindViews() {
        status = findViewById(R.id.status)
        stop = findViewById(R.id.stop)
        tickLayout = findViewById(R.id.tick_layout)
        tick = findViewById(R.id.tick)
        apiKey = findViewById(R.id.api_key)
    }

    private fun applyInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { view, insets ->
            val bars = insets.getInsets(SAFE_AREA)
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
    }

    private fun showSettings() {
        tick.setText(settings.tickContent)
        apiKey.setText(settings.apiKey)
    }

    private fun setListeners() {
        tick.doAfterTextChanged { tickLayout.error = null }
        findViewById<View>(R.id.start).setOnClickListener { onStartClicked() }
        stop.setOnClickListener { PressureService.stop(this) }
    }

    private fun onStartClicked() {
        val tickContent = tick.trimmedText()
        try {
            TickContent.parse(tickContent)
        } catch (e: TickContentException) {
            tickLayout.error = errorText(e)
            return
        }
        settings.tickContent = tickContent
        settings.apiKey = apiKey.trimmedText()
        requestNotificationsAndStart()
    }

    private fun requestNotificationsAndStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !isNotificationPermissionGranted()) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startPressure()
        }
    }

    private fun isNotificationPermissionGranted() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    private fun startPressure() {
        if (NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            PressureService.start(this)
        } else {
            Toast.makeText(this, R.string.need_notifications, Toast.LENGTH_LONG).show()
        }
    }

    private fun pollStatus() {
        status.setText(if (PressureService.running) R.string.status_running else R.string.status_stopped)
        stop.isEnabled = PressureService.running
        handler.postDelayed(::pollStatus, STATUS_PERIOD_MS)
    }

    private fun errorText(error: TickContentException): String = when (error) {
        is TickContentException.UnknownToken -> getString(R.string.tick_error_unknown_token, error.token)
        is TickContentException.NoPair -> getString(R.string.tick_error_no_pair, error.line)
        is TickContentException.NoTicks -> getString(R.string.tick_error_no_ticks, error.line)
        is TickContentException.NonPositiveTick -> getString(R.string.tick_error_non_positive)
        is TickContentException.Empty -> getString(R.string.tick_error_empty)
    }

    private fun TextInputEditText.trimmedText() = text.toString().trim()

    private companion object {
        const val STATUS_PERIOD_MS = 500L
        val SAFE_AREA = WindowInsetsCompat.Type.systemBars() or
            WindowInsetsCompat.Type.displayCutout() or
            WindowInsetsCompat.Type.ime()
    }
}
