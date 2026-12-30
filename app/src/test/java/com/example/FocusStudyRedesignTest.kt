package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.FocusStudyDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FocusStudyRepository
import com.example.data.security.KeystoreVault
import com.example.domain.ai.ActiveAiCredentials
import com.example.domain.ai.AiProviderService
import com.example.domain.evaluation.LocalDeterministicEvaluator
import com.example.domain.model.Difficulty
import com.example.domain.model.EvaluationResult
import com.example.domain.model.EvaluationRubricData
import com.example.domain.model.GeneratedQuestionDraft
import com.example.domain.model.QuestionType
import com.example.domain.model.RetryPolicy
import com.example.domain.model.SelectionMode
import com.example.domain.pdf.AndroidPdfTextExtractor
import com.example.domain.portability.QuestionBankPortability
import com.example.domain.sync.LocalOnlySyncEngine
import com.example.domain.util.JsonListCodec
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FocusStudyRedesignTest {

    private lateinit var context: Context
    private lateinit var db: FocusStudyDatabase
    private lateinit var repo: FocusStudyRepository

    private val noOpAi = object : AiProviderService {
        override suspend fun testConnection(creds: ActiveAiCredentials): Result<String> = Result.success("ok")
        override suspend fun generateQuestionsFromPdf(
            creds: ActiveAiCredentials,
            extractedText: String,
            chapterFocus: String,
            pageRange: String,
            count: Int,
            difficulty: Difficulty,
            types: List<QuestionType>,
            language: String,
        ): Result<List<GeneratedQuestionDraft>> = Result.success(emptyList())
        override suspend fun generateRubric(
            creds: ActiveAiCredentials,
            question: String,
            referenceAnswer: String,
            language: String,
        ): Result<EvaluationRubricData> = Result.failure(IllegalStateException("offline"))
        override suspend fun evaluateAnswerSemantically(
            creds: ActiveAiCredentials,
            question: String,
            referenceAnswer: String,
            rubric: EvaluationRubricData,
            userAnswer: String,
            threshold: Double,
        ): Result<EvaluationResult> = Result.failure(IllegalStateException("offline"))
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, FocusStudyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = FocusStudyRepository(
            context = context,
            dao = db.focusStudyDao(),
            vault = KeystoreVault(context),
            prefsRepo = UserPreferencesRepository(context),
            localEvaluator = LocalDeterministicEvaluator(),
            aiService = noOpAi,
            pdfExtractor = AndroidPdfTextExtractor(context),
            syncEngine = LocalOnlySyncEngine(),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun freshDatabase_hasZeroHardcodedSubjects() = runBlocking {
        assertTrue(repo.subjects.first().isEmpty())
        assertTrue(repo.questionBanks.first().isEmpty())
    }

    @Test
    fun subjectCrud_andDeleteImpact_cascadeCleanly() = runBlocking {
        val sId = repo.saveSubject(null, "Calculus", "حسابان", "Limits & Integrals", "#D49A4A", "functions")
        val bankId = repo.saveBank(null, sId, "Chapter 1", "Limits")
        repo.saveManualQuestion(
            existingId = null, subjectId = sId, bankId = bankId,
            prompt = "Define derivative.", referenceAnswer = "Instantaneous rate of change.",
            chapter = "Limits", topic = "Derivatives", difficulty = Difficulty.MEDIUM,
            questionType = QuestionType.CONCEPTUAL, mcqOptions = emptyList(), correctOptionIndex = -1,
            alternativeAnswers = emptyList(), requiredConcepts = listOf("rate of change"),
            generateAiRubric = false, language = "en",
        )

        val impact = repo.getSubjectDeleteImpact(sId)
        assertNotNull(impact)
        assertEquals(1, impact!!.bankCount)
        assertEquals(1, impact.questionCount)

        repo.deleteSubject(sId)
        assertTrue(repo.subjects.first().isEmpty())
        assertTrue(repo.questionBanks.first().isEmpty())
        assertTrue(repo.allQuestionsWithRubrics.first().isEmpty())
    }

    @Test
    fun questionDuplication_copiesRubric() = runBlocking {
        val sId = repo.saveSubject(null, "Biology", "", "", "#78A586", "biotech")
        val (origId, _) = repo.saveManualQuestion(
            existingId = null, subjectId = sId, bankId = null,
            prompt = "What is mitosis?", referenceAnswer = "Cell division producing two identical daughter cells.",
            chapter = "Cells", topic = "Division", difficulty = Difficulty.EASY,
            questionType = QuestionType.SHORT_ANSWER, mcqOptions = emptyList(), correctOptionIndex = -1,
            alternativeAnswers = emptyList(), requiredConcepts = listOf("cell division", "identical"),
            generateAiRubric = false, language = "en",
        )

        val copyId = repo.duplicateQuestion(origId)
        assertNotNull(copyId)
        val copied = repo.getQuestionById(copyId!!)
        assertNotNull(copied)
        assertEquals(sId, copied!!.question.subjectId)
        assertTrue(copied.question.prompt.endsWith("(Copy)"))
        assertNotNull(copied.rubric)
        assertEquals(
            listOf("cell division", "identical"),
            JsonListCodec.decodeStringList(copied.rubric!!.requiredConceptsJson),
        )
    }

    @Test
    fun sessionSelection_enforcesStrictSubjectIsolation_untilMixedEnabled() = runBlocking {
        val mathId = repo.saveSubject(null, "Math", "", "", "#D49A4A", "calculate")
        val histId = repo.saveSubject(null, "History", "", "", "#B5787E", "history_edu")

        val (mathQId, _) = repo.saveManualQuestion(
            null, mathId, null, "2+2?", "4", "Arith", "Add",
            Difficulty.EASY, QuestionType.SHORT_ANSWER, emptyList(), -1, emptyList(),
            listOf("4"), false, "en",
        )
        // History has 0 questions -> must NOT fall back to Math questions
        val emptyRes = repo.createAndStartSession(
            subjectId = histId, bankId = null, mixedSubjects = false,
            targetDurationMinutes = 15, allowedQuestionType = "ALL",
            requiredConsecutive = 1, selectionMode = SelectionMode.SEQUENTIAL,
            retryPolicy = RetryPolicy.RESET_STREAK,
        )
        assertTrue(emptyRes.isFailure)

        // Math session only gets Math questions
        val mathRes = repo.createAndStartSession(
            subjectId = mathId, bankId = null, mixedSubjects = false,
            targetDurationMinutes = 15, allowedQuestionType = "ALL",
            requiredConsecutive = 1, selectionMode = SelectionMode.SEQUENTIAL,
            retryPolicy = RetryPolicy.RESET_STREAK,
        )
        assertTrue(mathRes.isSuccess)
        val mathSession = repo.getSessionById(mathRes.getOrThrow())!!
        assertEquals(listOf(mathQId), JsonListCodec.decodeStringList(mathSession.activeQuestionOrderJson))

        // Mixed session succeeds even when starting without a single subject
        val mixedRes = repo.createAndStartSession(
            subjectId = null, bankId = null, mixedSubjects = true,
            targetDurationMinutes = 15, allowedQuestionType = "ALL",
            requiredConsecutive = 1, selectionMode = SelectionMode.RANDOM,
            retryPolicy = RetryPolicy.RESET_STREAK,
        )
        assertTrue(mixedRes.isSuccess)
        assertEquals("Mixed Subjects", repo.getSessionById(mixedRes.getOrThrow())!!.bankTitleSnapshot)
    }

    @Test
    fun pdfGeneratedQuestions_assignStrictlyToSelectedSubject() = runBlocking {
        val subjA = repo.saveSubject(null, "Economics", "", "", "#B89858", "account_balance")
        val subjB = repo.saveSubject(null, "Chemistry", "", "", "#6C87A6", "science")
        val drafts = listOf(
            GeneratedQuestionDraft(
                prompt = "Explain opportunity cost.",
                referenceAnswer = "Value of the next best alternative forgone.",
                chapter = "Micro",
                difficulty = Difficulty.MEDIUM,
                questionType = QuestionType.CONCEPTUAL,
                requiredConcepts = listOf("next best alternative"),
                selected = true,
            )
        )
        repo.saveApprovedGeneratedBank(subjA, "Micro Notes", "Ch 1", drafts, "en")
        val all = repo.allQuestionsWithRubrics.first()
        assertEquals(1, all.size)
        assertEquals(subjA, all.first().question.subjectId)
        assertTrue(all.none { it.question.subjectId == subjB })
    }

    @Test
    fun jsonAndCsvPortability_roundTripIncludingPersianAndQuotedCommas() = runBlocking {
        val subj = repo.saveSubject(null, "Literature", "ادبیات", "", "#B5787E", "menu_book")
        repo.saveManualQuestion(
            null, subj, null,
            prompt = "Who wrote \"Shahnameh\", and why is it notable?",
            referenceAnswer = "فردوسی شاهنامه را سرود؛ اثر حماسی مهم زبان فارسی.",
            chapter = "Classic", topic = "Epics",
            difficulty = Difficulty.MEDIUM, questionType = QuestionType.SHORT_ANSWER,
            mcqOptions = emptyList(), correctOptionIndex = -1,
            alternativeAnswers = listOf("Ferdowsi"),
            requiredConcepts = listOf("فردوسی", "حماسی"),
            generateAiRubric = false, language = "fa",
        )

        val json = repo.exportBankAsJson(null, subj)
        val csv = repo.exportBankAsCsv(null, subj)
        assertTrue(csv.startsWith("\uFEFF"))

        val parsedJson = QuestionBankPortability.parseAuto(json, "bank.json")
        assertEquals(1, parsedJson.questions.size)
        assertEquals("Who wrote \"Shahnameh\", and why is it notable?", parsedJson.questions.first().prompt)
        assertEquals(listOf("فردوسی", "حماسی"), parsedJson.questions.first().requiredConcepts)

        val parsedCsv = QuestionBankPortability.parseAuto(csv, "bank.csv")
        assertEquals(1, parsedCsv.questions.size)
        assertEquals("Who wrote \"Shahnameh\", and why is it notable?", parsedCsv.questions.first().prompt)
        assertTrue(parsedCsv.questions.first().referenceAnswer.contains("فردوسی"))
    }

    @Test
    fun migration1To2_backfillsSubjectIdAndConceptsWithoutDataLoss() {
        val dbFile = File(context.cacheDir, "migration_test_${System.nanoTime()}.db")
        if (dbFile.exists()) dbFile.delete()

        val v1Sql = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        v1Sql.execSQL(
            """CREATE TABLE subjects (
                id TEXT NOT NULL PRIMARY KEY,
                nameEn TEXT NOT NULL,
                nameFa TEXT NOT NULL,
                colorHex TEXT NOT NULL,
                iconName TEXT NOT NULL,
                updatedAt INTEGER NOT NULL,
                syncStatus TEXT NOT NULL
            )"""
        )
        v1Sql.execSQL(
            """CREATE TABLE question_banks (
                id TEXT NOT NULL PRIMARY KEY,
                subjectId TEXT NOT NULL,
                title TEXT NOT NULL,
                chapter TEXT NOT NULL,
                description TEXT NOT NULL,
                updatedAt INTEGER NOT NULL,
                syncStatus TEXT NOT NULL,
                FOREIGN KEY(subjectId) REFERENCES subjects(id) ON DELETE CASCADE
            )"""
        )
        v1Sql.execSQL(
            """CREATE TABLE questions (
                id TEXT NOT NULL PRIMARY KEY,
                bankId TEXT NOT NULL,
                prompt TEXT NOT NULL,
                referenceAnswer TEXT NOT NULL,
                chapter TEXT NOT NULL,
                difficulty TEXT NOT NULL,
                questionType TEXT NOT NULL,
                mcqOptionsJson TEXT NOT NULL,
                correctOptionIndex INTEGER NOT NULL,
                alternativeAnswersJson TEXT NOT NULL,
                sourceType TEXT NOT NULL,
                updatedAt INTEGER NOT NULL,
                syncStatus TEXT NOT NULL,
                FOREIGN KEY(bankId) REFERENCES question_banks(id) ON DELETE CASCADE
            )"""
        )
        v1Sql.execSQL(
            """CREATE TABLE evaluation_rubrics (
                id TEXT NOT NULL PRIMARY KEY,
                questionId TEXT NOT NULL,
                requiredConceptsJson TEXT NOT NULL,
                acceptedAlternativesJson TEXT NOT NULL,
                commonMistakesJson TEXT NOT NULL,
                rubricCriteriaJson TEXT NOT NULL,
                minimumScore REAL NOT NULL,
                language TEXT NOT NULL,
                rubricSource TEXT NOT NULL,
                updatedAt INTEGER NOT NULL,
                FOREIGN KEY(questionId) REFERENCES questions(id) ON DELETE CASCADE
            )"""
        )
        v1Sql.execSQL("INSERT INTO subjects VALUES ('s1', 'Physics', 'فیزیک', '#6C87A6', 'science', 1000, 'LOCAL_ONLY')")
        v1Sql.execSQL("INSERT INTO question_banks VALUES ('b1', 's1', 'Optics', 'Ch 2', '', 1000, 'LOCAL_ONLY')")
        v1Sql.execSQL("INSERT INTO questions VALUES ('q1', 'b1', 'Define refraction', 'Bending of light', 'Ch 2', 'EASY', 'CONCEPTUAL', '[]', -1, '[]', 'MANUAL', 1000, 'LOCAL_ONLY')")
        v1Sql.execSQL("INSERT INTO evaluation_rubrics VALUES ('r1', 'q1', '[\"bending\",\"light\"]', '[]', '[]', '[]', 0.7, 'en', 'BASIC_LOCAL', 1000)")
        v1Sql.version = 1
        v1Sql.close()

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        FocusStudyDatabase.MIGRATION_1_2.migrate(db)
                    }
                })
                .build()
        )
        val migrated = helper.writableDatabase
        migrated.query("SELECT subjectId, topic, requiredConceptsJson, createdAt FROM questions WHERE id = 'q1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("s1", c.getString(0))
            assertEquals("", c.getString(1))
            assertEquals("[\"bending\",\"light\"]", c.getString(2))
            assertEquals(1000L, c.getLong(3))
        }
        migrated.query("SELECT description, createdAt FROM subjects WHERE id = 's1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("", c.getString(0))
            assertEquals(1000L, c.getLong(1))
        }
        migrated.close()
        dbFile.delete()
    }

    @Test
    fun offlinePersistence_survivesCloseAndReopen() {
        runBlocking {
            val dbFile = File(context.cacheDir, "persist_test_${System.nanoTime()}.db")
            val db1 = Room.databaseBuilder(context, FocusStudyDatabase::class.java, dbFile.absolutePath)
                .allowMainThreadQueries()
                .build()
            val repo1 = FocusStudyRepository(
                context, db1.focusStudyDao(), KeystoreVault(context), UserPreferencesRepository(context),
                LocalDeterministicEvaluator(), noOpAi, AndroidPdfTextExtractor(context), LocalOnlySyncEngine(),
            )
            val sId = repo1.saveSubject(null, "Astronomy", "", "Stars", "#6C87A6", "public")
            repo1.saveManualQuestion(
                null, sId, null, "Nearest star?", "Sun", "Solar", "Stars",
                Difficulty.EASY, QuestionType.SHORT_ANSWER, emptyList(), -1, emptyList(),
                listOf("sun"), false, "en",
            )
            db1.close()

            val db2 = Room.databaseBuilder(context, FocusStudyDatabase::class.java, dbFile.absolutePath)
                .allowMainThreadQueries()
                .build()
            assertEquals(1, db2.focusStudyDao().observeSubjects().first().size)
            assertEquals("Astronomy", db2.focusStudyDao().observeSubjects().first().first().nameEn)
            assertEquals(1, db2.focusStudyDao().getQuestionsWithRubricsBySubject(sId).size)
            db2.close()
            dbFile.delete()
        }
    }
}
