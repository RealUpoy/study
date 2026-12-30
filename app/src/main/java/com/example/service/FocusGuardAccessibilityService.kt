package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import com.example.FocusStudyApplication
import com.example.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Optional, privacy-preserving AccessibilityService that detects window transitions away
 * from Focus Study during an active session and guides the learner back.
 * Strictly ignores emergency dialers, telecom, System Settings, keyboards, and permission dialogs.
 */
class FocusGuardAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastRedirectAtMs = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val activeSessionId = FocusTimerForegroundService.activeSessionId ?: return
        val pkg = event.packageName?.toString() ?: return

        if (pkg == packageName) return
        if (FocusProtectionHelper.isEssentialOrSafePackage(pkg)) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastRedirectAtMs < REDIRECT_COOLDOWN_MS) return

        scope.launch {
            val app = applicationContext as? FocusStudyApplication ?: return@launch
            val prefs = app.container.preferencesRepository.preferences.first()
            if (!prefs.accessibilityGuardEnabled) return@launch
            if (FocusTimerForegroundService.activeSessionId == null) return@launch

            lastRedirectAtMs = SystemClock.elapsedRealtime()
            val intent = Intent(applicationContext, MainActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                )
                putExtra(FocusTimerForegroundService.EXTRA_SESSION_ID, activeSessionId)
            }
            runCatching { startActivity(intent) }
            if (prefs.overlayBannerEnabled) {
                FocusTimerForegroundService.showOverlayIfActive(applicationContext)
            }
        }
    }

    override fun onInterrupt() {
        // No persistent audio/speech feedback held.
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val REDIRECT_COOLDOWN_MS = 1800L
    }
}
