package com.example.gpsspeed

import android.Manifest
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
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var seekSize: SeekBar
    private lateinit var seekTextSize: SeekBar
    private lateinit var seekAlpha: SeekBar
    private lateinit var tvSize: TextView
    private lateinit var tvTextSize: TextView
    private lateinit var tvAlpha: TextView

    private val bgColors = arrayOf("#222222", "#333333", "#1E88E5", "#E53935", "#43A047", "#FFFFFF")
    private val textColors = arrayOf("#FFFFFF", "#000000", "#FFEB3B", "#FF5252", "#4CAF50", "#00BCD4")

    private val requestLocation = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val fine = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true
        if (!fine) {
            Toast.makeText(this, "需要精确位置权限才能测速", Toast.LENGTH_LONG).show()
        } else {
            checkBackgroundLocation()
        }
    }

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
            override fun onStopTrackingTouch(sb: SeekBar?) {
                notifyServiceIfRunning()
            }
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
            override fun onStopTrackingTouch(sb: SeekBar?) {
                notifyServiceIfRunning()
            }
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
            override fun onStopTrackingTouch(sb: SeekBar?) {
                notifyServiceIfRunning()
            }
        })
    }

    private fun setupColorButtons() {
        val bgLayout = findViewById<LinearLayout>(R.id.layoutBgColors)
        val currentBg = prefs.getString("bg_color", "#222222")
        for (c in bgColors) {
            bgLayout.addView(makeColorChip(c, c == currentBg) {
                prefs.edit().putString("bg_color", c).apply()
                refreshColorChips(bgLayout, bgColors, c)
                notifyServiceIfRunn