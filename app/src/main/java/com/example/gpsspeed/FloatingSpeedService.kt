package com.example.gpsspeed

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

class FloatingSpeedService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var speedContainer: LinearLayout
    private lateinit var speedView: TextView
    private lateinit var unitView: TextView
    private lateinit var locationManager: LocationManager
    private lateinit var params: WindowManager.LayoutParams
    private lateinit var prefs: SharedPreferences
    private var smoothedSpeed = 0f
    private var normalTextColor = Color.WHITE

    private val locationListener = LocationListener { location ->
        val rawMps = if (location.hasSpeed()) location.speed else 0f
        smoothedSpeed = smoothedSpeed * 0.7f + rawMps * 0.3f

        val kmh = smoothedSpeed * 3.6f
        val unit = prefs.getString("unit", "kmh")
        val value = when (unit) {
            "mph" -> smoothedSpeed * 2.23694f
            "ms" -> smoothedSpeed
            else -> kmh
        }

        speedView.text = if (value < 0.5f) "--" else String.format("%.0f", value)

        val over = kmh > SPEED_LIMIT_KMH
        val color = if (over) OVERSPEED_COLOR else normalTextColor
        speedView.setTextColor(color)
        unitView.setTextColor(color)
    }

    private fun getUnitLabel(): String {
        return when (prefs.getString("unit", "kmh")) {
            "mph" -> "mph"
            "ms" -> "m/s"
            else -> "km/h"
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = getSharedPreferences("speed_prefs", MODE_PRIVATE)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
        createNotificationChannel()
        addFloatingWindow()
        startGpsUpdates()
    }

    private fun createNotificationChannel() {
        val channelId = "speed_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId, "速度悬浮窗", NotificationManager.IMPORTANCE_LOW
            )
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(channel)
        }

        val stopIntent = Intent(this, FloatingSpeedService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this, 0, stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        val notification = builder
            .setContentTitle("GPS 速度悬浮窗运行中")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_delete, "停止", stopPending)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(1, notification)
        }
    }

    private fun addFloatingWindow() {
        val sizeDp = prefs.getInt("size_dp", 60)
        val textSizeSp = prefs.getInt("text_size", 18).toFloat()
        val bgColorHex = prefs.getString("bg_color", "#222222") ?: "#222222"
        val bgAlpha = prefs.getInt("bg_alpha", 200)
        val textColorHex = prefs.getString("text_color", "#FFFFFF") ?: "#FFFFFF"

        val bgColor = Color.parseColor(bgColorHex)
        val bgWithAlpha = Color.argb(
            bgAlpha, Color.red(bgColor), Color.green(bgColor), Color.blue(bgColor)
        )
        normalTextColor = Color.parseColor(textColorHex)

        speedContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(bgWithAlpha)
            layoutParams = ViewGroup.LayoutParams(dp(sizeDp), ViewGroup.LayoutParams.WRAP_CONTENT)
            setPadding(dp(2), dp(2), dp(2), dp(2))
        }

        speedView = TextView(this).apply {
            text = "--"
            this.textSize = textSizeSp
            setTextColor(normalTextColor)
            gravity = Gravity.CENTER
        }

        unitView = TextView(this).apply {
            text = getUnitLabel()
            this.textSize = (textSizeSp * 0.55f).coerceAtLeast(10f)
            setTextColor(normalTextColor)
            gravity = Gravity.CENTER
        }

        speedContainer.addView(speedView)
        speedContainer.addView(unitView)

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.getInt("x", 100)
            y = prefs.getInt("y", 200)
        }

        speedContainer.setOnTouchListener(object : View.OnTouchListener {
            private var initialX = 0
            private var initialY = 0
            private var touchX = 0f
            private var touchY = 0f

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                if (prefs.getBoolean("locked", false)) return true

                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        touchX = event.rawX
                        touchY = event.rawY
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        params.x = initialX + (event.rawX - touchX).toInt()
                        params.y = initialY + (event.rawY - touchY).toInt()
                        windowManager.updateViewLayout(speedContainer, params)
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        prefs.edit().putInt("x", params.x).putInt("y", params.y).apply()
                        return true
                    }
                }
                return false
            }
        })

        windowManager.addView(speedContainer, params)
    }

    private fun startGpsUpdates() {
        @Suppress("MissingPermission")
        locationManager.requestLocationUpdates(
            LocationManager.GPS_PROVIDER, 1000L, 0f, locationListener, Looper.getMainLooper()
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        try { locationManager.removeUpdates(locationListener) } catch (_: Exception) {}
        if (::speedContainer.isInitialized) {
            try { windowManager.removeView(speedContainer) } catch (_: Exception) {}
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        const val ACTION_STOP = "com.example.gpsspeed.STOP"
        private const val SPEED_LIMIT_KMH = 60f
        private val OVERSPEED_COLOR = 0xFFFF1744.toInt()
    }
}