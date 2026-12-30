package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.local.AiProviderConfigEntity
import com.example.data.local.EvaluationRubricEntity
import com.example.data.local.FocusStudyDao
import com.example.data.local.PdfDocumentEntity
import com.example.data.local.QuestionBankEntity
import com.example.data.local.QuestionEntity
import com.example.data.local.QuestionWithRubric
import com.example.data.local.SessionAnswerEntity
import com.example.data.local.StudyMaterialEntity
import com.example.data.local.StudySessionEntity
import com.example.data.local.StudyStatisticsDailyEntity
import com.example.data.local.SubjectEntity
import com.example.data.local.SyncOutboxItemEntity
import com.example.data.preferences.FocusUserPrefs
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.security.KeystoreVault
import com.example.domain.ai.ActiveAiCredentials
import com.example.domain.ai.AiProviderService
import com.example.domain.evaluation.AnswerEvaluator
import com.example.domain.evaluation.TextNormalizer
import com.example.domain.model.Difficulty
import com.example.domain.model.EvaluationMode
import com.example.domain.model.EvaluationResult
import com.example.domain.model.EvaluationRubricData
import com.example.domain.model.GeneratedQuestionDraft
import com.example.domain.model.PdfExtractionStatus
import com.example.domain.model.ProviderType
import com.example.domain.model.QuestionType
import com.example.domain.model.RetryPolicy
import com.example.domain.model.RubricSource
import com.example.domain.model.SelectionMode
import com.example.domain.model.SessionStatus
import com.example.domain.model.SyncStatus
import com.example.domain.pdf.AndroidPdfTextExtractor
import com.example.domain.portability.PortableImportResult
import com.example.domain.portability.QuestionBankPortability
import com.example.domain.sync.SyncEngine
import com.example.domain.util.JsonListCodec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class SubjectDeleteImpact(
    val subjectId: String,
    val subjectName: String,
    val bankCount: Int,
    val questionCount: Int,
)

class FocusStudyRepository(
    private val context: Context,
    private val dao: FocusStudyDao,
    private val vault: KeystoreVault,
    private val prefsRepo: UserPreferencesRepository,
    private val localEvaluator: AnswerEvaluator,
    private val aiService: AiProviderService,
    private val pdfExtractor: AndroidPdfTextExtractor,
    private val syncEngine: SyncEngine,
) {
    val subjects: Flow<List<SubjectEntity>> = dao.observeSubjects()
    val questionBanks: Flow<List<QuestionBankEntity>> = dao.observeQuestionBanks()
    val allQuestionsWithRubrics: Flow<List<QuestionWithRubric>> = dao.observeAllQuestionsWithRubrics()
    val pdfDocuments: Flow<List<PdfDocumentEntity>> = dao.observePdfDocuments()
    val sessions: Flow<List<StudySessionEntity>> = dao.observeSessions()
    val allAnswers: Flow<List<SessionAnswerEntity>> = dao.observeAllAnswers()
    val dailyStats: Flow<List<StudyStatisticsDailyEntity>> = dao.observeRecentDailyStats()
    val aiProviders: Flow<List<AiProviderConfigEntity>> = dao.observeAiProviders()
    val pendingSyncCount: Flow<Int> = dao.observePendingSyncCount()
    val preferences: Flow<FocusUserPrefs> = prefsRepo.preferences

    suspend fun getActiveSession(): StudySessionEntity? = dao.getActiveSession()
    suspend fun getSessionById(id: String): StudySessionEntity? = dao.getSessionById(id)
    suspend fun getQuestionById(id: String): QuestionWithRubric? = dao.getQuestionWithRubricById(id)
    suspend fun getPdfById(id: String): PdfDocumentEntity? = dao.getPdfDocumentById(id)
    suspend fun getBankById(id: String): QuestionBankEntity? = dao.getBankById(id)
    suspend fun getSubjectById(id: String): SubjectEntity? = dao.getSubjectById(id)

    suspend fun saveSubject(
        id: String?,
        nameEn: String,
        nameFa: String = "",
        description: String = "",
        colorHex: String = "#D49A4A",
        iconName: String = "menu_book",
    ): String {
        val now = System.currentTimeMillis()
        val existing = id?.let { dao.getSubjectById(it) }
        val subjId = existing?.id ?: id ?: "subj_${UUID.randomUUID().toString().take(8)}"
        val entity = SubjectEntity(
            id = subjId,
            nameEn = nameEn.trim(),
            nameFa = nameFa.trim(),
            description = description.trim(),
            colorHex = colorHex,
            iconName = iconName,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            syncStatus = SyncStatus.PENDING_SYNC.name,
        )
        dao.upsertSubject(entity)
        enqueueOutbox("SUBJECT", subjId, "UPSERT", JSONObject().apply {
            put("id", entity.id)
            put("nameEn", entity.nameEn)
            put("nameFa", entity.nameFa)
            put("description", entity.description)
            put("colorHex", entity.colorHex)
            put("iconName", entity.iconName)
        }.toString())
        return subjId
    }

    suspend fun getSubjectDeleteImpact(subjectId: String): SubjectDeleteImpact? {
        val subject = dao.getSubjectById(subjectId) ?: return null
        return SubjectDeleteImpact(
            subjectId = subject.id,
            subjectName = subject.nameEn,
            bankCount = dao.countBanksForSubject(subjectId),
            questionCount = dao.countQuestionsForSubject(subjectId),
        )
    }

    suspend fun deleteSubject(id: String) {
        dao.deleteSubject(id)
        enqueueOutbox("SUBJECT", id, "DELETE", JSONObject().put("id", id).toString())
    }

    suspend fun saveBank(
        id: String?,
        subjectId: String,
        title: String,
        chapter: String = "",
        description: String = "",
    ): String {
        require(subjectId.isNotBlank()) { "A valid subject must be selected for the question bank." }
        val bankId = id ?: "bank_${UUID.randomUUID().toString().take(8)}"
        val entity = QuestionBankEntity(
            id = bankId,
            subjectId = subjectId,
            title = title.trim(),
            chapter = chapter.trim(),
            description = description.trim(),
            updatedAt = System.currentTimeMillis(),
            syncStatus = SyncStatus.PENDING_SYNC.name,
        )
        dao.upsertBank(entity)
        enqueueOutbox("QUESTION_BANK", bankId, "UPSERT", JSONObject().apply {
            put("id", entity.id)
            put("subjectId", entity.subjectId)
            put("title", entity.title)
            put("chapter", entity.chapter)
        }.toString())
        return bankId
    }

    suspend fun ensureDefaultBankForSubject(subjectId: String): String {
        val existing = dao.getFirstBankForSubject(subjectId)
        if (existing != null) return existing.id
        val subject = dao.getSubjectById(subjectId)
        return saveBank(
            id = null,
            subjectId = subjectId,
            title = if (subject != null) "${subject.nameEn} Bank" else "General Bank",
            chapter = "",
            description = "",
        )
    }

    suspend fun deleteBank(id: String) {
        dao.deleteBank(id)
        enqueueOutbox("QUESTION_BANK", id, "DELETE", JSONObject().put("id", id).toString())
    }

    suspend fun saveManualQuestion(
        existingId: String?,
        subjectId: String,
        bankId: String?,
        prompt: String,
        referenceAnswer: String,
        chapter: String,
        topic: String,
        difficulty: Difficulty,
        questionType: QuestionType,
        mcqOptions: List<String>,
        correctOptionIndex: Int,
        alternativeAnswers: List<String>,
        requiredConcepts: List<String>,
        generateAiRubric: Boolean,
        language: String,
    ): Pair<String, Boolean> {
        require(subjectId.isNotBlank()) { "Please select or create a subject first." }
        val targetBankId = bankId?.takeIf { it.isNotBlank() } ?: ensureDefaultBankForSubject(subjectId)
        val now = System.currentTimeMillis()
        val existing = existingId?.let { dao.getQuestionWithRubricById(it) }
        val qId = existing?.question?.id ?: "q_${UUID.randomUUID().toString().take(8)}"

        var mergedConcepts = requiredConcepts.map(String::trim).filter(String::isNotEmpty)
            .ifEmpty { TextNormalizer.extractBasicConcepts(referenceAnswer) }
        var rubricData = EvaluationRubricData(
            requiredConcepts = mergedConcepts,
            acceptedAlternatives = alternativeAnswers,
            commonMistakes = existing?.rubric?.commonMistakesJson?.let(JsonListCodec::decodeStringList).orEmpty(),
            rubricCriteria = existing?.rubric?.rubricCriteriaJson?.let(JsonListCodec::decodeStringList).orEmpty(),
            minimumScore = existing?.rubric?.minimumScore ?: prefsRepo.preferences.first().defaultPassThreshold,
            language = language,
            rubricSource = RubricSource.BASIC_LOCAL,
        )
        var aiEnriched = false

        if (generateAiRubric) {
            val creds = getActiveAiCredentials()
            if (creds != null) {
                aiService.generateRubric(creds, prompt, referenceAnswer, language).onSuccess { generated ->
                    mergedConcepts = (requiredConcepts + generated.requiredConcepts)
                        .map(String::trim).filter(String::isNotEmpty).distinct()
                    rubricData = generated.copy(
                        requiredConcepts = mergedConcepts,
                        acceptedAlternatives = (generated.acceptedAlternatives + alternativeAnswers).distinct(),
                    )
                    aiEnriched = true
                }
            }
        }

        val qEntity = QuestionEntity(
            id = qId,
            subjectId = subjectId,
            bankId = targetBankId,
            prompt = prompt.trim(),
            referenceAnswer = referenceAnswer.trim(),
            chapter = chapter.trim(),
            topic = topic.trim(),
            difficulty = difficulty.name,
            questionType = questionType.name,
            mcqOptionsJson = JsonListCodec.encodeStringList(mcqOptions),
            correctOptionIndex = if (questionType == QuestionType.MCQ) correctOptionIndex else -1,
            alternativeAnswersJson = JsonListCodec.encodeStringList(alternativeAnswers),
            requiredConceptsJson = JsonListCodec.encodeStringList(mergedConcepts),
            sourceType = existing?.question?.sourceType ?: "MANUAL",
            createdAt = existing?.question?.createdAt ?: now,
            updatedAt = now,
            syncStatus = SyncStatus.PENDING_SYNC.name,
        )
        dao.upsertQuestion(qEntity)
        dao.upsertRubric(
            EvaluationRubricEntity(
                id = "rub_$qId",
                questionId = qId,
                requiredConceptsJson = JsonListCodec.encodeStringList(rubricData.requiredConcepts),
                acceptedAlternativesJson = JsonListCodec.encodeStringList(rubricData.acceptedAlternatives),
                commonMistakesJson = JsonListCodec.encodeStringList(rubricData.commonMistakes),
                rubricCriteriaJson = JsonListCodec.encodeStringList(rubricData.rubricCriteria),
                minimumScore = rubricData.minimumScore,
                language = rubricData.language,
                rubricSource = rubricData.rubricSource.name,
                updatedAt = now,
            )
        )
        enqueueOutbox("QUESTION", qId, "UPSERT", JSONObject().put("id", qId).put("subjectId", subjectId).toString())
        return qId to aiEnriched
    }

    suspend fun duplicateQuestion(questionId: String): String? {
        val original = dao.getQuestionWithRubricById(questionId) ?: return null
        val now = System.currentTimeMillis()
        val newId = "q_${UUID.randomUUID().toString().take(8)}"
        dao.upsertQuestion(
            original.question.copy(
                id = newId,
                prompt = "${original.question.prompt} (Copy)",
                createdAt = now,
                updatedAt = now,
                syncStatus = SyncStatus.PENDING_SYNC.name,
            )
        )
        original.rubric?.let { r ->
            dao.upsertRubric(r.copy(id = "rub_$newId", questionId = newId, updatedAt = now))
        }
        return newId
    }

    suspend fun deleteQuestion(id: String) {
        dao.deleteQuestion(id)
        enqueueOutbox("QUESTION", id, "DELETE", JSONObject().put("id", id).toString())
    }

    suspend fun exportBankAsJson(bankId: String?, subjectId: String?): String {
        val items = when {
            !bankId.isNullOrBlank() -> dao.getQuestionsWithRubricsByBank(bankId)
            !subjectId.isNullOrBlank() -> dao.getQuestionsWithRubricsBySubject(subjectId)
            else -> dao.getAllQuestionsWithRubrics()
        }
        val subjName = subjectId?.let { dao.getSubjectById(it)?.nameEn }
            ?: items.firstOrNull()?.question?.subjectId?.let { dao.getSubjectById(it)?.nameEn }
            ?: "All Subjects"
        val bankTitle = bankId?.let { dao.getBankById(it)?.title } ?: "$subjName Bank"
        return QuestionBankPortability.exportToJson(subjName, bankTitle, items)
    }

    suspend fun exportBankAsCsv(bankId: String?, subjectId: String?): String {
        val items = when {
            !bankId.isNullOrBlank() -> dao.getQuestionsWithRubricsByBank(bankId)
            !subjectId.isNullOrBlank() -> dao.getQuestionsWithRubricsBySubject(subjectId)
            else -> dao.getAllQuestionsWithRubrics()
        }
        return QuestionBankPortability.exportToCsv(items)
    }

    suspend fun importQuestionsIntoSubject(
        subjectId: String,
        bankId: String?,
        rawContent: String,
        fileName: String?,
    ): Result<PortableImportResult> = runCatching {
        require(subjectId.isNotBlank()) { "Select or create a target subject before importing." }
        val targetBankId = bankId?.takeIf { it.isNotBlank() } ?: ensureDefaultBankForSubject(subjectId)
        val parsed = QuestionBankPortability.parseAuto(rawContent, fileName)
        require(parsed.questions.isNotEmpty()) { "No valid questions found in the selected file." }
        val now = System.currentTimeMillis()
        parsed.questions.forEach { pq ->
            val qId = "q_${UUID.randomUUID().toString().take(8)}"
            val concepts = pq.requiredConcepts.ifEmpty { TextNormalizer.extractBasicConcepts(pq.referenceAnswer) }
            dao.upsertQuestion(
                QuestionEntity(
                    id = qId,
                    subjectId = subjectId,
                    bankId = targetBankId,
                    prompt = pq.prompt,
                    referenceAnswer = pq.referenceAnswer,
                    chapter = pq.chapter,
                    topic = pq.topic,
                    difficulty = pq.difficulty.name,
                    questionType = pq.questionType.name,
                    mcqOptionsJson = JsonListCodec.encodeStringList(pq.mcqOptions),
                    correctOptionIndex = pq.correctOptionIndex,
                    alternativeAnswersJson = JsonListCodec.encodeStringList(pq.alternativeAnswers),
                    requiredConceptsJson = JsonListCodec.encodeStringList(concepts),
                    sourceType = "IMPORT_${parsed.formatLabel}",
                    createdAt = now,
                    updatedAt = now,
                )
            )
            dao.upsertRubric(
                EvaluationRubricEntity(
                    id = "rub_$qId",
                    questionId = qId,
                    requiredConceptsJson = JsonListCodec.encodeStringList(concepts),
                    acceptedAlternativesJson = JsonListCodec.encodeStringList(pq.alternativeAnswers),
                    commonMistakesJson = JsonListCodec.encodeStringList(pq.commonMistakes),
                    minimumScore = pq.minimumScore,
                    language = pq.language,
                    rubricSource = RubricSource.BASIC_LOCAL.name,
                    updatedAt = now,
                )
            )
        }
        parsed
    }

    /**
     * Explicitly user-triggered sample import for exploring the app on a fresh install.
     * Creates normal, fully editable and deletable records in Room. Never runs automatically.
     */
    suspend fun importOptionalSamplePack() {
        val physId = saveSubject(
            id = null,
            nameEn = "Physics",
            nameFa = "فیزیک",
            description = "Sample electrostatics and mechanics deck (editable/deletable).",
            colorHex = "#6C87A6",
            iconName = "science",
        )
        val physBank = saveBank(null, physId, "Electrostatics Foundations", "Chapter 1", "Optional starter pack")
        saveManualQuestion(
            existingId = null, subjectId = physId, bankId = physBank,
            prompt = "What is Coulomb's law?",
            referenceAnswer = "The electrostatic force between two point charges is directly proportional to the product of the charges and inversely proportional to the square of the distance between them.",
            chapter = "Electrostatics", topic = "Point Charges",
            difficulty = Difficulty.MEDIUM, questionType = QuestionType.CONCEPTUAL,
            mcqOptions = emptyList(), correctOptionIndex = -1,
            alternativeAnswers = listOf("F = k * |q1*q2| / r^2"),
            requiredConcepts = listOf("electrostatic force", "charges", "product", "inversely proportional", "square", "distance"),
            generateAiRubric = false, language = "en",
        )
        saveManualQuestion(
            existingId = null, subjectId = physId, bankId = physBank,
            prompt = "قانون اهم در مدار الکتریکی چه رابطه‌ای را بیان می‌کند؟",
            referenceAnswer = "شدت جریان الکتریکی با اختلاف پتانسیل نسبت مستقیم و با مقاومت نسبت معکوس دارد (V = I * R).",
            chapter = "مدارهای الکتریکی", topic = "مقاومت و جریان",
            difficulty = Difficulty.EASY, questionType = QuestionType.SHORT_ANSWER,
            mcqOptions = emptyList(), correctOptionIndex = -1,
            alternativeAnswers = listOf("V = I*R", "I = V/R"),
            requiredConcepts = listOf("جریان", "اختلاف پتانسیل", "مقاومت"),
            generateAiRubric = false, language = "fa",
        )
        saveManualQuestion(
            existingId = null, subjectId = physId, bankId = physBank,
            prompt = "What is the SI unit of electric charge?",
            referenceAnswer = "Coulomb (C)",
            chapter = "Electrostatics", topic = "SI Units",
            difficulty = Difficulty.EASY, questionType = QuestionType.MCQ,
            mcqOptions = listOf("Ampere (A)", "Coulomb (C)", "Volt (V)", "Ohm (Ω)"),
            correctOptionIndex = 1,
            alternativeAnswers = emptyList(),
            requiredConcepts = listOf("coulomb"),
            generateAiRubric = false, language = "en",
        )
    }

    suspend fun importAndExtractPdf(uri: Uri, displayName: String, subjectId: String?): PdfDocumentEntity {
        val matId = "mat_${UUID.randomUUID().toString().take(8)}"
        val pdfId = "pdf_${UUID.randomUUID().toString().take(8)}"
        val extraction = pdfExtractor.extract(uri)
        var textFilePath: String? = null
        if (extraction.status == PdfExtractionStatus.READY) {
            val dir = File(context.filesDir, "extracted_pdfs").apply { mkdirs() }
            val outFile = File(dir, "$pdfId.txt")
            outFile.writeText(extraction.extractedText, Charsets.UTF_8)
            textFilePath = outFile.absolutePath
        }
        dao.upsertMaterial(StudyMaterialEntity(id = matId, subjectId = subjectId, title = displayName, type = "PDF"))
        val pdfEntity = PdfDocumentEntity(
            id = pdfId,
            materialId = matId,
            displayName = displayName,
            contentUri = uri.toString(),
            pageCount = extraction.pageCount,
            extractedStatus = extraction.status.name,
            extractedTextPath = textFilePath,
            previewSnippet = extraction.extractedText.take(420),
        )
        dao.upsertPdfDocument(pdfEntity)
        return pdfEntity
    }

    suspend fun generateQuestionsFromPdf(
        pdfId: String,
        chapterFocus: String,
        pageRange: String,
        count: Int,
        difficulty: Difficulty,
        types: List<QuestionType>,
        language: String,
    ): Result<List<GeneratedQuestionDraft>> {
        val pdf = dao.getPdfDocumentById(pdfId) ?: return Result.failure(IllegalStateException("PDF document not found."))
        if (pdf.extractedStatus != PdfExtractionStatus.READY.name || pdf.extractedTextPath.isNullOrBlank()) {
            return Result.failure(IllegalStateException("Cannot generate questions from an unprocessed PDF."))
        }
        val textFile = File(pdf.extractedTextPath)
        if (!textFile.exists()) return Result.failure(IllegalStateException("Extracted text cache missing. Re-import PDF."))
        val creds = getActiveAiCredentials()
            ?: return Result.failure(IllegalStateException("Configure an AI provider & API key in Settings first."))
        val sliced = pdfExtractor.sliceByPageRange(textFile.readText(Charsets.UTF_8), pdf.pageCount, pageRange)
        return aiService.generateQuestionsFromPdf(creds, sliced, chapterFocus, pageRange, count, difficulty, types, language)
    }

    suspend fun saveApprovedGeneratedBank(
        subjectId: String,
        bankTitle: String,
        chapter: String,
        drafts: List<GeneratedQuestionDraft>,
        language: String,
    ): String {
        require(subjectId.isNotBlank()) { "Choose or create a target subject first." }
        val bankId = saveBank(null, subjectId, bankTitle, chapter, "Generated from PDF and cached offline.")
        val now = System.currentTimeMillis()
        drafts.filter { it.selected }.forEach { draft ->
            val qId = "q_${UUID.randomUUID().toString().take(8)}"
            dao.upsertQuestion(
                QuestionEntity(
                    id = qId,
                    subjectId = subjectId,
                    bankId = bankId,
                    prompt = draft.prompt,
                    referenceAnswer = draft.referenceAnswer,
                    chapter = draft.chapter,
                    topic = chapter,
                    difficulty = draft.difficulty.name,
                    questionType = draft.questionType.name,
                    mcqOptionsJson = JsonListCodec.encodeStringList(draft.mcqOptions),
                    correctOptionIndex = draft.correctOptionIndex,
                    alternativeAnswersJson = JsonListCodec.encodeStringList(draft.acceptedAlternatives),
                    requiredConceptsJson = JsonListCodec.encodeStringList(draft.requiredConcepts),
                    sourceType = "PDF_AI",
                    createdAt = now,
                    updatedAt = now,
                )
            )
            dao.upsertRubric(
                EvaluationRubricEntity(
                    id = "rub_$qId",
                    questionId = qId,
                    requiredConceptsJson = JsonListCodec.encodeStringList(draft.requiredConcepts),
                    acceptedAlternativesJson = JsonListCodec.encodeStringList(draft.acceptedAlternatives),
                    commonMistakesJson = JsonListCodec.encodeStringList(draft.commonMistakes),
                    rubricCriteriaJson = JsonListCodec.encodeStringList(draft.rubricCriteria),
                    minimumScore = draft.minimumScore,
                    language = language,
                    rubricSource = RubricSource.AI.name,
                    updatedAt = now,
                )
            )
        }
        return bankId
    }

    /**
     * Strictly scopes question selection to the chosen subject/bank.
     * Cross-subject pooling occurs ONLY when [mixedSubjects] is explicitly true.
     */
    suspend fun createAndStartSession(
        subjectId: String?,
        bankId: String?,
        mixedSubjects: Boolean,
        targetDurationMinutes: Int,
        allowedQuestionType: String,
        requiredConsecutive: Int,
        selectionMode: SelectionMode,
        retryPolicy: RetryPolicy,
    ): Result<String> {
        val pool = when {
            mixedSubjects -> dao.getAllQuestionsWithRubrics()
            !bankId.isNullOrBlank() -> dao.getQuestionsWithRubricsByBank(bankId)
            !subjectId.isNullOrBlank() -> dao.getQuestionsWithRubricsBySubject(subjectId)
            else -> emptyList()
        }
        val filtered = if (allowedQuestionType == "ALL") {
            pool
        } else {
            pool.filter { it.question.questionType == allowedQuestionType }
        }
        if (filtered.isEmpty()) {
            return Result.failure(
                IllegalStateException(
                    if (mixedSubjects) "No questions exist yet."
                    else "No matching questions in the selected subject/bank."
                )
            )
        }
        val orderedIds = if (selectionMode == SelectionMode.RANDOM) {
            filtered.map { it.question.id }.shuffled()
        } else {
            filtered.map { it.question.id }
        }
        val bank = if (!mixedSubjects && !bankId.isNullOrBlank()) dao.getBankById(bankId) else null
        val subj = if (!mixedSubjects && !subjectId.isNullOrBlank()) dao.getSubjectById(subjectId) else null
        val sessionId = "sess_${UUID.randomUUID().toString().take(8)}"
        val session = StudySessionEntity(
            id = sessionId,
            subjectId = if (mixedSubjects) null else subj?.id ?: subjectId,
            bankId = if (mixedSubjects) null else bank?.id,
            bankTitleSnapshot = if (mixedSubjects) "Mixed Subjects" else bank?.title ?: "${subj?.nameEn ?: "Subject"} Questions",
            subjectNameSnapshot = if (mixedSubjects) "Mixed" else subj?.nameEn ?: "Subject",
            status = SessionStatus.ACTIVE.name,
            targetDurationMinutes = targetDurationMinutes,
            allowedQuestionType = allowedQuestionType,
            requiredConsecutiveCorrect = requiredConsecutive.coerceIn(1, 20),
            currentConsecutiveCorrect = 0,
            selectionMode = selectionMode.name,
            retryPolicy = retryPolicy.name,
            startedAt = System.currentTimeMillis(),
            elapsedSeconds = 0L,
            activeQuestionCursor = 0,
            activeQuestionOrderJson = JsonListCodec.encodeStringList(orderedIds),
        )
        dao.upsertSession(session)
        prefsRepo.setActiveFocusSessionId(sessionId)
        return Result.success(sessionId)
    }

    suspend fun updateSessionElapsed(sessionId: String, elapsedSeconds: Long) {
        val session = dao.getSessionById(sessionId) ?: return
        if (session.status == SessionStatus.ACTIVE.name || session.status == SessionStatus.UNLOCKING.name) {
            dao.updateSession(session.copy(elapsedSeconds = elapsedSeconds))
        }
    }

    suspend fun enterUnlockingState(sessionId: String) {
        val session = dao.getSessionById(sessionId) ?: return
        if (session.status == SessionStatus.ACTIVE.name) {
            dao.updateSession(session.copy(status = SessionStatus.UNLOCKING.name))
        }
    }

    suspend fun evaluateAndRecordUnlockAnswer(
        sessionId: String,
        questionWithRubric: QuestionWithRubric,
        userAnswer: String,
    ): EvaluationResult {
        val session = dao.getSessionById(sessionId)
            ?: return EvaluationResult(false, 0.0, EvaluationMode.OFFLINE_DETERMINISTIC, feedback = "Session not found.")
        val prefs = prefsRepo.preferences.first()
        val q = questionWithRubric.question
        val r = questionWithRubric.rubric
        val qType = runCatching { QuestionType.valueOf(q.questionType) }.getOrDefault(QuestionType.SHORT_ANSWER)
        val mcqOptions = JsonListCodec.decodeStringList(q.mcqOptionsJson)
        val combinedConcepts = (JsonListCodec.decodeStringList(r?.requiredConceptsJson) +
            JsonListCodec.decodeStringList(q.requiredConceptsJson)).distinct()
        val rubricData = EvaluationRubricData(
            requiredConcepts = combinedConcepts,
            acceptedAlternatives = (JsonListCodec.decodeStringList(r?.acceptedAlternativesJson) +
                JsonListCodec.decodeStringList(q.alternativeAnswersJson)).distinct(),
            commonMistakes = JsonListCodec.decodeStringList(r?.commonMistakesJson),
            rubricCriteria = JsonListCodec.decodeStringList(r?.rubricCriteriaJson),
            minimumScore = r?.minimumScore ?: prefs.defaultPassThreshold,
            language = r?.language ?: prefs.language.code,
            rubricSource = runCatching { RubricSource.valueOf(r?.rubricSource ?: RubricSource.BASIC_LOCAL.name) }
                .getOrDefault(RubricSource.BASIC_LOCAL),
        )

        val result = if (prefs.useOnlineAiEvaluation && qType != QuestionType.MCQ) {
            val creds = getActiveAiCredentials()
            if (creds != null) {
                aiService.evaluateAnswerSemantically(creds, q.prompt, q.referenceAnswer, rubricData, userAnswer, rubricData.minimumScore)
                    .getOrElse {
                        localEvaluator.evaluate(q.prompt, q.referenceAnswer, qType, mcqOptions, q.correctOptionIndex, rubricData, userAnswer)
                    }
            } else {
                localEvaluator.evaluate(q.prompt, q.referenceAnswer, qType, mcqOptions, q.correctOptionIndex, rubricData, userAnswer)
            }
        } else {
            localEvaluator.evaluate(q.prompt, q.referenceAnswer, qType, mcqOptions, q.correctOptionIndex, rubricData, userAnswer)
        }

        dao.insertAnswerIfAbsent(
            SessionAnswerEntity(
                id = "ans_${UUID.randomUUID()}",
                sessionId = sessionId,
                questionId = q.id,
                userAnswer = userAnswer.trim(),
                isCorrect = result.isCorrect,
                score = result.score,
                evaluationMode = result.evaluationMode.name,
                matchedConceptsJson = JsonListCodec.encodeStringList(result.matchedConcepts),
                missingConceptsJson = JsonListCodec.encodeStringList(result.missingConcepts),
            )
        )

        val todayKey = todayDateKey()
        val stat = dao.getDailyStat(todayKey) ?: StudyStatisticsDailyEntity(dateKey = todayKey)
        dao.upsertDailyStat(
            stat.copy(
                answersAttempted = stat.answersAttempted + 1,
                answersCorrect = stat.answersCorrect + if (result.isCorrect) 1 else 0,
            )
        )

        val retryPolicy = runCatching { RetryPolicy.valueOf(session.retryPolicy) }.getOrDefault(RetryPolicy.RESET_STREAK)
        val order = JsonListCodec.decodeStringList(session.activeQuestionOrderJson)
        val nextStreak = when {
            result.isCorrect -> session.currentConsecutiveCorrect + 1
            retryPolicy == RetryPolicy.RESET_STREAK -> 0
            else -> session.currentConsecutiveCorrect
        }
        val nextCursor = when {
            result.isCorrect -> if (order.isEmpty()) 0 else (session.activeQuestionCursor + 1) % order.size
            retryPolicy == RetryPolicy.REPEAT_QUESTION -> session.activeQuestionCursor
            else -> if (order.isEmpty()) 0 else (session.activeQuestionCursor + 1) % order.size
        }

        val unlocked = nextStreak >= session.requiredConsecutiveCorrect
        val updatedSession = session.copy(
            currentConsecutiveCorrect = nextStreak,
            activeQuestionCursor = nextCursor,
            status = if (unlocked) SessionStatus.COMPLETED.name else SessionStatus.UNLOCKING.name,
            endedAt = if (unlocked) System.currentTimeMillis() else null,
        )
        dao.updateSession(updatedSession)

        if (unlocked) {
            finalizeSessionMetrics(updatedSession, emergencyExit = false)
            prefsRepo.setActiveFocusSessionId(null)
        }
        return result
    }

    suspend fun triggerEmergencyExit(sessionId: String) {
        val session = dao.getSessionById(sessionId) ?: return
        if (session.status == SessionStatus.COMPLETED.name || session.status == SessionStatus.EMERGENCY_EXIT.name) return
        val updated = session.copy(status = SessionStatus.EMERGENCY_EXIT.name, endedAt = System.currentTimeMillis())
        dao.updateSession(updated)
        finalizeSessionMetrics(updated, emergencyExit = true)
        prefsRepo.setActiveFocusSessionId(null)
    }

    private suspend fun finalizeSessionMetrics(session: StudySessionEntity, emergencyExit: Boolean) {
        val minutes = (session.elapsedSeconds / 60L).toInt().coerceAtLeast(1)
        val todayKey = todayDateKey()
        val stat = dao.getDailyStat(todayKey) ?: StudyStatisticsDailyEntity(dateKey = todayKey)
        dao.upsertDailyStat(
            stat.copy(
                totalMinutes = stat.totalMinutes + minutes,
                sessionsCompleted = stat.sessionsCompleted + if (emergencyExit) 0 else 1,
                emergencyExits = stat.emergencyExits + if (emergencyExit) 1 else 0,
                longestStreak = maxOf(stat.longestStreak, session.currentConsecutiveCorrect),
            )
        )
        enqueueOutbox("SESSION", session.id, "UPSERT", JSONObject().put("id", session.id).toString())
    }

    suspend fun saveAiProviderConfig(providerId: String, baseUrl: String, modelName: String, newApiKey: String?, activate: Boolean) {
        val existing = dao.getAiProviderById(providerId) ?: return
        if (!newApiKey.isNullOrBlank()) vault.putSecret(KeystoreVault.aiKeyAlias(providerId), newApiKey.trim())
        dao.upsertAiProvider(
            existing.copy(
                baseUrl = baseUrl.trim(),
                modelName = modelName.trim(),
                hasEncryptedApiKey = vault.hasSecret(KeystoreVault.aiKeyAlias(providerId)),
                updatedAt = System.currentTimeMillis(),
            )
        )
        if (activate) dao.setActiveAiProvider(providerId)
    }

    suspend fun setActiveAiProvider(providerId: String) = dao.setActiveAiProvider(providerId)

    suspend fun getActiveAiCredentials(): ActiveAiCredentials? {
        val active = dao.getActiveAiProvider() ?: return null
        val key = vault.getSecret(KeystoreVault.aiKeyAlias(active.id))?.takeIf { it.isNotBlank() } ?: return null
        val type = runCatching { ProviderType.valueOf(active.providerType) }.getOrDefault(ProviderType.CUSTOM)
        return ActiveAiCredentials(type, active.baseUrl, active.modelName, key)
    }

    suspend fun testActiveAiProvider(baseUrl: String, modelName: String, providerType: ProviderType, typedKey: String?): Result<String> {
        val active = dao.getActiveAiProvider()
        val key = typedKey?.takeIf { it.isNotBlank() }
            ?: active?.let { vault.getSecret(KeystoreVault.aiKeyAlias(it.id)) }
            ?: return Result.failure(IllegalStateException("Enter an API key first."))
        return aiService.testConnection(ActiveAiCredentials(providerType, baseUrl, modelName, key))
    }

    suspend fun clearSyncQueue() = dao.clearSyncOutbox()

    private suspend fun enqueueOutbox(entityType: String, entityId: String, operation: String, payloadJson: String) {
        syncEngine.onEntityChanged(entityType, entityId, operation)
        if (syncEngine.isCloudSyncEnabled) {
            dao.enqueueSyncItem(
                SyncOutboxItemEntity(
                    id = "sync_${UUID.randomUUID()}",
                    entityType = entityType,
                    entityId = entityId,
                    operation = operation,
                    payloadJson = payloadJson,
                )
            )
        }
    }

    private fun todayDateKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
}
