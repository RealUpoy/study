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
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.domain.model.QuestionType
import com.example.domain.model.RetryPolicy
import com.example.domain.model.SelectionMode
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
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.WarningAmber

@Composable
fun SessionConfigScreen(
    subjects: List<SubjectEntity>,
    banks: List<QuestionBankEntity>,
    questions: List<QuestionWithRubric>,
    preselectedSubjectId: String?,
    preselectedBankId: String?,
    onCreateSubjectInline: (nameEn: String, nameFa: String, desc: String, colorHex: String, iconName: String, onSaved: (String) -> Unit) -> Unit,
    onAddQuestionForSubject: (subjectId: String?) -> Unit,
    onBack: () -> Unit,
    onLaunch: (
        subjectId: String?,
        bankId: String?,
        mixedSubjects: Boolean,
        durationMinutes: Int,
        allowedType: String,
        requiredConsecutive: Int,
        selectionMode: SelectionMode,
        retryPolicy: RetryPolicy,
    ) -> Unit,
) {
    val strings = LocalAppStrings.current
    val lang = LocalAppLanguage.current

    val initialBank = banks.firstOrNull { it.id == preselectedBankId }
    var mixedSubjects by remember { mutableStateOf(false) }
    var selectedSubjectId by remember(subjects.size, preselectedSubjectId, initialBank) {
        mutableStateOf(
            preselectedSubjectId?.takeIf { it.isNotBlank() }
                ?: initialBank?.subjectId
                ?: subjects.firstOrNull()?.id.orEmpty()
        )
    }

    // Strict subject isolation: NEVER fall back to banks from another subject
    val subjectBanks = remember(banks, selectedSubjectId) {
        banks.filter { it.subjectId == selectedSubjectId }
    }
    var selectedBankId by remember(subjectBanks, preselectedBankId) {
        mutableStateOf(
            subjectBanks.firstOrNull { it.id == preselectedBankId }?.id.orEmpty()
        )
    }

    var durationMinutes by remember { mutableIntStateOf(25) }
    var allowedType by remember { mutableStateOf("ALL") }
    var requiredConsecutive by remember { mutableIntStateOf(3) }
    var selectionMode by remember { mutableStateOf(SelectionMode.RANDOM) }
    var retryPolicy by remember { mutableStateOf(RetryPolicy.RESET_STREAK) }
    var showInlineSubjectDialog by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val matchingQuestions = remember(questions, mixedSubjects, selectedSubjectId, selectedBankId, allowedType) {
        val base = when {
            mixedSubjects -> questions
            selectedBankId.isNotBlank() -> questions.filter { it.question.bankId == selectedBankId }
            selectedSubjectId.isNotBlank() -> questions.filter { it.question.subjectId == selectedSubjectId }
            else -> emptyList()
        }
        if (allowedType == "ALL") base else base.filter { it.question.questionType == allowedType }
    }

    val durationPresets = listOf(0, 15, 25, 45, 60, 90)
    val consecutivePresets = listOf(1, 3, 5)

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        FocusTopBar(title = strings.sessionConfigTitle, onBack = onBack)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Explicit opt-in Mixed-Subject mode (OFF by default)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Mixed-Subject Session", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Off by default to keep unlocking strictly inside one subject.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                    )
                }
                Switch(
                    checked = mixedSubjects,
                    onCheckedChange = {
                        mixedSubjects = it
                        errorMessage = null
                    },
                    modifier = Modifier.testTag("mixed_subjects_toggle"),
                )
            }
            HairlineRule()

            if (!mixedSubjects) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OverlineLabel(strings.selectSubject)
                    TextButton(onClick = { showInlineSubjectDialog = true }) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = AccentIndigo)
                        Spacer(Modifier.width(4.dp))
                        Text(strings.addSubject, color = AccentIndigo)
                    }
                }
                if (subjects.isEmpty()) {
                    Text(strings.noSubjectsYet, color = WarningAmber, style = MaterialTheme.typography.bodyMedium)
                } else {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        subjects.forEach { subj ->
                            val label = if (lang == AppLanguage.FA && subj.nameFa.isNotBlank()) subj.nameFa else subj.nameEn
                            val count = questions.count { it.question.subjectId == subj.id }
                            FilterChip(
                                selected = selectedSubjectId == subj.id,
                                onClick = {
                                    selectedSubjectId = subj.id
                                    selectedBankId = ""
                                    errorMessage = null
                                },
                                label = { Text("$label ($count)") },
                            )
                        }
                    }

                    if (subjectBanks.isNotEmpty()) {
                        OverlineLabel(strings.selectBank)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            FilterChip(
                                selected = selectedBankId.isBlank(),
                                onClick = { selectedBankId = "" },
                                label = { Text("${strings.all} (${questions.count { it.question.subjectId == selectedSubjectId }})") },
                            )
                            subjectBanks.forEach { bank ->
                                val cnt = questions.count { it.question.bankId == bank.id }
                                FilterChip(
                                    selected = selectedBankId == bank.id,
                                    onClick = { selectedBankId = bank.id },
                                    label = { Text("${bank.title} ($cnt)") },
                                )
                            }
                        }
                    }
                }
                if (selectedSubjectId.isNotBlank() && matchingQuestions.isEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "No matching questions in this subject.",
                            color = WarningAmber,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { onAddQuestionForSubject(selectedSubjectId) }) {
                            Text(strings.createQuestionManual, color = AccentIndigo)
                        }
                    }
                }
                HairlineRule()
            }

            // Duration
            OverlineLabel(strings.studyDuration)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                durationPresets.forEach { mins ->
                    FilterChip(
                        selected = durationMinutes == mins,
                        onClick = { durationMinutes = mins },
                        label = { Text(if (mins == 0) strings.openEndedDuration else "$mins ${strings.minutesSuffix}") },
                    )
                }
            }
            HairlineRule()

            // Required consecutive correct answers
            OverlineLabel(strings.requiredConsecutive)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                consecutivePresets.forEach { preset ->
                    FilterChip(
                        selected = requiredConsecutive == preset,
                        onClick = { requiredConsecutive = preset },
                        label = { Text("$preset") },
                        modifier = Modifier.testTag("consecutive_preset_$preset"),
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = { if (requiredConsecutive > 1) requiredConsecutive-- },
                    modifier = Modifier.testTag("consecutive_dec_btn"),
                ) {
                    Icon(Icons.Outlined.Remove, contentDescription = "Decrease", tint = AccentIndigo)
                }
                Text(
                    text = "$requiredConsecutive",
                    style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = AccentMint,
                )
                IconButton(
                    onClick = { if (requiredConsecutive < 20) requiredConsecutive++ },
                    modifier = Modifier.testTag("consecutive_inc_btn"),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "Increase", tint = AccentIndigo)
                }
            }
            HairlineRule()

            // Question Type
            OverlineLabel(strings.unlockChallengeType)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = allowedType == "ALL",
                    onClick = { allowedType = "ALL" },
                    label = { Text(strings.challengeAllTypes) },
                )
                QuestionType.entries.forEach { qt ->
                    FilterChip(
                        selected = allowedType == qt.name,
                        onClick = { allowedType = qt.name },
                        label = { Text(qt.name.replace("_", " ")) },
                    )
                }
            }

            // Selection Order
            OverlineLabel(strings.questionSelectionMode)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectionMode == SelectionMode.RANDOM,
                    onClick = { selectionMode = SelectionMode.RANDOM },
                    label = { Text(strings.selectionRandom) },
                )
                FilterChip(
                    selected = selectionMode == SelectionMode.SEQUENTIAL,
                    onClick = { selectionMode = SelectionMode.SEQUENTIAL },
                    label = { Text(strings.selectionSequential) },
                )
            }

            // Retry Policy
            OverlineLabel(strings.retryPolicyLabel)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = retryPolicy == RetryPolicy.RESET_STREAK,
                    onClick = { retryPolicy = RetryPolicy.RESET_STREAK },
                    label = { Text(strings.retryResetStreak) },
                )
                FilterChip(
                    selected = retryPolicy == RetryPolicy.REPEAT_QUESTION,
                    onClick = { retryPolicy = RetryPolicy.REPEAT_QUESTION },
                    label = { Text(strings.retryRepeatQuestion) },
                )
                FilterChip(
                    selected = retryPolicy == RetryPolicy.KEEP_STREAK_NEW_QUESTION,
                    onClick = { retryPolicy = RetryPolicy.KEEP_STREAK_NEW_QUESTION },
                    label = { Text(strings.retryKeepStreakNew) },
                )
            }

            Text(
                text = "Available questions: ${matchingQuestions.size}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = if (matchingQuestions.isNotEmpty()) AccentMint else WarningAmber,
            )

            errorMessage?.let { Text(it, color = DangerCoral, style = MaterialTheme.typography.bodySmall) }
        }

        Box(modifier = Modifier.padding(20.dp)) {
            PrimaryGradientButton(
                text = strings.launchFocusSession,
                enabled = matchingQuestions.isNotEmpty(),
                testTag = "launch_focus_session_btn",
                onClick = {
                    errorMessage = null
                    onLaunch(
                        if (mixedSubjects) null else selectedSubjectId.ifBlank { null },
                        if (mixedSubjects) null else selectedBankId.ifBlank { null },
                        mixedSubjects,
                        durationMinutes,
                        allowedType,
                        requiredConsecutive,
                        selectionMode,
                        retryPolicy,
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
