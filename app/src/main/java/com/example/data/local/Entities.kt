package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.Difficulty
import com.example.domain.model.EvaluationMode
import com.example.domain.model.PdfExtractionStatus
import com.example.domain.model.ProviderType
import com.example.domain.model.QuestionType
import com.example.domain.model.RetryPolicy
import com.example.domain.model.RubricSource
import com.example.domain.model.SelectionMode
import com.example.domain.model.SessionStatus
import com.example.domain.model.SyncStatus

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: String = "local_user",
    val displayName: String = "Learner",
    val email: String? = null,
    val preferredLanguage: String = "en",
    val lastSyncedAt: Long? = null,
)

@Entity(
    tableName = "subjects",
    indices = [Index("syncStatus"), Index("nameEn")],
)
data class SubjectEntity(
    @PrimaryKey val id: String,
    val nameEn: String,
    val nameFa: String = "",
    val description: String = "",
    val colorHex: String = "#D49A4A",
    val iconName: String = "menu_book",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING_SYNC.name,
)

@Entity(
    tableName = "study_materials",
    foreignKeys = [
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("subjectId")],
)
data class StudyMaterialEntity(
    @PrimaryKey val id: String,
    val subjectId: String?,
    val title: String,
    val type: String = "PDF",
    val createdAt: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING_SYNC.name,
)

@Entity(
    tableName = "pdf_documents",
    foreignKeys = [
        ForeignKey(
            entity = StudyMaterialEntity::class,
            parentColumns = ["id"],
            childColumns = ["materialId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("materialId")],
)
data class PdfDocumentEntity(
    @PrimaryKey val id: String,
    val materialId: String,
    val displayName: String,
    val contentUri: String,
    val pageCount: Int = 0,
    val extractedStatus: String = PdfExtractionStatus.PENDING.name,
    val extractedTextPath: String? = null,
    val previewSnippet: String = "",
    val checksum: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "question_banks",
    foreignKeys = [
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("subjectId"), Index("syncStatus")],
)
data class QuestionBankEntity(
    @PrimaryKey val id: String,
    val subjectId: String,
    val title: String,
    val chapter: String = "",
    val description: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING_SYNC.name,
)

@Entity(
    tableName = "questions",
    foreignKeys = [
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = QuestionBankEntity::class,
            parentColumns = ["id"],
            childColumns = ["bankId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("subjectId"),
        Index("bankId"),
        Index(value = ["subjectId", "difficulty"]),
        Index(value = ["bankId", "difficulty"]),
        Index("syncStatus"),
    ],
)
data class QuestionEntity(
    @PrimaryKey val id: String,
    val subjectId: String,
    val bankId: String,
    val prompt: String,
    val referenceAnswer: String,
    val chapter: String = "",
    val topic: String = "",
    val difficulty: String = Difficulty.MEDIUM.name,
    val questionType: String = QuestionType.SHORT_ANSWER.name,
    val mcqOptionsJson: String = "[]",
    val correctOptionIndex: Int = -1,
    val alternativeAnswersJson: String = "[]",
    val requiredConceptsJson: String = "[]",
    val sourceType: String = "MANUAL",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING_SYNC.name,
)

@Entity(
    tableName = "evaluation_rubrics",
    foreignKeys = [
        ForeignKey(
            entity = QuestionEntity::class,
            parentColumns = ["id"],
            childColumns = ["questionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["questionId"], unique = true)],
)
data class EvaluationRubricEntity(
    @PrimaryKey val id: String,
    val questionId: String,
    val requiredConceptsJson: String = "[]",
    val acceptedAlternativesJson: String = "[]",
    val commonMistakesJson: String = "[]",
    val rubricCriteriaJson: String = "[]",
    val minimumScore: Double = 0.72,
    val language: String = "en",
    val rubricSource: String = RubricSource.BASIC_LOCAL.name,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "study_sessions",
    foreignKeys = [
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = QuestionBankEntity::class,
            parentColumns = ["id"],
            childColumns = ["bankId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("status"), Index("subjectId"), Index("bankId"), Index("startedAt")],
)
data class StudySessionEntity(
    @PrimaryKey val id: String,
    val subjectId: String?,
    val bankId: String?,
    val bankTitleSnapshot: String = "",
    val subjectNameSnapshot: String = "",
    val status: String = SessionStatus.CONFIGURED.name,
    val targetDurationMinutes: Int = 25,
    val allowedQuestionType: String = "ALL",
    val requiredConsecutiveCorrect: Int = 3,
    val currentConsecutiveCorrect: Int = 0,
    val selectionMode: String = SelectionMode.RANDOM.name,
    val retryPolicy: String = RetryPolicy.RESET_STREAK.name,
    val startedAt: Long = System.currentTimeMillis(),
    val endedAt: Long? = null,
    val elapsedSeconds: Long = 0L,
    val activeQuestionCursor: Int = 0,
    val activeQuestionOrderJson: String = "[]",
    val syncStatus: String = SyncStatus.PENDING_SYNC.name,
)

@Entity(
    tableName = "session_answers",
    foreignKeys = [
        ForeignKey(
            entity = StudySessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = QuestionEntity::class,
            parentColumns = ["id"],
            childColumns = ["questionId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("sessionId"), Index("questionId")],
)
data class SessionAnswerEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val questionId: String?,
    val userAnswer: String,
    val isCorrect: Boolean,
    val score: Double,
    val evaluationMode: String = EvaluationMode.OFFLINE_DETERMINISTIC.name,
    val matchedConceptsJson: String = "[]",
    val missingConceptsJson: String = "[]",
    val answeredAt: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING_SYNC.name,
)

@Entity(tableName = "study_statistics_daily")
data class StudyStatisticsDailyEntity(
    @PrimaryKey val dateKey: String,
    val totalMinutes: Int = 0,
    val sessionsCompleted: Int = 0,
    val emergencyExits: Int = 0,
    val answersAttempted: Int = 0,
    val answersCorrect: Int = 0,
    val longestStreak: Int = 0,
)

@Entity(tableName = "ai_provider_configs")
data class AiProviderConfigEntity(
    @PrimaryKey val id: String,
    val providerType: String = ProviderType.GEMINI_REST.name,
    val displayName: String,
    val baseUrl: String,
    val modelName: String,
    val hasEncryptedApiKey: Boolean = false,
    val isActive: Boolean = false,
    val freeTierNote: String = "Check provider dashboard for current free quota limits.",
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "sync_outbox",
    indices = [Index("createdAt")],
)
data class SyncOutboxItemEntity(
    @PrimaryKey val id: String,
    val entityType: String,
    val entityId: String,
    val operation: String,
    val payloadJson: String,
    val attemptCount: Int = 0,
    val lastError: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)
