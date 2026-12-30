package com.example.service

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
import androidx.core.app.NotificationCompat
import com.example.FocusStudyApplication
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground Service managing active study session timing, persistent notification,
 * periodic Room elapsed-time checkpoints, and optional return-to-study overlay state.
 */
class FocusTimerForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var timerJob: Job? = null
    private var currentSessionId: String? = null
    private lateinit var overlay: ReturnToStudyOverlay

    override fun onCreate() {
        super.onCreate()
        overlay = ReturnToStudyOverlay(this)
        ensureNotificationChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                overlay.hide()
                timerJob?.cancel()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SHOW_OVERLAY -> {
                val sid = currentSessionId ?: intent.getStringExtra(EXTRA_SESSION_ID)
                if (!sid.isNullOrBlank()) {
                    overlay.show(sid)
                }
                return START_STICKY
            }
            ACTION_HIDE_OVERLAY -> {
                overlay.hide()
                return START_STICKY
            }
            else -> {
                val sessionId = intent?.getStringExtra(EXTRA_SESSION_ID)
                if (sessionId.isNullOrBlank()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                currentSessionId = sessionId
                activeSessionId = sessionId
                startForegroundSafe(buildNotification(sessionId, elapsedText = "00:00"))
                startTicker(sessionId)
                return START_STICKY
            }
        }
    }

    private fun startForegroundSafe(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startTicker(sessionId: String) {
        timerJob?.cancel()
        val app = applicationContext as FocusStudyApplication
        val repo = app.container.repository
        timerJob = serviceScope.launch {
            val session = repo.getSessionById(sessionId)
            var elapsed = session?.elapsedSeconds ?: 0L
            val nm = getSystemService(NotificationManager::class.java)
            while (isActive) {
                delay(1000L)
                elapsed += 1L
                if (elapsed % 5L == 0L) {
                    repo.updateSessionElapsed(sessionId, elapsed)
                }
                if (elapsed % 10L == 0L) {
                    val formatted = formatElapsed(elapsed)
                    nm?.notify(NOTIFICATION_ID, buildNotification(sessionId, formatted))
                }
            }
        }
    }

    private fun buildNotification(sessionId: String, elapsedText: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_SESSION_ID, sessionId)
        }
        val pi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("${getString(R.string.focus_service_notification_title)} • $elapsedText")
            .setContentText(getString(R.string.focus_service_notification_text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(pi)
            .build()
    }

    override fun onDestroy() {
        overlay.hide()
        timerJob?.cancel()
        serviceScope.cancel()
        if (activeSessionId == currentSessionId) {
            activeSessionId = null
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun formatElapsed(totalSeconds: Long): String {
        val mins = totalSeconds / 60
        val secs = totalSeconds % 60
        return "%02d:%02d".format(mins, secs)
    }

    companion object {
        const val CHANNEL_ID = "focus_study_active_session"
        const val NOTIFICATION_ID = 4101
        const val RECOVERY_NOTIFICATION_ID = 4102
        const val EXTRA_SESSION_ID = "extra_session_id"
        const val EXTRA_OPEN_EMERGENCY = "extra_open_emergency"
        const val ACTION_START = "com.example.focusstudy.ACTION_START"
        const val ACTION_STOP = "com.example.focusstudy.ACTION_STOP"
        const val ACTION_SHOW_OVERLAY = "com.example.focusstudy.ACTION_SHOW_OVERLAY"
        const val ACTION_HIDE_OVERLAY = "com.example.focusstudy.ACTION_HIDE_OVERLAY"

        @Volatile
        var activeSessionId: String? = null

        @Volatile
        var isAppInForeground: Boolean = false

        fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(NotificationManager::class.java) ?: return
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.focus_service_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = context.getString(R.string.focus_service_channel_desc)
                }
                nm.createNotificationChannel(channel)
            }
        }

        fun start(context: Context, sessionId: String) {
            val intent = Intent(context, FocusTimerForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_SESSION_ID, sessionId)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            activeSessionId = null
            val intent = Intent(context, FocusTimerForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }

        fun showOverlayIfActive(context: Context) {
            val sid = activeSessionId ?: return
            val intent = Intent(context, FocusTimerForegroundService::class.java).apply {
                action = ACTION_SHOW_OVERLAY
                putExtra(EXTRA_SESSION_ID, sid)
            }
            runCatching { context.startService(intent) }
        }

        fun hideOverlay(context: Context) {
            val intent = Intent(context, FocusTimerForegroundService::class.java).apply {
                action = ACTION_HIDE_OVERLAY
            }
            runCatching { context.startService(intent) }
        }
    }
}
