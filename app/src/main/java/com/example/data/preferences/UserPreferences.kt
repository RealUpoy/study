package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.i18n.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.focusPrefsDataStore by preferencesDataStore(name = "focus_study_prefs")

data class FocusUserPrefs(
    val language: AppLanguage = AppLanguage.EN,
    val onboardingCompleted: Boolean = false,
    val defaultPassThreshold: Double = 0.70,
    val useOnlineAiEvaluation: Boolean = false,
    val immersiveModeEnabled: Boolean = true,
    val overlayBannerEnabled: Boolean = false,
    val accessibilityGuardEnabled: Boolean = false,
    val backendBaseUrl: String = "",
    val emergencyHoldSeconds: Int = 3,
    val activeFocusSessionId: String? = null,
)

class UserPreferencesRepository(private val context: Context) {

    val preferences: Flow<FocusUserPrefs> = context.focusPrefsDataStore.data.map { prefs ->
        FocusUserPrefs(
            language = AppLanguage.fromCode(prefs[KEY_LANGUAGE]),
            onboardingCompleted = prefs[KEY_ONBOARDING_DONE] ?: false,
            defaultPassThreshold = prefs[KEY_PASS_THRESHOLD] ?: 0.70,
            useOnlineAiEvaluation = prefs[KEY_ONLINE_AI_EVAL] ?: false,
            immersiveModeEnabled = prefs[KEY_IMMERSIVE] ?: true,
            overlayBannerEnabled = prefs[KEY_OVERLAY] ?: false,
            accessibilityGuardEnabled = prefs[KEY_ACCESSIBILITY_GUARD] ?: false,
            backendBaseUrl = prefs[KEY_BACKEND_URL] ?: "",
            emergencyHoldSeconds = prefs[KEY_EMERGENCY_HOLD_SEC] ?: 3,
            activeFocusSessionId = prefs[KEY_ACTIVE_SESSION_ID]?.takeIf { it.isNotBlank() },
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.focusPrefsDataStore.edit { it[KEY_LANGUAGE] = language.code }
    }

    suspend fun setOnboardingCompleted(done: Boolean) {
        context.focusPrefsDataStore.edit { it[KEY_ONBOARDING_DONE] = done }
    }

    suspend fun setPassThreshold(value: Double) {
        context.focusPrefsDataStore.edit { it[KEY_PASS_THRESHOLD] = value.coerceIn(0.4, 0.95) }
    }

    suspend fun setUseOnlineAiEvaluation(enabled: Boolean) {
        context.focusPrefsDataStore.edit { it[KEY_ONLINE_AI_EVAL] = enabled }
    }

    suspend fun setImmersiveModeEnabled(enabled: Boolean) {
        context.focusPrefsDataStore.edit { it[KEY_IMMERSIVE] = enabled }
    }

    suspend fun setOverlayBannerEnabled(enabled: Boolean) {
        context.focusPrefsDataStore.edit { it[KEY_OVERLAY] = enabled }
    }

    suspend fun setAccessibilityGuardEnabled(enabled: Boolean) {
        context.focusPrefsDataStore.edit { it[KEY_ACCESSIBILITY_GUARD] = enabled }
    }

    suspend fun setBackendBaseUrl(url: String) {
        context.focusPrefsDataStore.edit { it[KEY_BACKEND_URL] = url.trim() }
    }

    suspend fun setActiveFocusSessionId(sessionId: String?) {
        context.focusPrefsDataStore.edit {
            it[KEY_ACTIVE_SESSION_ID] = sessionId.orEmpty()
        }
    }

    companion object {
        private val KEY_LANGUAGE = stringPreferencesKey("language")
        private val KEY_ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        private val KEY_PASS_THRESHOLD = doublePreferencesKey("pass_threshold")
        private val KEY_ONLINE_AI_EVAL = booleanPreferencesKey("online_ai_eval")
        private val KEY_IMMERSIVE = booleanPreferencesKey("immersive_mode")
        private val KEY_OVERLAY = booleanPreferencesKey("overlay_banner")
        private val KEY_ACCESSIBILITY_GUARD = booleanPreferencesKey("accessibility_guard")
        private val KEY_BACKEND_URL = stringPreferencesKey("backend_base_url")
        private val KEY_EMERGENCY_HOLD_SEC = intPreferencesKey("emergency_hold_sec")
        private val KEY_ACTIVE_SESSION_ID = stringPreferencesKey("active_focus_session_id")
    }
}
