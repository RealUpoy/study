package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.QuestionBankEntity
import com.example.data.local.QuestionWithRubric
import com.example.data.local.SubjectEntity
import com.example.domain.model.Difficulty
import com.example.domain.model.QuestionType
import com.example.domain.util.JsonListCodec
import com.example.ui.components.FocusTopBar
import com.example.ui.components.HairlineRule
import com.example.ui.components.OverlineLabel
import com.example.ui.components.PrimaryGradientButton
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
fun ManualQuestionScreen(
    subjects: List<SubjectEntity>,
    banks: List<QuestionBankEntity>,
    initialSubjectId: String?,
    initialBankId: String?,
    existingQuestion: QuestionWithRubric?,
    saveState: AsyncFeedback,
    onCreateSubjectInline: (nameEn: String, nameFa: String, desc: String, colorHex: String, iconName: String, onSaved: (String) -> Unit) -> Unit,
    onBack: () -> Unit,
    onSave: (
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
    ) -> Unit,
) {
    val strings = LocalAppStrings.current
    val lang = LocalAppLanguage.current
    val q = existingQuestion?.question

    val defaultSubjectId = q?.subjectId
        ?: initialSubjectId?.takeIf { it.isNotBlank() }
        ?: banks.firstOrNull { it.id == initialBankId }?.subjectId
        ?: subjects.firstOrNull()?.id.orEmpty()

    var selectedSubjectId by remember(subjects.size, q?.id) {
        mutableStateOf(defaultSubjectId)
    }
    val subjectBanks = remember(banks, selectedSubjectId) {
        banks.filter { it.subjectId == selectedSubjectId }
    }
    var selectedBankId by remember(subjectBanks, q?.id) {
        mutableStateOf(
            q?.bankId
                ?: subjectBanks.firstOrNull { it.id == initialBankId }?.id
                ?: subjectBanks.firstOrNull()?.id.orEmpty()
        )
    }

    var prompt by remember(q?.id) { mutableStateOf(q?.prompt.orEmpty()) }
    var referenceAnswer by remember(q?.id) { mutableStateOf(q?.referenceAnswer.orEmpty()) }
    var chapter by remember(q?.id) { mutableStateOf(q?.chapter.orEmpty()) }
    var topic by remember(q?.id) { mutableStateOf(q?.topic.orEmpty()) }
    var difficulty by remember(q?.id) {
        mutableStateOf(runCatching { Difficulty.valueOf(q?.difficulty ?: "MEDIUM") }.getOrDefault(Difficulty.MEDIUM))
    }
    var questionType by remember(q?.id) {
        mutableStateOf(runCatching { QuestionType.valueOf(q?.questionType ?: "CONCEPTUAL") }.getOrDefault(QuestionType.CONCEPTUAL))
    }
    var alternativesText by remember(q?.id) {
        mutableStateOf(JsonListCodec.decodeStringList(q?.alternativeAnswersJson).joinToString("\n"))
    }
    var requiredConceptsText by remember(q?.id) {
        mutableStateOf(
            JsonListCodec.decodeStringList(q?.requiredConceptsJson)
                .ifEmpty { JsonListCodec.decodeStringList(existingQuestion?.rubric?.requiredConceptsJson) }
                .joinToString(", ")
        )
    }
    var mcqOptionsText by remember(q?.id) {
        mutableStateOf(JsonListCodec.decodeStringList(q?.mcqOptionsJson).joinToString("\n"))
    }
    var correctIdx by remember(q?.id) { mutableIntStateOf((q?.correctOptionIndex ?: 0).coerceAtLeast(0)) }
    var generateRubricOnline by remember { mutableStateOf(false) }
    var showInlineSubjectDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        FocusTopBar(
            title = if (q == null) strings.manualQuestionTitle else strings.edit,
            onBack = onBack,
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OverlineLabel(strings.fieldSubject)
                TextButton(
                    onClick = { showInlineSubjectDialog = true },
                    modifier = Modifier.testTag("manual_inline_new_subject_btn"),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = AccentIndigo)
                    Spacer(Modifier.width(4.dp))
                    Text(strings.addSubject, color = AccentIndigo)
                }
            }
            if (subjects.isEmpty()) {
                Text(
                    "Create a subject first using \"+ ${strings.addSubject}\" above.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = WarningAmber,
                )
            } else {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    subjects.forEach { subj ->
                        val label = if (lang == AppLanguage.FA && subj.nameFa.isNotBlank()) subj.nameFa else subj.nameEn
                        FilterChip(
                            selected = selectedSubjectId == subj.id,
                            onClick = {
                                selectedSubjectId = subj.id
                                selectedBankId = banks.firstOrNull { it.subjectId == subj.id }?.id.orEmpty()
                            },
                            label = { Text(label) },
                        )
                    }
                }
            }

            if (subjectBanks.isNotEmpty()) {
                OverlineLabel(strings.fieldBank)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    subjectBanks.forEach { b ->
                        FilterChip(
                            selected = selectedBankId == b.id,
                            onClick = { selectedBankId = b.id },
                            label = { Text(b.title) },
                        )
                    }
                }
            } else if (selectedSubjectId.isNotBlank()) {
                Text(
                    "A default question bank will be created automatically for this subject.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
            }

            HairlineRule()

            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = { Text(strings.fieldQuestion) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth().testTag("manual_question_prompt_input"),
            )
            OutlinedTextField(
                value = referenceAnswer,
                onValueChange = { referenceAnswer = it },
                label = { Text(strings.fieldReferenceAnswer) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth().testTag("manual_question_answer_input"),
            )
            OutlinedTextField(
                value = requiredConceptsText,
                onValueChange = { requiredConceptsText = it },
                label = { Text("Required concepts / keywords") },
                placeholder = { Text("Comma-separated (auto-extracted if left blank)") },
                modifier = Modifier.fillMaxWidth().testTag("manual_concepts_input"),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = chapter,
                    onValueChange = { chapter = it },
                    label = { Text(strings.bankChapterLabel) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = topic,
                    onValueChange = { topic = it },
                    label = { Text("Topic") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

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
                    FilterChip(
                        selected = questionType == t,
                        onClick = { questionType = t },
                        label = { Text(t.name.replace("_", " ")) },
                    )
                }
            }

            if (questionType == QuestionType.MCQ) {
                val parsedOpts = mcqOptionsText.lines().map(String::trim).filter(String::isNotEmpty)
                OutlinedTextField(
                    value = mcqOptionsText,
                    onValueChange = { mcqOptionsText = it },
                    label = { Text(strings.fieldMcqOptions) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (parsedOpts.isNotEmpty()) {
                    OverlineLabel(strings.correctOptionLabel)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        parsedOpts.forEachIndexed { idx, opt ->
                            FilterChip(
                                selected = correctIdx == idx,
                                onClick = { correctIdx = idx },
                                label = { Text("${idx + 1}. ${opt.take(16)}") },
                            )
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = alternativesText,
                    onValueChange = { alternativesText = it },
                    label = { Text(strings.fieldAlternatives) },
                    placeholder = { Text(strings.fieldAlternativesHint) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            HairlineRule()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(strings.generateRubricOnline, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = generateRubricOnline, onCheckedChange = { generateRubricOnline = it })
            }

            when (saveState) {
                is AsyncFeedback.Loading -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(strings.savingQuestion)
                    }
                }
                is AsyncFeedback.Success -> Text(saveState.message, color = AccentMint, style = MaterialTheme.typography.bodyMedium)
                is AsyncFeedback.Error -> Text(saveState.message, color = DangerCoral, style = MaterialTheme.typography.bodyMedium)
                else -> Unit
            }
        }

        Box(modifier = Modifier.padding(20.dp)) {
            PrimaryGradientButton(
                text = strings.save,
                enabled = selectedSubjectId.isNotBlank() &&
                    prompt.isNotBlank() &&
                    referenceAnswer.isNotBlank() &&
                    saveState !is AsyncFeedback.Loading,
                testTag = "manual_question_save_btn",
                onClick = {
                    val opts = mcqOptionsText.lines().map(String::trim).filter(String::isNotEmpty)
                    val alts = alternativesText.split('\n', ';').map(String::trim).filter(String::isNotEmpty)
                    val concepts = requiredConceptsText.split(',', '\n', ';').map(String::trim).filter(String::isNotEmpty)
                    onSave(
                        q?.id,
                        selectedSubjectId,
                        selectedBankId.ifBlank { null },
                        prompt,
                        referenceAnswer,
                        chapter,
                        topic,
                        difficulty,
                        questionType,
                        opts,
                        correctIdx.coerceIn(0, (opts.size - 1).coerceAtLeast(0)),
                        alts,
                        concepts,
                        generateRubricOnline,
                    )
                },
            )
        }
    }

    if (showInlineSubjectDialog) {
        SubjectEditorDialog(
            initial = null,
            onDismiss = { showInlineSubjectDialog = false },
            onConfirm = { nameEn, nameFa, desc, colorHex, iconName ->
                onCreateSubjectInline(nameEn, nameFa, desc, colorHex, iconName) { createdId ->
                    selectedSubjectId = createdId
                    selectedBankId = ""
                }
                showInlineSubjectDialog = false
            },
        )
    }
}
