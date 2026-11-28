
package com.claptofindphone

import android.app.*
import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.media.AudioManager
import android.os.*
import android.hardware.camera2.CameraManager
import kotlin.math.abs

class ClapDetectionService : Service() {

    private var isListening = false
    private var recorder: AudioRecord? = null
    private var listenThread: Thread? = null
    private var lastClapTime = 0L
    private var clapCount = 0

    private var tone: ToneGenerator? = null
    private var cameraManager: CameraManager? = null
    private var cameraId: String? = null

    private val channelId = "clap_finder"

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        cameraManager =
            getSystemService(Context.CAMERA_SERVICE) as CameraManager
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        val notification = Notification.Builder(this, channelId)
            .setContentTitle("Clap To Find Phone")
            .setContentText("يستمع التطبيق إلى صوت التصفيق")
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setOngoing(true)
            .build()

        startForeground(1, notification)

        if (!isListening) {
            startListening()
        }

        return START_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                channelId,
                "Clap Finder",
                NotificationManager.IMPORTANCE_LOW
            )

            val manager =
                getSystemService(NotificationManager::class.java)

            manager.createNotificationChannel(channel)
        }
    }

    private fun startListening() {
        isListening = true

        listenThread = Thread {
            try {
                val sampleRate = 44100

                val bufferSize = AudioRecord.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )

                if (bufferSize <= 0) {
                    stopSelf()
                    return@Thread
                }

                recorder = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize * 2
                )

                if (recorder?.state != AudioRecord.STATE_INITIALIZED) {
                    stopSelf()
                    return@Thread
                }

                val buffer = ShortArray(bufferSize)

                recorder?.startRecording()

                while (isListening) {
                    val read = recorder?.read(
                        buffer, 0, buffer.size
                    ) ?: -1

                    if (read > 0) {
                        var maxAmplitude = 0

                        for (i in 0 until read) {
                            maxAmplitude = maxOf(
                                maxAmplitude,
                                abs(buffer[i].toInt())
                            )
                        }

                        if (maxAmplitude > 15000) {
                            detectClap()
                        }
                    }
                }

            } catch (e: Exception) {
                stopSelf()
            }
        }

        listenThread?.start()
    }

    private fun detectClap() {
        val now = System.currentTimeMillis()

        if (now - lastClapTime < 350) return

        lastClapTime = now

        clapCount++

        if (clapCount >= 2) {
            clapCount = 0
            activateAlarm()
        }

        Handler(Looper.getMainLooper()).postDelayed({
            clapCount = 0
        }, 1200)
    }

    private fun activateAlarm() {
        try {
            tone?.release()

            tone = ToneGenerator(
                AudioManager.STREAM_ALARM,
                100
            )

            tone?.startTone(
                ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD,
                5000
            )

            val vibrator =
                getSystemService(Context.VIBRATOR_SERVICE)
                    as Vibrator

            if (Build.VERSION.SDK_INT >= 26) {
                vibrator.vibrate(
                    VibrationEffect.createWaveform(
                        longArrayOf(0, 500, 300, 500, 300, 500),
                        -1
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(1500)
            }

            toggleFlash()

        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun toggleFlash() {
        try {
            val manager = cameraManager ?: return

            if (cameraId == null) {
                cameraId = manager.cameraIdList.firstOrNull {
                    manager.getCameraCharacteristics(it)
                        .get(
                            android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE
                        ) == true
                }
            }

            val id = cameraId ?: return

            manager.setTorchMode(id, true)

            Handler(Looper.getMainLooper()).postDelayed({
                try {
                    manager.setTorchMode(id, false)
                } catch (_: Exception) {
                }
            }, 5000)

        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onDestroy() {
        isListening = false

        try {
            recorder?.stop()
            recorder?.release()
        } catch (_: Exception) {
        }

        recorder = null

        try {
            tone?.release()
            cameraId?.let {
                cameraManager?.setTorchMode(it, false)
            }
        } catch (_: Exception) {
        }

        tone = null

        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = null
}
