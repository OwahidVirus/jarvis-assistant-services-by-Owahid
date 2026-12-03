package com.owahid.jarvis

import android.app.Service
import android.content.Intent
import android.media.AudioAttributes
import android.os.IBinder
import android.util.Log
import androidx.core.content.ContextCompat.startForegroundService
import com.owahid.jarvis.backend.server.check_token
import com.owahid.jarvis.backend.server.health
import okhttp3.MediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class VoiceService : Service() {

    private val TAG = "VoiceService"
    private var foregroundId = 1001

    override fun onCreate() {
        super.onCreate()
        startForeground(foregroundId, createNotification())
        Log.d(TAG, "VoiceService started foreground")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Handle the intent if needed
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    private fun createNotification(): android.app.Notification {
        val channelId = "jarvis_voice_channel"
        val importance = android.app.NotificationManager.IMPORTANCE_LOW
        val channel = android.app.NotificationChannel(
            channelId,
            "Jarvis Voice",
            importance
        ).apply {
            setDescription("Jarvis voice assistant background service")
        }
        val manager = getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager
        manager.createNotificationChannel(channel)

        return android.app.Notification.Builder(this, channelId)
            .setContentTitle("Jarvis")
            .setContentText("Listening...")
            .setSmallIcon(android.R.drawable.ic_menu_mylocations)
            .setOngoing(true)
            .build()
    }

    companion object {
        fun start(self: android.content.Context) {
            startForegroundService(self, Intent(self, VoiceService::class.java))
        }
    }
}