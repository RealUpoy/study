package com.example.di

import android.content.Context
import com.example.data.local.FocusStudyDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FocusStudyRepository
import com.example.data.security.KeystoreVault
import com.example.domain.ai.AiProviderService
import com.example.domain.ai.MultiProviderAiService
import com.example.domain.evaluation.AnswerEvaluator
import com.example.domain.evaluation.LocalDeterministicEvaluator
import com.example.domain.pdf.AndroidPdfTextExtractor
import com.example.domain.sync.LocalOnlySyncEngine
import com.example.domain.sync.SyncEngine

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: FocusStudyDatabase by lazy {
        FocusStudyDatabase.getInstance(appContext)
    }

    val keystoreVault: KeystoreVault by lazy {
        KeystoreVault(appContext)
    }

    val preferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(appContext)
    }

    val localEvaluator: AnswerEvaluator by lazy {
        LocalDeterministicEvaluator()
    }

    val aiProviderService: AiProviderService by lazy {
        MultiProviderAiService()
    }

    val pdfTextExtractor: AndroidPdfTextExtractor by lazy {
        AndroidPdfTextExtractor(appContext)
    }

    val syncEngine: SyncEngine by lazy {
        LocalOnlySyncEngine()
    }

    val repository: FocusStudyRepository by lazy {
        FocusStudyRepository(
            context = appContext,
            dao = database.focusStudyDao(),
            vault = keystoreVault,
            prefsRepo = preferencesRepository,
            localEvaluator = localEvaluator,
            aiService = aiProviderService,
            pdfExtractor = pdfTextExtractor,
            syncEngine = syncEngine,
        )
    }
}
