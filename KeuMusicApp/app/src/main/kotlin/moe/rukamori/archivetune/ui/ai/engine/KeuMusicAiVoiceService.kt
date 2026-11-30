/*
 * KeuMusic (2026) | Modified work by MuwMix
 * Voice runtime service architecture adapted from the MIT-licensed Jarvis Android project.
 * KeuMusic keeps its bundled multilingual Whisper model and official ElevenLabs voice.
 */
package moe.rukamori.archivetune.ui.ai.engine

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Owns microphone capture independently of the hologram's Compose lifecycle.
 * This lets the Portuguese offline recognizer keep running when the screen is locked
 * or the user navigates away from the AI overlay.
 */
class KeuMusicAiVoiceService : Service() {
    private lateinit var speechEngine: KeuOfflineSpeechEngine
    private val outputReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: Intent?) {
            if (intent?.action == ACTION_OUTPUT_ACTIVE) {
                speechEngine.setOutputActive(intent.getBooleanExtra(EXTRA_OUTPUT_ACTIVE, false))
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        speechEngine = KeuOfflineSpeechEngine(applicationContext)
        ContextCompat.registerReceiver(
            this,
            outputReceiver,
            IntentFilter(ACTION_OUTPUT_ACTIVE),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startListening(startId)
            ACTION_STOP -> {
                speechEngine.stop()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startListening(startId: Int) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            stopSelf(startId)
            return
        }

        val notification = buildNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (error: SecurityException) {
            sendBroadcast(
                Intent(ACTION_STATUS)
                    .setPackage(packageName)
                    .putExtra(EXTRA_TEXT, "O Android bloqueou o serviço de microfone. Abra o KeuMusic e autorize a escuta novamente."),
            )
            stopSelf(startId)
            return
        }

        speechEngine.setOutputActive(
            getSharedPreferences("keumusic_ai_runtime", MODE_PRIVATE)
                .getBoolean("voice_output_active", false),
        )
        speechEngine.start(
            status = { status ->
                sendBroadcast(
                    Intent(ACTION_STATUS)
                        .setPackage(packageName)
                        .putExtra(EXTRA_TEXT, status),
                )
            },
            transcript = { transcript ->
                sendBroadcast(
                    Intent(ACTION_TRANSCRIPT)
                        .setPackage(packageName)
                        .putExtra(EXTRA_TEXT, transcript),
                )
            },
        )
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("KeuMusic IA")
            .setContentText("Keu está ouvindo em português.")
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Escuta do KeuMusic IA",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Mostra quando o Keu está ouvindo comandos de voz."
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        runCatching { unregisterReceiver(outputReceiver) }
        if (::speechEngine.isInitialized) speechEngine.release()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "moe.rukamori.archivetune.ai.voice.START"
        const val ACTION_STOP = "moe.rukamori.archivetune.ai.voice.STOP"
        const val ACTION_OUTPUT_ACTIVE = "moe.rukamori.archivetune.ai.voice.OUTPUT_ACTIVE"
        const val ACTION_STATUS = "moe.rukamori.archivetune.ai.voice.STATUS"
        const val ACTION_TRANSCRIPT = "moe.rukamori.archivetune.ai.voice.TRANSCRIPT"
        const val EXTRA_OUTPUT_ACTIVE = "output_active"
        const val EXTRA_TEXT = "text"

        private const val CHANNEL_ID = "keumusic_ai_voice"
        private const val NOTIFICATION_ID = 7314
    }
}
