package com.claptofindphone

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

class MainActivity : Activity() {

    private val prefs by lazy { getSharedPreferences("clap_settings", MODE_PRIVATE) }
    private lateinit var status: TextView
    private lateinit var sensitivityLabel: TextView
    private lateinit var flashDurationLabel: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 28, 28, 28)
        }

        fun heading(text: String, size: Float = 20f) =
            TextView(this).apply {
                this.text = text
                textSize = size
                setPadding(0, 18, 0, 8)
            }

        content.addView(heading("👏 اعثر على هاتفي", 28f))
        status = heading("التطبيق جاهز", 16f)
        content.addView(status)

        val start = Button(this).apply {
            text = "تشغيل البحث بالتصفيق"
            setOnClickListener { startDetection() }
        }
        val stop = Button(this).apply {
            text = "إيقاف البحث"
            setOnClickListener {
                stopService(Intent(this@MainActivity, ClapDetectionService::class.java))
                status.text = "تم إيقاف البحث"
            }
        }
        content.addView(start)
        content.addView(stop)

        content.addView(heading("⚙️ إعدادات التنبيه"))
        content.addView(makeSwitch("تشغيل صوت التنبيه", "sound_enabled", true))
        content.addView(makeSwitch("تشغيل الاهتزاز", "vibration_enabled", true))
        content.addView(makeSwitch("تشغيل فلاش الكاميرا", "flash_enabled", true))

        sensitivityLabel = heading("")
        content.addView(sensitivityLabel)
        val sensitivity = SeekBar(this).apply {
            max = 100
            progress = prefs.getInt("sensitivity", 50)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, value: Int, fromUser: Boolean) {
                    prefs.edit().putInt("sensitivity", value).apply()
                    sensitivityLabel.text = "حساسية التصفيق: ${sensitivityName(value)}"
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        content.addView(sensitivity)

        flashDurationLabel = heading("")
        content.addView(flashDurationLabel)
        val duration = SeekBar(this).apply {
            max = 14
            progress = (prefs.getInt("flash_duration", 5) - 1).coerceIn(0, 14)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, value: Int, fromUser: Boolean) {
                    val seconds = value + 1
                    prefs.edit().putInt("flash_duration", seconds).apply()
                    flashDurationLabel.text = "مدة الفلاش: $seconds ثوانٍ"
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        content.addView(duration)

        content.addView(heading("ملاحظة", 16f))
        content.addView(TextView(this).apply {
            text = "تُحفظ الإعدادات تلقائيًا. قد تحتاج بعض الهواتف إلى السماح للتطبيق بالعمل في الخلفية."
            textSize = 14f
        })

        val scroll = ScrollView(this)
        scroll.addView(content)
        setContentView(scroll)

        sensitivityLabel.text = "حساسية التصفيق: ${sensitivityName(sensitivity.progress)}"
        flashDurationLabel.text = "مدة الفلاش: ${duration.progress + 1} ثوانٍ"
    }

    private fun makeSwitch(label: String, key: String, defaultValue: Boolean): Switch {
        return Switch(this).apply {
            text = label
            textSize = 17f
            isChecked = prefs.getBoolean(key, defaultValue)
            setPadding(0, 8, 0, 8)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean(key, checked).apply()
            }
        }
    }

    private fun sensitivityName(value: Int): String = when {
        value < 25 -> "منخفضة"
        value < 70 -> "متوسطة"
        else -> "مرتفعة"
    }

    private fun startDetection() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 100)
            return
        }
        startForegroundService(Intent(this, ClapDetectionService::class.java))
        status.text = "البحث عن صوت التصفيق نشط"
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100 && grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startDetection()
        }
    }
}
