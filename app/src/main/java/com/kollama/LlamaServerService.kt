package com.kollama

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import java.io.File

/**
 * Foreground service that runs the llama-server process. Foreground + wake lock keep it
 * alive against Boox's aggressive background-app killing while you read.
 */
class LlamaServerService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopServer()
                return START_NOT_STICKY
            }
            else -> startServer(intent)
        }
        return START_STICKY
    }

    private fun startServer(intent: Intent?) {
        val port = intent?.getIntExtra(EXTRA_PORT, 8080) ?: 8080
        createChannel()
        startForegroundCompat(buildNotification("Starting server…"))
        acquireWakeLock()

        val modelPath = intent?.getStringExtra(EXTRA_MODEL)
        if (modelPath == null) {
            stopServer()
            return
        }
        val ctx = intent.getIntExtra(EXTRA_CTX, 4096)
        val threads = intent.getIntExtra(EXTRA_THREADS, PreferenceHelper.defaultThreads())
        LlamaServer.start(this, File(modelPath), port, ctx, threads)

        // When the process dies (crash, OOM, manual kill), tear the service down.
        Thread {
            while (LlamaServer.isAlive) {
                try {
                    Thread.sleep(1000)
                } catch (_: InterruptedException) {
                    break
                }
            }
            stopServer()
        }.apply { isDaemon = true }.start()
    }

    private fun stopServer() {
        LlamaServer.stop()
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startForegroundCompat(n: Notification) {
        val type = if (Build.VERSION.SDK_INT >= 34)
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIF_ID, n, type)
    }

    private fun buildNotification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, LlamaServerService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_server)
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(0, getString(R.string.stop), stop)
            .build()
    }

    private fun createChannel() {
        val mgr = getSystemService(NotificationManager::class.java)
        if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
            mgr.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notif_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                )
            )
        }
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "KoLlama::server").also {
            it.setReferenceCounted(false)
            it.acquire(6 * 60 * 60 * 1000L) // safety cap: 6h
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    override fun onDestroy() {
        LlamaServer.stop()
        releaseWakeLock()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.kollama.action.START"
        const val ACTION_STOP = "com.kollama.action.STOP"
        const val EXTRA_MODEL = "model_path"
        const val EXTRA_PORT = "port"
        const val EXTRA_CTX = "ctx"
        const val EXTRA_THREADS = "threads"
        private const val CHANNEL_ID = "kollama_server"
        private const val NOTIF_ID = 1
    }
}
