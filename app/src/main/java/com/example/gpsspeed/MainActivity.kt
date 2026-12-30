package com.example.gpsspeed

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.*

class MainActivity : Activity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var seekSize: SeekBar
    private lateinit var seekTextSize: SeekBar
    private lateinit var seekAlpha: SeekBar
    private lateinit var tvSize: TextView
    private lateinit var tvTextSize: TextView
    private lateinit var tvAlpha: TextView

    private val bgColors = arrayOf("#222222", "#333333", "#1E88E5", "#E53935", "#43A047", "#FFFFFF")
    private val textColors = arrayOf("#FFFFFF", "#000000", "#FFEB3B", "#FF5252", "#4CAF50", "#00BCD4")

    private val REQ_LOCATION = 1001

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("speed_prefs", MODE_PRIVATE)
        setContentView(R.layout.activity_main)

        seekSize = findViewById(R.id.seekSize)
        seekTextSize = findViewById(R.id.seekTextSize)
        seekAlpha = findViewById(R.id.seekAlpha)
        tvSize = findViewById(R.id.tvSize)
        tvTextSize = findViewById(R.id.tvTextSize)
        tvAlpha = findViewById(R.id.tvAlpha)

        setupSizeSeek()
        setupTextSizeSeek()
        setupAlphaSeek()
        setupColorButtons()
        setupUnitRadio()
        setupLockSwitch()

        findViewById<Button>(R.id.btnStart).setOnClickListener { onStartClicked() }
        findViewById<Button>(R.id.btnStop).setOnClickListener {
            stopService(Intent(this, FloatingSpeedService::class.java))
            Toast.makeText(this, "已停止", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupSizeSeek() {
        val current = prefs.getInt("size_dp", 60)
        seekSize.progress = (current - 40).coerceIn(0, 80)
        tvSize.text = "宽度 ${current}dp"
        seekSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                val v = p + 40
                tvSize.text = "宽度 ${v}dp"
                prefs.edit().putInt("size_dp", v).apply()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) { notifyServiceIfRunning() }
        })
    }

    private fun setupTextSizeSeek() {
        val current = prefs.getInt("text_size", 18)
        seekTextSize.progress = (current - 12).coerceIn(0, 20)
        tvTextSize.text = "字号 ${current}sp"
        seekTextSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                val v = p + 12
                tvTextSize.text = "字号 ${v}sp"
                prefs.edit().putInt("text_size", v).apply()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) { notifyServiceIfRunning() }
        })
    }

    private fun setupAlphaSeek() {
        val current = prefs.getInt("bg_alpha", 200)
        seekAlpha.progress = current.coerceIn(0, 255)
        tvAlpha.text = "透明度 ${current}/255"
        seekAlpha.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                tvAlpha.text = "透明度 ${p}/255"
                prefs.edit().putInt("bg_alpha", p).apply()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) { notifyServiceIfRunning() }
        })
    }

    private fun setupColorButtons() {
        val bgLayout = findViewById<LinearLayout>(R.id.layoutBgColors)
        val currentBg = prefs.getString("bg_color", "#222222")
        for (c in bgColors) {
            bgLayout.addView(makeColorChip(c, c == currentBg) {
                prefs.edit().putString("bg_color", c).apply()
                refreshColorChips(bgLayout, bgColors, c)
                notifyServiceIfRunning()
            })
        }

        val textLayout = findViewById<LinearLayout>(R.id.layoutTextColors)
        val currentText = prefs.getString("text_color", "#FFFFFF")
        for (c in textColors) {
            textLayout.addView(makeColorChip(c, c == currentText) {
                prefs.edit().putString("text_color", c).apply()
                refreshColorChips(textLayout, textColors, c)
                notifyServiceIfRunning()
            })
        }
    }

    private fun makeColorChip(colorHex: String, selected: Boolean, onClick: () -> Unit): View {
        val v = View(this)
        val size = (32 * resources.displayMetrics.density).toInt()
        val lp = LinearLayout.LayoutParams(size, size)
        lp.setMargins(4, 0, 4, 0)
        v.layoutParams = lp
        v.background = circleDrawable(colorHex, selected)
        v.setOnClickListener { onClick() }
        return v
    }

    private fun circleDrawable(colorHex: String, selected: Boolean): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.OVAL
        d.setColor(Color.parseColor(colorHex))
        d.setStroke(if (selected) 4 else 1, if (selected) Color.WHITE else Color.GRAY)
        return d
    }

    private fun refreshColorChips(layout: LinearLayout, colors: Array<String>, selected: String) {
        for (i in 0 until layout.childCount) {
            layout.getChildAt(i).background = circleDrawable(colors[i], colors[i] == selected)
        }
    }

    private fun setupUnitRadio() {
        val rg = findViewById<RadioGroup>(R.id.radioUnit)
        when (prefs.getString("unit", "kmh")) {
            "mph" -> rg.check(R.id.rbMph)
            "ms" -> rg.check(R.id.rbMs)
            else -> rg.check(R.id.rbKmh)
        }
        rg.setOnCheckedChangeListener { _, id ->
            val u = when (id) {
                R.id.rbMph -> "mph"
                R.id.rbMs -> "ms"
                else -> "kmh"
            }
            prefs.edit().putString("unit", u).apply()
            notifyServiceIfRunning()
        }
    }

    private fun setupLockSwitch() {
        val sw = findViewById<Switch>(R.id.switchLock)
        sw.isChecked = prefs.getBoolean("locked", false)
        sw.setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean("locked", checked).apply()
            notifyServiceIfRunning()
        }
    }

    private fun notifyServiceIfRunning() {
        val am = getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager
        val running = am.getRunningServices(Int.MAX_VALUE).any {
            it.service.className == FloatingSpeedService::class.java.name
        }
        if (running) {
            stopService(Intent(this, FloatingSpeedService::class.java))
            startSpeedService()
        }
    }

    private fun onStartClicked() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "请开启悬浮窗权限，然后返回再点一次", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")))
            return
        }

        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ), REQ_LOCATION)
            return
        }

        checkBackgroundLocation()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_LOCATION) {
            val fine = grantResults.isNotEmpty() &&
                    grantResults[0] == PackageManager.PERMISSION_GRANTED
            if (!fine) {
                Toast.makeText(this, "需要精确位置权限才能测速", Toast.LENGTH_LONG).show()
            } else {
                checkBackgroundLocation()
            }
        }
    }

    private fun checkBackgroundLocation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "请在设置中将位置权限改为“始终允许”，然后返回再点启动",
                Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:$packageName")
            })
            return
        }
        startSpeedService()
    }

    private fun startSpeedService() {
        val intent = Intent(this, FloatingSpeedService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent)
        else startService(intent)
        Toast.makeText(this, "已启动", Toast.LENGTH_SHORT).show()
    }
}