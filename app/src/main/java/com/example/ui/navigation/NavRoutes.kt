package com.example.ui.navigation

object NavRoutes {
    const val SPLASH = "splash"
    const val ONBOARDING = "onboarding"
    const val PERMISSIONS = "permissions"
    const val DASHBOARD = "dashboard"
    const val LIBRARY = "library?tab={tab}&subjectId={subjectId}"
    const val MANUAL_QUESTION = "manual_question?subjectId={subjectId}&bankId={bankId}&questionId={questionId}"
    const val PDF_IMPORT = "pdf_import"
    const val AI_GENERATION = "ai_generation?pdfId={pdfId}"
    const val SESSION_CONFIG = "session_config?subjectId={subjectId}&bankId={bankId}"
    const val FOCUS_MODE = "focus_mode/{sessionId}"
    const val UNLOCK_CHALLENGE = "unlock_challenge/{sessionId}"
    const val HISTORY = "history"
    const val STATISTICS = "statistics"
    const val SETTINGS = "settings"

    const val LIBRARY_ROOT = "library"

    fun library(tab: Int = 0, subjectId: String? = null): String {
        val params = buildList {
            add("tab=$tab")
            if (!subjectId.isNullOrBlank()) add("subjectId=$subjectId")
        }
        return "library?${params.joinToString("&")}"
    }

    fun manualQuestion(subjectId: String? = null, bankId: String? = null, questionId: String? = null): String {
        val params = buildList {
            if (!subjectId.isNullOrBlank()) add("subjectId=$subjectId")
            if (!bankId.isNullOrBlank()) add("bankId=$bankId")
            if (!questionId.isNullOrBlank()) add("questionId=$questionId")
        }
        return if (params.isEmpty()) "manual_question" else "manual_question?${params.joinToString("&")}"
    }

    fun aiGeneration(pdfId: String): String = "ai_generation?pdfId=$pdfId"

    fun sessionConfig(subjectId: String? = null, bankId: String? = null): String {
        val params = buildList {
            if (!subjectId.isNullOrBlank()) add("subjectId=$subjectId")
            if (!bankId.isNullOrBlank()) add("bankId=$bankId")
        }
        return if (params.isEmpty()) "session_config" else "session_config?${params.joinToString("&")}"
    }

    fun focusMode(sessionId: String): String = "focus_mode/$sessionId"
    fun unlockChallenge(sessionId: String): String = "unlock_challenge/$sessionId"
}
