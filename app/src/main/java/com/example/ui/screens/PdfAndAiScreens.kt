package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.PdfDocumentEntity
import com.example.data.local.SubjectEntity
import com.example.domain.model.Difficulty
import com.example.domain.model.GeneratedQuestionDraft
import com.example.domain.model.PdfExtractionStatus
import com.example.domain.model.QuestionType
import com.example.ui.components.FocusTopBar
import com.example.ui.components.GlassCard
import com.example.ui.components.HairlineRule
import com.example.ui.components.OverlineLabel
import com.example.ui.components.PrimaryGradientButton
import com.example.ui.components.StatusBadge
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AccentIndigo
import com.example.ui.theme.AccentMint
import com.example.ui.theme.DangerCoral
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.AsyncFeedback

@Composable
fun PdfImportScreen(
    recentPdfs: List<PdfDocumentEntity>,
    selectedPdf: PdfDocumentEntity?,
    extractState: AsyncFeedback,
    onBack: () -> Unit,
    onPdfPicked: (android.net.Uri) -> Unit,
    onProceedToAiGeneration: (pdfId: String) -> Unit,
) {
    val strings = LocalAppStrings.current
    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri -> if (uri != null) onPdfPicked(uri) },
    )

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        FocusTopBar(title = strings.pdfImportTitle, onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            GlassCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(WarningAmber.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(20.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(strings.pdfNoFileTitle, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            strings.pdfNoFileDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                OutlinedButton(
                    onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                    modifier = Modifier.fillMaxWidth().testTag("pick_pdf_button"),
                ) {
                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(strings.pickPdfButton)
                }
            }

            if (extractState is AsyncFeedback.Loading) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = AccentIndigo)
                    Text("Extracting PDF text locally...", style = MaterialTheme.typography.bodyMedium)
                }
            }

            selectedPdf?.let { pdf ->
                val isReady = pdf.extractedStatus == PdfExtractionStatus.READY.name
                GlassCard(
                    borderColor = if (isReady) AccentMint.copy(alpha = 0.4f) else DangerCoral.copy(alpha = 0.4f),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            imageVector = if (isReady) Icons.Outlined.CheckCircle else Icons.Outlined.Warning,
                            contentDescription = null,
                            tint = if (isReady) AccentMint else DangerCoral,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(pdf.displayName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        StatusBadge(
                            text = "${pdf.pageCount}p",
                            accent = if (isReady) AccentMint else WarningAmber,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (isReady) strings.pdfExtractionReady else "${strings.pdfExtractionFailed}\n${strings.pdfScannedWarning}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isReady) AccentMint else DangerCoral,
                    )
                    if (isReady && pdf.previewSnippet.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        OverlineLabel(strings.pdfPreviewLabel)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            pdf.previewSnippet,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 6,
                        )
                        Spacer(Modifier.height(14.dp))
                        PrimaryGradientButton(
                            text = strings.aiGenerateTitle,
                            testTag = "proceed_ai_gen_btn",
                            onClick = { onProceedToAiGeneration(pdf.id) },
                        )
                    }
                }
            }

            if (recentPdfs.isNotEmpty()) {
                OverlineLabel("Imported PDFs")
                HairlineRule()
                recentPdfs.forEach { pdf ->
                    val ready = pdf.extractedStatus == PdfExtractionStatus.READY.name
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = ready) { onProceedToAiGeneration(pdf.id) }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            Icons.Outlined.PictureAsPdf,
                            contentDescription = null,
                            tint = if (ready) AccentMint else WarningAmber,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(pdf.displayName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${pdf.pageCount} pages · ${pdf.extractedStatus}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted,
                            )
                        }
                    }
                    HairlineRule()
                }
            }
        }
    }
}

@Composable
fun AiQuestionGenerationScreen(
    pdf: PdfDocumentEntity?,
    subjects: List<SubjectEntity>,
    genState: AsyncFeedback,
    drafts: List<GeneratedQuestionDraft>,
    onCreateSubjectInline: (nameEn: String, nameFa: String, desc: String, colorHex: String, iconName: String, onSaved: (String) -> Unit) -> Unit,
    onBack: () -> Unit,
    onGenerate: (chapterFocus: String, pageRange: String, count: Int, difficulty: Difficulty, types: List<QuestionType>) -> Unit,
    onUpdateDraft: (Int, GeneratedQuestionDraft) -> Unit,
    onRemoveDraft: (Int) -> Unit,
    onSaveBankOffline: (subjectId: String, bankTitle: String, chapter: String) -> Unit,
) {
    val strings = LocalAppStrings.current
    val lang = LocalAppLanguage.current
    var chapterFocus by remember { mutableStateOf("") }
    var pageRange by remember(pdf) { mutableStateOf(if ((pdf?.pageCount ?: 1) > 1) "1-${pdf?.pageCount}" else "1-1") }
    var questionCount by remember { mutableIntStateOf(5) }
    var difficulty by remember { mutableStateOf(Difficulty.MEDIUM) }
    val selectedTypes = remember { mutableStateListOf(QuestionType.CONCEPTUAL, QuestionType.SHORT_ANSWER, QuestionType.MCQ) }
    var bankTitle by remember(pdf) { mutableStateOf(pdf?.displayName?.removeSuffix(".pdf") ?: "PDF Question Bank") }
    var subjectId by remember(subjects.size) { mutableStateOf(subjects.firstOrNull()?.id.orEmpty()) }
    var showInlineSubjectDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        FocusTopBar(title = strings.aiGenerateTitle, onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (pdf == null || pdf.extractedStatus != PdfExtractionStatus.READY.name) {
                GlassCard(borderColor = DangerCoral.copy(alpha = 0.4f)) {
                    Text(strings.pdfExtractionFailed, color = DangerCoral, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(strings.pdfScannedWarning, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = AccentIndigo, modifier = Modifier.size(18.dp))
                    Text(pdf.displayName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    StatusBadge("${pdf.pageCount}p", AccentMint)
                }
                Text(strings.aiRequiresProvider, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                HairlineRule()

                // Target Subject (required before saving) with inline creation
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OverlineLabel(strings.fieldSubject)
                    TextButton(
                        onClick = { showInlineSubjectDialog = true },
                        modifier = Modifier.testTag("ai_inline_new_subject_btn"),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = AccentIndigo)
                        Spacer(Modifier.width(4.dp))
                        Text(strings.addSubject, color = AccentIndigo)
                    }
                }
                if (subjects.isEmpty()) {
                    Text(
                        "Create a target subject before saving generated questions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = WarningAmber,
                    )
                } else {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        subjects.forEach { s ->
                            val label = if (lang == AppLanguage.FA && s.nameFa.isNotBlank()) s.nameFa else s.nameEn
                            FilterChip(
                                selected = subjectId == s.id,
                                onClick = { subjectId = s.id },
                                label = { Text(label) },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = chapterFocus,
                    onValueChange = { chapterFocus = it },
                    label = { Text(strings.fieldLessonFocus) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ai_chapter_focus_input"),
                )
                OutlinedTextField(
                    value = pageRange,
                    onValueChange = { pageRange = it },
                    label = { Text(strings.fieldPageRange) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("${strings.fieldQuestionCount}: $questionCount", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = questionCount.toFloat(),
                    onValueChange = { questionCount = it.toInt().coerceIn(1, 15) },
                    valueRange = 1f..15f,
                    steps = 13,
                )

                OverlineLabel(strings.fieldDifficulty)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Difficulty.entries.forEach { d ->
                        FilterChip(
                            selected = difficulty == d,
                            onClick = { difficulty = d },
                            label = { Text(d.name.lowercase().replaceFirstChar { it.uppercase() }) },
                        )
                    }
                }

                OverlineLabel(strings.fieldQuestionType)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    QuestionType.entries.forEach { t ->
                        val active = t in selectedTypes
                        FilterChip(
                            selected = active,
                            onClick = {
                                if (active && selectedTypes.size > 1) selectedTypes.remove(t)
                                else if (!active) selectedTypes.add(t)
                            },
                            label = { Text(t.name.replace("_", " ")) },
                        )
                    }
                }

                PrimaryGradientButton(
                    text = strings.generateQuestionsAction,
                    enabled = genState !is AsyncFeedback.Loading,
                    testTag = "run_ai_generation_btn",
                    onClick = {
                        onGenerate(
                            chapterFocus.ifBlank { "General" },
                            pageRange,
                            questionCount,
                            difficulty,
                            selectedTypes.toList(),
                        )
                    },
                )

                when (genState) {
                    is AsyncFeedback.Loading -> {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = AccentIndigo)
                            Text(strings.generationInProgress, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    is AsyncFeedback.Error -> Text(genState.message, color = DangerCoral, style = MaterialTheme.typography.bodyMedium)
                    is AsyncFeedback.Success -> Text(genState.message, color = AccentMint, style = MaterialTheme.typography.labelLarge)
                    else -> Unit
                }

                if (drafts.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    HairlineRule()
                    Text(strings.reviewGeneratedTitle, style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(
                        value = bankTitle,
                        onValueChange = { bankTitle = it },
                        label = { Text(strings.bankTitleLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    drafts.forEachIndexed { idx, draft ->
                        GlassCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = draft.selected,
                                    onCheckedChange = { onUpdateDraft(idx, draft.copy(selected = it)) },
                                )
                                Text(
                                    "${draft.questionType.name.replace("_", " ")} · ${draft.difficulty.name}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextMuted,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = { onRemoveDraft(idx) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = strings.delete, tint = DangerCoral, modifier = Modifier.size(18.dp))
                                }
                            }
                            OutlinedTextField(
                                value = draft.prompt,
                                onValueChange = { onUpdateDraft(idx, draft.copy(prompt = it)) },
                                label = { Text(strings.fieldQuestion) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(
                                value = draft.referenceAnswer,
                                onValueChange = { onUpdateDraft(idx, draft.copy(referenceAnswer = it)) },
                                label = { Text(strings.fieldReferenceAnswer) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    PrimaryGradientButton(
                        text = strings.approveAndSaveBank,
                        enabled = subjectId.isNotBlank() && bankTitle.isNotBlank() && drafts.any { it.selected },
                        testTag = "save_generated_bank_btn",
                        onClick = {
                            onSaveBankOffline(subjectId, bankTitle, chapterFocus.ifBlank { "PDF Import" })
                        },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showInlineSubjectDialog) {
        SubjectEditorDialog(
            initial = null,
            onDismiss = { showInlineSubjectDialog = false },
            onConfirm = { nameEn, nameFa, desc, colorHex, iconName ->
                onCreateSubjectInline(nameEn, nameFa, desc, colorHex, iconName) { createdId ->
                    subjectId = createdId
                }
                showInlineSubjectDialog = false
            },
        )
    }
}
