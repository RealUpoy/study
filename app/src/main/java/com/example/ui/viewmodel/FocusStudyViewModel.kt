package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.FocusStudyApplication
import com.example.data.local.AiProviderConfigEntity
import com.example.data.local.PdfDocumentEntity
import com.example.data.local.QuestionBankEntity
import com.example.data.local.QuestionWithRubric
import com.example.data.local.StudySessionEntity
import com.example.data.local.StudyStatisticsDailyEntity
import com.example.data.local.SubjectEntity
import com.example.data.preferences.FocusUserPrefs
import com.example.data.repository.SubjectDeleteImpact
import com.example.domain.model.Difficulty
import com.example.domain.model.EvaluationResult
import com.example.domain.model.GeneratedQuestionDraft
import com.example.domain.model.ProviderType
import com.example.domain.model.QuestionType
import com.example.domain.model.RetryPolicy
import com.example.domain.model.SelectionMode
import com.example.service.FocusProtectionHelper
import com.example.service.FocusProtectionSnapshot
import com.example.service.FocusTimerForegroundService
import com.example.ui.i18n.AppLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface AsyncFeedback {
    data object Idle : AsyncFeedback
    data object Loading : AsyncFeedback
    data class Success(val message: String) : AsyncFeedback
    data class Error(val message: String) : AsyncFeedback
}

class FocusStudyViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as FocusStudyApplication).container
    val repository = container.repository
    private val prefsRepo = container.preferencesRepository

    val preferences: StateFlow<FocusUserPrefs> = repository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FocusUserPrefs())

    val subjects: StateFlow<List<SubjectEntity>> = repository.subjects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val questionBanks: StateFlow<List<QuestionBankEntity>> = repository.questionBanks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allQuestions: StateFlow<List<QuestionWithRubric>> = repository.allQuestionsWithRubrics
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pdfDocuments: StateFlow<List<PdfDocumentEntity>> = repository.pdfDocuments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sessions: StateFlow<List<StudySessionEntity>> = repository.sessions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dailyStats: StateFlow<List<StudyStatisticsDailyEntity>> = repository.dailyStats
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val aiProviders: StateFlow<List<AiProviderConfigEntity>> = repository.aiProviders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _protectionSnapshot = MutableStateFlow(FocusProtectionHelper.snapshot(application))
    val protectionSnapshot: StateFlow<FocusProtectionSnapshot> = _protectionSnapshot.asStateFlow()

    private val _pdfExtractState = MutableStateFlow<AsyncFeedback>(AsyncFeedback.Idle)
    val pdfExtractState: StateFlow<AsyncFeedback> = _pdfExtractState.asStateFlow()

    private val _lastImportedPdf = MutableStateFlow<PdfDocumentEntity?>(null)
    val lastImportedPdf: StateFlow<PdfDocumentEntity?> = _lastImportedPdf.asStateFlow()

    private val _aiGenState = MutableStateFlow<AsyncFeedback>(AsyncFeedback.Idle)
    val aiGenState: StateFlow<AsyncFeedback> = _aiGenState.asStateFlow()

    private val _generatedDrafts = MutableStateFlow<List<GeneratedQuestionDraft>>(emptyList())
    val generatedDrafts: StateFlow<List<GeneratedQuestionDraft>> = _generatedDrafts.asStateFlow()

    private val _connectionState = MutableStateFlow<AsyncFeedback>(AsyncFeedback.Idle)
    val connectionState: StateFlow<AsyncFeedback> = _connectionState.asStateFlow()

    private val _manualSaveState = MutableStateFlow<AsyncFeedback>(AsyncFeedback.Idle)
    val manualSaveState: StateFlow<AsyncFeedback> = _manualSaveState.asStateFlow()

    private val _ioFeedback = MutableStateFlow<AsyncFeedback>(AsyncFeedback.Idle)
    val ioFeedback: StateFlow<AsyncFeedback> = _ioFeedback.asStateFlow()

    private val _deleteImpact = MutableStateFlow<SubjectDeleteImpact?>(null)
    val deleteImpact: StateFlow<SubjectDeleteImpact?> = _deleteImpact.asStateFlow()

    private val _lastEvaluation = MutableStateFlow<EvaluationResult?>(null)
    val lastEvaluation: StateFlow<EvaluationResult?> = _lastEvaluation.asStateFlow()

    private val _isEvaluating = MutableStateFlow(false)
    val isEvaluating: StateFlow<Boolean> = _isEvaluating.asStateFlow()

    fun refreshPermissions() {
        _protectionSnapshot.value = FocusProtectionHelper.snapshot(getApplication())
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { prefsRepo.setLanguage(language) }
    }

    fun completeOnboarding() {
        viewModelScope.launch { prefsRepo.setOnboardingCompleted(true) }
    }

    fun saveSubject(
        id: String?,
        nameEn: String,
        nameFa: String,
        description: String,
        colorHex: String,
        iconName: String,
        onSaved: (String) -> Unit = {},
    ) {
        if (nameEn.isBlank() && nameFa.isBlank()) return
        val safeEn = nameEn.ifBlank { nameFa }
        viewModelScope.launch {
            val savedId = repository.saveSubject(id, safeEn, nameFa, description, colorHex, iconName)
            onSaved(savedId)
        }
    }

    fun requestSubjectDelete(subjectId: String) {
        viewModelScope.launch {
            _deleteImpact.value = repository.getSubjectDeleteImpact(subjectId)
        }
    }

    fun dismissSubjectDelete() {
        _deleteImpact.value = null
    }

    fun confirmSubjectDelete() {
        val target = _deleteImpact.value ?: return
        _deleteImpact.value = null
        viewModelScope.launch { repository.deleteSubject(target.subjectId) }
    }

    fun importSamplePack() {
        viewModelScope.launch {
            repository.importOptionalSamplePack()
            _ioFeedback.value = AsyncFeedback.Success("Sample Physics pack imported (fully editable & deletable).")
        }
    }

    fun saveBank(subjectId: String, title: String, chapter: String, onCreated: (String) -> Unit = {}) {
        if (title.isBlank() || subjectId.isBlank()) return
        viewModelScope.launch {
            val id = repository.saveBank(null, subjectId, title, chapter)
            onCreated(id)
        }
    }

    fun deleteBank(id: String) {
        viewModelScope.launch { repository.deleteBank(id) }
    }

    fun duplicateQuestion(questionId: String) {
        viewModelScope.launch {
            repository.duplicateQuestion(questionId)
            _ioFeedback.value = AsyncFeedback.Success("Question duplicated with its rubric.")
        }
    }

    fun deleteQuestion(id: String) {
        viewModelScope.launch { repository.deleteQuestion(id) }
    }

    fun exportBankToUri(uri: Uri, bankId: String?, subjectId: String?, asCsv: Boolean) {
        viewModelScope.launch {
            _ioFeedback.value = AsyncFeedback.Loading
            runCatching {
                val content = if (asCsv) {
                    repository.exportBankAsCsv(bankId, subjectId)
                } else {
                    repository.exportBankAsJson(bankId, subjectId)
                }
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open destination file.")
                }
            }.onSuccess {
                _ioFeedback.value = AsyncFeedback.Success(
                    if (asCsv) "Exported question bank as CSV." else "Exported question bank as JSON."
                )
            }.onFailure { err ->
                _ioFeedback.value = AsyncFeedback.Error(err.localizedMessage ?: "Export failed.")
            }
        }
    }

    fun importQuestionsFromUri(uri: Uri, subjectId: String, bankId: String?) {
        viewModelScope.launch {
            _ioFeedback.value = AsyncFeedback.Loading
            runCatching {
                val ctx = getApplication<Application>()
                val name = resolveFileName(ctx, uri)
                val raw = withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                        ?: error("Unable to read selected file.")
                }
                repository.importQuestionsIntoSubject(subjectId, bankId, raw, name).getOrThrow()
            }.onSuccess { res ->
                val skippedNote = if (res.skippedRows > 0) " (${res.skippedRows} invalid skipped)" else ""
                _ioFeedback.value = AsyncFeedback.Success("Imported ${res.questions.size} ${res.formatLabel} questions$skippedNote.")
            }.onFailure { err ->
                _ioFeedback.value = AsyncFeedback.Error(err.localizedMessage ?: "Import failed.")
            }
        }
    }

    fun clearIoFeedback() {
        _ioFeedback.value = AsyncFeedback.Idle
    }

    fun saveManualQuestion(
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
        alternatives: List<String>,
        requiredConcepts: List<String>,
        generateRubricOnline: Boolean,
        onDone: (Boolean) -> Unit,
    ) {
        viewModelScope.launch {
            _manualSaveState.value = AsyncFeedback.Loading
            runCatching {
                val lang = preferences.value.language.code
                val (_, aiEnriched) = repository.saveManualQuestion(
                    existingId = existingId,
                    subjectId = subjectId,
                    bankId = bankId,
                    prompt = prompt,
                    referenceAnswer = referenceAnswer,
                    chapter = chapter,
                    topic = topic,
                    difficulty = difficulty,
                    questionType = questionType,
                    mcqOptions = mcqOptions,
                    correctOptionIndex = correctOptionIndex,
                    alternativeAnswers = alternatives,
                    requiredConcepts = requiredConcepts,
                    generateAiRubric = generateRubricOnline,
                    language = lang,
                )
                aiEnriched
            }.onSuccess { aiEnriched ->
                _manualSaveState.value = AsyncFeedback.Success(
                    if (aiEnriched) "AI rubric cached offline" else "Saved offline"
                )
                onDone(aiEnriched)
            }.onFailure { err ->
                _manualSaveState.value = AsyncFeedback.Error(err.localizedMessage ?: "Save failed")
            }
        }
    }

    fun resetManualSaveState() {
        _manualSaveState.value = AsyncFeedback.Idle
    }

    fun importPdf(uri: Uri) {
        viewModelScope.launch {
            _pdfExtractState.value = AsyncFeedback.Loading
            val ctx = getApplication<Application>()
            val displayName = resolveFileName(ctx, uri) ?: "Imported.pdf"
            val entity = repository.importAndExtractPdf(uri, displayName, null)
            _lastImportedPdf.value = entity
            _pdfExtractState.value = when (entity.extractedStatus) {
                "READY" -> AsyncFeedback.Success(displayName)
                "EMPTY_OR_SCANNED" -> AsyncFeedback.Error("No selectable text found (likely scanned PDF).")
                else -> AsyncFeedback.Error("Could not read PDF file.")
            }
        }
    }

    fun generateQuestionsFromPdf(
        pdfId: String,
        chapterFocus: String,
        pageRange: String,
        count: Int,
        difficulty: Difficulty,
        types: List<QuestionType>,
    ) {
        viewModelScope.launch {
            _aiGenState.value = AsyncFeedback.Loading
            _generatedDrafts.value = emptyList()
            val result = repository.generateQuestionsFromPdf(
                pdfId = pdfId,
                chapterFocus = chapterFocus,
                pageRange = pageRange,
                count = count,
                difficulty = difficulty,
                types = types,
                language = preferences.value.language.code,
            )
            result.onSuccess { drafts ->
                _generatedDrafts.value = drafts
                _aiGenState.value = AsyncFeedback.Success("${drafts.size} questions generated")
            }.onFailure { err ->
                _aiGenState.value = AsyncFeedback.Error(err.localizedMessage ?: "Generation failed")
            }
        }
    }

    fun updateDraft(index: Int, updated: GeneratedQuestionDraft) {
        val list = _generatedDrafts.value.toMutableList()
        if (index in list.indices) {
            list[index] = updated
            _generatedDrafts.value = list
        }
    }

    fun removeDraft(index: Int) {
        val list = _generatedDrafts.value.toMutableList()
        if (index in list.indices) {
            list.removeAt(index)
            _generatedDrafts.value = list
        }
    }

    fun saveGeneratedBankOffline(
        subjectId: String,
        bankTitle: String,
        chapter: String,
        onSaved: (String) -> Unit,
    ) {
        viewModelScope.launch {
            val id = repository.saveApprovedGeneratedBank(
                subjectId = subjectId,
                bankTitle = bankTitle,
                chapter = chapter,
                drafts = _generatedDrafts.value,
                language = preferences.value.language.code,
            )
            _generatedDrafts.value = emptyList()
            _aiGenState.value = AsyncFeedback.Idle
            onSaved(id)
        }
    }

    fun startFocusSession(
        subjectId: String?,
        bankId: String?,
        mixedSubjects: Boolean,
        durationMinutes: Int,
        allowedType: String,
        requiredConsecutive: Int,
        selectionMode: SelectionMode,
        retryPolicy: RetryPolicy,
        onStarted: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        viewModelScope.launch {
            val result = repository.createAndStartSession(
                subjectId = subjectId,
                bankId = bankId,
                mixedSubjects = mixedSubjects,
                targetDurationMinutes = durationMinutes,
                allowedQuestionType = allowedType,
                requiredConsecutive = requiredConsecutive,
                selectionMode = selectionMode,
                retryPolicy = retryPolicy,
            )
            result.onSuccess { sessionId ->
                _lastEvaluation.value = null
                FocusTimerForegroundService.start(getApplication(), sessionId)
                onStarted(sessionId)
            }.onFailure { err ->
                onError(err.localizedMessage ?: "Could not start session.")
            }
        }
    }

    fun enterUnlocking(sessionId: String) {
        viewModelScope.launch {
            _lastEvaluation.value = null
            repository.enterUnlockingState(sessionId)
        }
    }

    fun evaluateUnlockAnswer(
        sessionId: String,
        questionWithRubric: QuestionWithRubric,
        userAnswer: String,
    ) {
        if (_isEvaluating.value) return
        viewModelScope.launch {
            _isEvaluating.value = true
            val result = repository.evaluateAndRecordUnlockAnswer(sessionId, questionWithRubric, userAnswer)
            _lastEvaluation.value = result
            _isEvaluating.value = false
            val updated = repository.getSessionById(sessionId)
            if (updated?.status == "COMPLETED") {
                FocusTimerForegroundService.stop(getApplication())
            }
        }
    }

    fun clearLastEvaluation() {
        _lastEvaluation.value = null
    }

    fun triggerEmergencyExit(sessionId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.triggerEmergencyExit(sessionId)
            FocusTimerForegroundService.stop(getApplication())
            onDone()
        }
    }

    fun saveAiConfig(providerId: String, baseUrl: String, modelName: String, newKey: String?, activate: Boolean) {
        viewModelScope.launch { repository.saveAiProviderConfig(providerId, baseUrl, modelName, newKey, activate) }
    }

    fun setActiveProvider(providerId: String) {
        viewModelScope.launch { repository.setActiveAiProvider(providerId) }
    }

    fun testAiConnection(providerType: ProviderType, baseUrl: String, modelName: String, typedKey: String?) {
        viewModelScope.launch {
            _connectionState.value = AsyncFeedback.Loading
            val res = repository.testActiveAiProvider(baseUrl, modelName, providerType, typedKey)
            _connectionState.value = res.fold(
                onSuccess = { AsyncFeedback.Success("Connected ($it)") },
                onFailure = { AsyncFeedback.Error(it.localizedMessage ?: "Connection failed") },
            )
        }
    }

    fun resetConnectionState() { _connectionState.value = AsyncFeedback.Idle }
    fun setPassThreshold(value: Double) { viewModelScope.launch { prefsRepo.setPassThreshold(value) } }
    fun setUseOnlineAiEvaluation(enabled: Boolean) { viewModelScope.launch { prefsRepo.setUseOnlineAiEvaluation(enabled) } }
    fun setImmersiveMode(enabled: Boolean) { viewModelScope.launch { prefsRepo.setImmersiveModeEnabled(enabled) } }
    fun setOverlayEnabled(enabled: Boolean) { viewModelScope.launch { prefsRepo.setOverlayBannerEnabled(enabled) } }
    fun setAccessibilityGuardEnabled(enabled: Boolean) { viewModelScope.launch { prefsRepo.setAccessibilityGuardEnabled(enabled) } }

    private fun resolveFileName(ctx: Application, uri: Uri): String? {
        return runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }
}
