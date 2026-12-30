package com.example.data.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class QuestionWithRubric(
    @Embedded val question: QuestionEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "questionId",
    )
    val rubric: EvaluationRubricEntity?,
)

@Dao
interface FocusStudyDao {

    // Subjects
    @Query("SELECT * FROM subjects ORDER BY updatedAt DESC, nameEn ASC")
    fun observeSubjects(): Flow<List<SubjectEntity>>

    @Query("SELECT * FROM subjects WHERE id = :id LIMIT 1")
    suspend fun getSubjectById(id: String): SubjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubject(subject: SubjectEntity)

    @Query("DELETE FROM subjects WHERE id = :id")
    suspend fun deleteSubject(id: String)

    @Query("SELECT COUNT(*) FROM question_banks WHERE subjectId = :subjectId")
    suspend fun countBanksForSubject(subjectId: String): Int

    @Query("SELECT COUNT(*) FROM questions WHERE subjectId = :subjectId")
    suspend fun countQuestionsForSubject(subjectId: String): Int

    // Question Banks
    @Query("SELECT * FROM question_banks ORDER BY updatedAt DESC")
    fun observeQuestionBanks(): Flow<List<QuestionBankEntity>>

    @Query("SELECT * FROM question_banks WHERE subjectId = :subjectId ORDER BY updatedAt DESC")
    fun observeBanksBySubject(subjectId: String): Flow<List<QuestionBankEntity>>

    @Query("SELECT * FROM question_banks WHERE id = :id LIMIT 1")
    suspend fun getBankById(id: String): QuestionBankEntity?

    @Query("SELECT * FROM question_banks WHERE subjectId = :subjectId ORDER BY updatedAt ASC LIMIT 1")
    suspend fun getFirstBankForSubject(subjectId: String): QuestionBankEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBank(bank: QuestionBankEntity)

    @Query("DELETE FROM question_banks WHERE id = :id")
    suspend fun deleteBank(id: String)

    // Questions & Rubrics
    @Transaction
    @Query("SELECT * FROM questions ORDER BY updatedAt DESC")
    fun observeAllQuestionsWithRubrics(): Flow<List<QuestionWithRubric>>

    @Transaction
    @Query("SELECT * FROM questions WHERE bankId = :bankId ORDER BY updatedAt DESC")
    fun observeQuestionsWithRubricsByBank(bankId: String): Flow<List<QuestionWithRubric>>

    @Transaction
    @Query("SELECT * FROM questions WHERE subjectId = :subjectId ORDER BY updatedAt DESC")
    suspend fun getQuestionsWithRubricsBySubject(subjectId: String): List<QuestionWithRubric>

    @Transaction
    @Query("SELECT * FROM questions WHERE bankId = :bankId ORDER BY createdAt ASC")
    suspend fun getQuestionsWithRubricsByBank(bankId: String): List<QuestionWithRubric>

    @Transaction
    @Query("SELECT * FROM questions WHERE id = :id LIMIT 1")
    suspend fun getQuestionWithRubricById(id: String): QuestionWithRubric?

    @Transaction
    @Query("SELECT * FROM questions ORDER BY createdAt ASC")
    suspend fun getAllQuestionsWithRubrics(): List<QuestionWithRubric>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertQuestion(question: QuestionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRubric(rubric: EvaluationRubricEntity)

    @Query("DELETE FROM questions WHERE id = :id")
    suspend fun deleteQuestion(id: String)

    @Query("SELECT COUNT(*) FROM questions WHERE bankId = :bankId")
    suspend fun countQuestionsInBank(bankId: String): Int

    // Study Materials & PDFs
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMaterial(material: StudyMaterialEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPdfDocument(pdf: PdfDocumentEntity)

    @Query("SELECT * FROM pdf_documents ORDER BY createdAt DESC")
    fun observePdfDocuments(): Flow<List<PdfDocumentEntity>>

    @Query("SELECT * FROM pdf_documents WHERE id = :id LIMIT 1")
    suspend fun getPdfDocumentById(id: String): PdfDocumentEntity?

    // Study Sessions
    @Query("SELECT * FROM study_sessions ORDER BY startedAt DESC")
    fun observeSessions(): Flow<List<StudySessionEntity>>

    @Query("SELECT * FROM study_sessions WHERE status IN ('ACTIVE', 'UNLOCKING') ORDER BY startedAt DESC LIMIT 1")
    suspend fun getActiveSession(): StudySessionEntity?

    @Query("SELECT * FROM study_sessions WHERE id = :id LIMIT 1")
    fun observeSessionById(id: String): Flow<StudySessionEntity?>

    @Query("SELECT * FROM study_sessions WHERE id = :id LIMIT 1")
    suspend fun getSessionById(id: String): StudySessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: StudySessionEntity)

    @Update
    suspend fun updateSession(session: StudySessionEntity)

    // Session Answers
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAnswerIfAbsent(answer: SessionAnswerEntity): Long

    @Query("SELECT * FROM session_answers WHERE sessionId = :sessionId ORDER BY answeredAt DESC")
    fun observeAnswersForSession(sessionId: String): Flow<List<SessionAnswerEntity>>

    @Query("SELECT * FROM session_answers")
    fun observeAllAnswers(): Flow<List<SessionAnswerEntity>>

    // Daily Stats
    @Query("SELECT * FROM study_statistics_daily ORDER BY dateKey DESC LIMIT 30")
    fun observeRecentDailyStats(): Flow<List<StudyStatisticsDailyEntity>>

    @Query("SELECT * FROM study_statistics_daily WHERE dateKey = :dateKey LIMIT 1")
    suspend fun getDailyStat(dateKey: String): StudyStatisticsDailyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyStat(stat: StudyStatisticsDailyEntity)

    // AI Provider Configs
    @Query("SELECT * FROM ai_provider_configs ORDER BY isActive DESC, displayName ASC")
    fun observeAiProviders(): Flow<List<AiProviderConfigEntity>>

    @Query("SELECT * FROM ai_provider_configs WHERE isActive = 1 LIMIT 1")
    suspend fun getActiveAiProvider(): AiProviderConfigEntity?

    @Query("SELECT * FROM ai_provider_configs WHERE id = :id LIMIT 1")
    suspend fun getAiProviderById(id: String): AiProviderConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAiProvider(config: AiProviderConfigEntity)

    @Query("UPDATE ai_provider_configs SET isActive = CASE WHEN id = :activeId THEN 1 ELSE 0 END")
    suspend fun setActiveAiProvider(activeId: String)

    // Sync Outbox
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueSyncItem(item: SyncOutboxItemEntity)

    @Query("SELECT COUNT(*) FROM sync_outbox")
    fun observePendingSyncCount(): Flow<Int>

    @Query("SELECT * FROM sync_outbox ORDER BY createdAt ASC LIMIT :limit")
    suspend fun getPendingSyncItems(limit: Int = 50): List<SyncOutboxItemEntity>

    @Query("DELETE FROM sync_outbox WHERE id = :id")
    suspend fun deleteSyncItem(id: String)

    @Query("UPDATE sync_outbox SET attemptCount = attemptCount + 1, lastError = :error WHERE id = :id")
    suspend fun recordSyncFailure(id: String, error: String)

    @Query("DELETE FROM sync_outbox")
    suspend fun clearSyncOutbox()
}
