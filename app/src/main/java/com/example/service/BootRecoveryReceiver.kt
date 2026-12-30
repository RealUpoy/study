package com.example.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.example.FocusStudyApplication
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Recovers interrupted active focus sessions after device reboot or app update.
 * Complies with Android 12+ background FGS restrictions by posting a sticky recovery notification
 * that immediately restores the active focus screen when tapped.
 */
class BootRecoveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as? FocusStudyApplication ?: return@launch
                val active = app.container.repository.getActiveSession() ?: return@launch
                FocusTimerForegroundService.ensureNotificationChannel(context)
                val openIntent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(FocusTimerForegroundService.EXTRA_SESSION_ID, active.id)
                }
                val pi = PendingIntent.getActivity(
                    context,
                    1,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val notif = NotificationCompat.Builder(context, FocusTimerForegroundService.CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_launcher_foreground)
                    .setContentTitle(context.getString(R.string.focus_recovery_notification_title))
                    .setContentText(context.getString(R.string.focus_recovery_notification_text))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(pi)
                    .build()
                val nm = context.getSystemService(NotificationManager::class.java)
                nm?.notify(FocusTimerForegroundService.RECOVERY_NOTIFICATION_ID, notif)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
