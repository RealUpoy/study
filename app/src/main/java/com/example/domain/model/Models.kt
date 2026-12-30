package com.example.domain.model

enum class Difficulty { EASY, MEDIUM, HARD }

enum class QuestionType { CONCEPTUAL, DESCRIPTIVE, SHORT_ANSWER, MCQ }

enum class SelectionMode { RANDOM, SEQUENTIAL }

enum class RetryPolicy { RESET_STREAK, REPEAT_QUESTION, KEEP_STREAK_NEW_QUESTION }

enum class SessionStatus { CONFIGURED, ACTIVE, UNLOCKING, COMPLETED, EMERGENCY_EXIT }

enum class EvaluationMode { OFFLINE_DETERMINISTIC, ONLINE_AI }

enum class RubricSource { AI, BASIC_LOCAL }

enum class SyncStatus { LOCAL_ONLY, PENDING_SYNC, SYNCED, ERROR }

enum class ProviderType(val displayName: String, val defaultBaseUrl: String, val defaultModel: String) {
    GEMINI_REST(
        displayName = "Google Gemini (REST)",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta/",
        defaultModel = "gemini-2.0-flash",
    ),
    OPENAI_COMPATIBLE(
        displayName = "OpenAI-Compatible",
        defaultBaseUrl = "https://api.openai.com/v1/",
        defaultModel = "gpt-4o-mini",
    ),
    GROQ_FREE_TIER(
        displayName = "Groq (OpenAI-Compatible)",
        defaultBaseUrl = "https://api.groq.com/openai/v1/",
        defaultModel = "llama-3.3-70b-versatile",
    ),
    CUSTOM(
        displayName = "Custom Endpoint",
        defaultBaseUrl = "",
        defaultModel = "",
    ),
}

enum class PdfExtractionStatus { PENDING, READY, EMPTY_OR_SCANNED, FAILED }

data class EvaluationRubricData(
    val requiredConcepts: List<String> = emptyList(),
    val acceptedAlternatives: List<String> = emptyList(),
    val commonMistakes: List<String> = emptyList(),
    val rubricCriteria: List<String> = emptyList(),
    val minimumScore: Double = 0.72,
    val language: String = "en",
    val rubricSource: RubricSource = RubricSource.BASIC_LOCAL,
)

data class EvaluationResult(
    val isCorrect: Boolean,
    val score: Double,
    val evaluationMode: EvaluationMode,
    val matchedConcepts: List<String> = emptyList(),
    val missingConcepts: List<String> = emptyList(),
    val mistakesDetected: List<String> = emptyList(),
    val feedback: String = "",
)

data class GeneratedQuestionDraft(
    val prompt: String,
    val referenceAnswer: String,
    val chapter: String,
    val difficulty: Difficulty,
    val questionType: QuestionType,
    val mcqOptions: List<String> = emptyList(),
    val correctOptionIndex: Int = -1,
    val requiredConcepts: List<String> = emptyList(),
    val acceptedAlternatives: List<String> = emptyList(),
    val commonMistakes: List<String> = emptyList(),
    val rubricCriteria: List<String> = emptyList(),
    val minimumScore: Double = 0.72,
    val selected: Boolean = true,
)

data class PdfExtractionResult(
    val pageCount: Int,
    val extractedText: String,
    val status: PdfExtractionStatus,
    val errorMessage: String? = null,
    val pageTexts: List<String> = emptyList(),
)
