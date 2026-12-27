package com.claptofindphone

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return

        val prefs = context.getSharedPreferences("clap_settings", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("auto_start_enabled", true)) return

        val hasAudioPermission = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

        // Android 14+ restricts starting a microphone foreground service from BOOT_COMPLETED.
        // Show a notification instead; tapping it opens the app and lets the user start listening.
        if (Build.VERSION.SDK_INT >= 34 || !hasAudioPermission) {
            showStartNotification(context)
            return
        }

        try {
            context.startForegroundService(
                Intent(context, ClapDetectionService::class.java)
            )
        } catch (_: Exception) {
            showStartNotification(context)
        }
    }

    private fun showStartNotification(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "clap_boot"
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                channelId,
                "التشغيل بعد إعادة تشغيل الهاتف",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            manager.createNotificationChannel(channel)
        }

        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED) return

        val openApp = Intent(context, MainActivity::class.java).apply {
            action = MainActivity.ACTION_START_FROM_BOOT
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 501, openApp,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("تطبيق اعثر على هاتفي")
            .setContentText("اضغط هنا لبدء الاستماع إلى التصفيق بعد إعادة تشغيل الهاتف")
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        manager.notify(502, notification)
    }
}