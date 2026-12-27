package com.claptofindphone

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Vibrator
import android.content.Context
import android.os.Build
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
    private lateinit var selectedSoundLabel: TextView
    private var previewRingtone: Ringtone? = null
    private val handler = Handler(Looper.getMainLooper())

    companion object {
        const val ACTION_START_FROM_BOOT = "com.claptofindphone.START_FROM_BOOT"
        private const val REQUEST_ALARM_SOUND = 200
        private const val REQUEST_AUDIO_PERMISSION = 100
        private const val SOUND_URI_KEY = "alarm_sound_uri"
        private const val BG = 0xFFF3F6FB.toInt()
        private const val NAVY = 0xFF172B4D.toInt()
        private const val BLUE = 0xFF2563EB.toInt()
        private const val MUTED = 0xFF64748B.toInt()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 300)
        }
        if (intent?.action == ACTION_START_FROM_BOOT) {
            handler.post { startDetection() }
        }
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(24))
            setBackgroundColor(BG)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(22))
            background = rounded(0xFF1D4ED8.toInt(), 24)
        }
        header.addView(label("👏 اعثر على هاتفي", 27f, Color.WHITE, true))
        header.addView(label("صفّق مرتين وسيصدر هاتفك تنبيهًا ليسهل العثور عليه.", 14f, 0xFFE0EAFF.toInt()))
        root.addView(header, matchWrap())

        status = label("● متوقف — اضغط تشغيل لبدء الاستماع", 14f, NAVY, true)
        status.setPadding(dp(4), dp(16), dp(4), dp(8))
        root.addView(status)

        val actions = card("التحكم السريع", "ابدأ البحث أو أوقفه في أي وقت.")
        actions.addView(actionButton("▶  تشغيل البحث بالتصفيق", BLUE) { startDetection() })
        actions.addView(actionButton("■  إيقاف البحث", 0xFF475569.toInt()) {
            stopService(Intent(this, ClapDetectionService::class.java))
            status.text = "● متوقف — تم إيقاف البحث"
        })
        actions.addView(makeSwitch(
            "التشغيل بعد إعادة تشغيل الهاتف",
            "auto_start_enabled",
            true
        ))
        root.addView(actions, weightedCardParams())

        val soundCard = card("🔔  صوت التنبيه", "اختر النغمة التي تريد سماعها عند العثور على الهاتف.")
        selectedSoundLabel = label("الصوت الحالي: الصوت الافتراضي", 14f, NAVY)
        selectedSoundLabel.setPadding(0, dp(4), 0, dp(8))
        soundCard.addView(selectedSoundLabel)
        soundCard.addView(actionButton("اختيار صوت التنبيه", BLUE) { chooseAlarmSound() })
        soundCard.addView(actionButton("▶  تجربة الصوت", 0xFF0F766E.toInt()) { previewAlarmSound() })
        soundCard.addView(actionButton("استخدام الصوت الافتراضي", 0xFF64748B.toInt()) {
            prefs.edit().remove(SOUND_URI_KEY).apply()
            updateSelectedSoundLabel()
        })
        soundCard.addView(makeSwitch("تشغيل صوت التنبيه", "sound_enabled", true))
        root.addView(soundCard, weightedCardParams())
        updateSelectedSoundLabel()

        val alertCard = card("⚡  وسائل التنبيه", "فعّل الوسائل التي تساعدك على ملاحظة الهاتف.")
        alertCard.addView(makeSwitch("الاهتزاز", "vibration_enabled", true))
        alertCard.addView(makeSwitch("فلاش الكاميرا", "flash_enabled", true))
        root.addView(alertCard, weightedCardParams())

        val advanced = card("🎚️  الإعدادات المتقدمة", "اضبط حساسية اكتشاف التصفيق ومدة تشغيل الفلاش.")
        sensitivityLabel = label("", 14f, NAVY, true)
        advanced.addView(sensitivityLabel)
        val sensitivity = SeekBar(this).apply {
            max = 100
            progress = prefs.getInt("sensitivity", 50).coerceIn(0, 100)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, value: Int, fromUser: Boolean) {
                    prefs.edit().putInt("sensitivity", value).apply()
                    sensitivityLabel.text = "حساسية التصفيق: ${sensitivityName(value)}"
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        advanced.addView(sensitivity, matchWrap())

        flashDurationLabel = label("", 14f, NAVY, true)
        flashDurationLabel.setPadding(0, dp(14), 0, 0)
        advanced.addView(flashDurationLabel)
        val duration = SeekBar(this).apply {
            max = 14
            progress = (prefs.getInt("flash_duration", 5) - 1).coerceIn(0, 14)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, value: Int, fromUser: Boolean) {
                    val seconds = value + 1
                    prefs.edit().putInt("flash_duration", seconds).apply()
                    flashDurationLabel.text = "مدة الفلاش: $seconds ثانية"
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        advanced.addView(duration, matchWrap())
        advanced.addView(actionButton("إعادة الإعدادات إلى الوضع الافتراضي", 0xFFB45309.toInt()) {
            prefs.edit().clear().apply()
            previewRingtone?.stop()
            buildScreen()
        })
        root.addView(advanced, weightedCardParams())

        val help = card("💡  طريقة الاستخدام", "١. اضغط تشغيل البحث بالتصفيق.\n٢. اترك التطبيق يستمع في الخلفية.\n٣. صفّق مرتين متتاليتين ليصدر الهاتف التنبيه.")
        root.addView(help, weightedCardParams())

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        }
        setContentView(scroll)
        sensitivityLabel.text = "حساسية التصفيق: ${sensitivityName(sensitivity.progress)}"
        flashDurationLabel.text = "مدة الفلاش: ${duration.progress + 1} ثانية"
    }

    private fun card(title: String, subtitle: String): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = rounded(Color.WHITE, 20, 0xFFE2E8F0.toInt())
        }
        box.addView(label(title, 18f, NAVY, true))
        val description = label(subtitle, 13f, MUTED)
        description.setPadding(0, dp(5), 0, dp(12))
        box.addView(description)
        return box
    }

    private fun actionButton(text: String, color: Int, action: () -> Unit): Button =
        Button(this).apply {
            this.text = text
            textSize = 14f
            isAllCaps = false
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(color)
            setPadding(dp(10), dp(7), dp(10), dp(7))
            setOnClickListener { action() }
        }

    private fun makeSwitch(title: String, key: String, defaultValue: Boolean): Switch =
        Switch(this).apply {
            text = title
            textSize = 15f
            setTextColor(NAVY)
            isChecked = prefs.getBoolean(key, defaultValue)
            setPadding(0, dp(7), 0, dp(7))
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean(key, checked).apply()
            }
        }

    private fun label(text: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

    private fun rounded(color: Int, radius: Int, stroke: Int? = null) =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (stroke != null) setStroke(dp(1), stroke)
        }

    private fun matchWrap() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    )

    private fun weightedCardParams() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = dp(12) }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun chooseAlarmSound() {
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "اختر صوت التنبيه")
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            val current = prefs.getString(SOUND_URI_KEY, null)?.let { Uri.parse(it) }
            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                current ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
        }
        try {
            startActivityForResult(intent, REQUEST_ALARM_SOUND)
        } catch (_: Exception) {
            status.text = "تعذر فتح قائمة نغمات الجهاز"
        }
    }

    private fun previewAlarmSound() {
        try {
            previewRingtone?.stop()
            val uri = prefs.getString(SOUND_URI_KEY, null)?.let { Uri.parse(it) }
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            val ringtone = RingtoneManager.getRingtone(this, uri)
                ?: throw IllegalStateException("No ringtone")
            previewRingtone = ringtone
            ringtone.play()
            handler.postDelayed({ try { ringtone.stop() } catch (_: Exception) {} }, 3000L)
        } catch (_: Exception) {
            status.text = "تعذر تشغيل معاينة الصوت"
        }
    }

    @Deprecated("Deprecated in Android, retained for compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_ALARM_SOUND && resultCode == Activity.RESULT_OK) {
            val uri = data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            if (uri != null) prefs.edit().putString(SOUND_URI_KEY, uri.toString()).apply()
            else prefs.edit().remove(SOUND_URI_KEY).apply()
            updateSelectedSoundLabel()
        }
    }

    private fun updateSelectedSoundLabel() {
        val uri = prefs.getString(SOUND_URI_KEY, null)?.let { Uri.parse(it) }
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        val title = try { RingtoneManager.getRingtone(this, uri)?.getTitle(this) } catch (_: Exception) { null }
        selectedSoundLabel.text = "الصوت الحالي: ${title ?: "الصوت الافتراضي"}"
    }

    private fun sensitivityName(value: Int): String = when {
        value < 25 -> "منخفضة"
        value < 70 -> "متوسطة"
        else -> "مرتفعة"
    }

    private fun startDetection() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_AUDIO_PERMISSION)
            return
        }
        startForegroundService(Intent(this, ClapDetectionService::class.java))
        status.text = "● نشط — التطبيق يستمع إلى التصفيق"
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_AUDIO_PERMISSION && grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED) startDetection()
    }

    override fun onDestroy() {
        previewRingtone?.stop()
        super.onDestroy()
    }
}