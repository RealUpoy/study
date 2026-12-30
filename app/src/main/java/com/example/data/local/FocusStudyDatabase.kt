package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.domain.model.ProviderType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        UserProfileEntity::class,
        SubjectEntity::class,
        StudyMaterialEntity::class,
        PdfDocumentEntity::class,
        QuestionBankEntity::class,
        QuestionEntity::class,
        EvaluationRubricEntity::class,
        StudySessionEntity::class,
        SessionAnswerEntity::class,
        StudyStatisticsDailyEntity::class,
        AiProviderConfigEntity::class,
        SyncOutboxItemEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class FocusStudyDatabase : RoomDatabase() {
    abstract fun focusStudyDao(): FocusStudyDao

    companion object {
        @Volatile
        private var INSTANCE: FocusStudyDatabase? = null

        /**
         * Non-destructive migration from schema v1 -> v2:
         * - Adds description & createdAt to subjects (+ nameEn index)
         * - Rebuilds questions with direct subjectId FK (backfilled from question_banks),
         *   topic, requiredConceptsJson (backfilled from evaluation_rubrics), and createdAt.
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Upgrade subjects table safely
                db.execSQL("ALTER TABLE subjects ADD COLUMN description TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE subjects ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE subjects SET createdAt = updatedAt WHERE createdAt = 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_subjects_nameEn ON subjects(nameEn)")

                // 2. Rebuild questions table with direct subjectId FK, topic, requiredConceptsJson, createdAt
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS questions_new (
                        id TEXT NOT NULL PRIMARY KEY,
                        subjectId TEXT NOT NULL,
                        bankId TEXT NOT NULL,
                        prompt TEXT NOT NULL,
                        referenceAnswer TEXT NOT NULL,
                        chapter TEXT NOT NULL DEFAULT '',
                        topic TEXT NOT NULL DEFAULT '',
                        difficulty TEXT NOT NULL,
                        questionType TEXT NOT NULL,
                        mcqOptionsJson TEXT NOT NULL DEFAULT '[]',
                        correctOptionIndex INTEGER NOT NULL DEFAULT -1,
                        alternativeAnswersJson TEXT NOT NULL DEFAULT '[]',
                        requiredConceptsJson TEXT NOT NULL DEFAULT '[]',
                        sourceType TEXT NOT NULL DEFAULT 'MANUAL',
                        createdAt INTEGER NOT NULL DEFAULT 0,
                        updatedAt INTEGER NOT NULL DEFAULT 0,
                        syncStatus TEXT NOT NULL DEFAULT 'PENDING_SYNC',
                        FOREIGN KEY(subjectId) REFERENCES subjects(id) ON DELETE CASCADE,
                        FOREIGN KEY(bankId) REFERENCES question_banks(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO questions_new (
                        id, subjectId, bankId, prompt, referenceAnswer, chapter, topic,
                        difficulty, questionType, mcqOptionsJson, correctOptionIndex,
                        alternativeAnswersJson, requiredConceptsJson, sourceType,
                        createdAt, updatedAt, syncStatus
                    )
                    SELECT
                        q.id,
                        COALESCE((SELECT qb.subjectId FROM question_banks qb WHERE qb.id = q.bankId), ''),
                        q.bankId,
                        q.prompt,
                        q.referenceAnswer,
                        q.chapter,
                        '',
                        q.difficulty,
                        q.questionType,
                        q.mcqOptionsJson,
                        q.correctOptionIndex,
                        q.alternativeAnswersJson,
                        COALESCE((SELECT er.requiredConceptsJson FROM evaluation_rubrics er WHERE er.questionId = q.id), '[]'),
                        q.sourceType,
                        q.updatedAt,
                        q.updatedAt,
                        q.syncStatus
                    FROM questions q
                    WHERE EXISTS (SELECT 1 FROM question_banks qb WHERE qb.id = q.bankId)
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE questions")
                db.execSQL("ALTER TABLE questions_new RENAME TO questions")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_questions_subjectId ON questions(subjectId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_questions_bankId ON questions(bankId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_questions_subjectId_difficulty ON questions(subjectId, difficulty)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_questions_bankId_difficulty ON questions(bankId, difficulty)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_questions_syncStatus ON questions(syncStatus)")
            }
        }

        fun getInstance(context: Context): FocusStudyDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }

        private fun buildDatabase(context: Context): FocusStudyDatabase =
            Room.databaseBuilder(context, FocusStudyDatabase::class.java, "focus_study.db")
                .addMigrations(MIGRATION_1_2)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        CoroutineScope(Dispatchers.IO).launch {
                            seedProviderTemplatesOnly(getInstance(context).focusStudyDao())
                        }
                    }
                })
                .build()

        /**
         * Seeds only provider endpoint templates (zero API keys, zero hardcoded subjects!).
         * Fresh installs begin with a clean empty subject library; users may create subjects
         * freely or explicitly tap "Import Sample Pack".
         */
        suspend fun seedProviderTemplatesOnly(dao: FocusStudyDao) {
            ProviderType.entries.forEachIndexed { index, type ->
                dao.upsertAiProvider(
                    AiProviderConfigEntity(
                        id = "provider_${type.name.lowercase()}",
                        providerType = type.name,
                        displayName = type.displayName,
                        baseUrl = type.defaultBaseUrl,
                        modelName = type.defaultModel,
                        hasEncryptedApiKey = false,
                        isActive = index == 0,
                        freeTierNote = when (type) {
                            ProviderType.GEMINI_REST -> "Google AI Studio offers free-tier quotas (check current limits)."
                            ProviderType.GROQ_FREE_TIER -> "Groq offers rate-limited free tiers for supported models."
                            ProviderType.OPENAI_COMPATIBLE -> "Bring your own key for OpenAI or compatible endpoints."
                            ProviderType.CUSTOM -> "Connect any OpenAI-compatible HTTPS endpoint."
                        },
                    )
                )
            }
        }
    }
}
