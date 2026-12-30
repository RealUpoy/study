package com.example.ui.screens

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.OfflineBolt
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.data.local.QuestionWithRubric
import com.example.data.local.StudySessionEntity
import com.example.domain.model.EvaluationResult
import com.example.domain.model.QuestionType
import com.example.domain.model.SessionStatus
import com.example.domain.util.JsonListCodec
import com.example.ui.components.EvaluationModeBadge
import com.example.ui.components.FocusTopBar
import com.example.ui.components.GlassCard
import com.example.ui.components.HairlineRule
import com.example.ui.components.OverlineLabel
import com.example.ui.components.PrimaryGradientButton
import com.example.ui.components.StatusBadge
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AccentIndigo
import com.example.ui.theme.AccentMint
import com.example.ui.theme.DangerCoral
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianDeep
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextChalk
import com.example.ui.theme.TextMuted
import com.example.ui.theme.WarningAmber
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FocusModeScreen(
    session: StudySessionEntity?,
    immersiveEnabled: Boolean,
    openEmergencyImmediately: Boolean,
    onFinishAndUnlock: () -> Unit,
    onEmergencyExit: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val activity = context as? Activity
    var showEmergencyDialog by remember(openEmergencyImmediately) { mutableStateOf(openEmergencyImmediately) }

    BackHandler(enabled = true) { showEmergencyDialog = true }

    DisposableEffect(immersiveEnabled) {
        val window = activity?.window
        if (window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (immersiveEnabled) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                if (immersiveEnabled) {
                    WindowCompat.getInsetsController(window, window.decorView)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
    }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val clockFmt = remember { SimpleDateFormat("HH:mm", Locale.US) }
    val secsFmt = remember { SimpleDateFormat("ss", Locale.US) }
    val dateFmt = remember { SimpleDateFormat("EEEE, MMM d", Locale.getDefault()) }

    val startedAt = session?.startedAt ?: nowMs
    val elapsedSec = ((nowMs - startedAt) / 1000L).coerceAtLeast(session?.elapsedSeconds ?: 0L)
    val targetSec = (session?.targetDurationMinutes ?: 0) * 60L
    val remainingSec = if (targetSec > 0) (targetSec - elapsedSec).coerceAtLeast(0L) else 0L
    val progress = if (targetSec > 0) (elapsedSec.toFloat() / targetSec.toFloat()).coerceIn(0f, 1f) else 0.5f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianDeep)
            .padding(horizontal = 24.dp, vertical = 28.dp),
    ) {
        // Minimal monochrome status indicators
        Row(
            modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Outlined.Shield, contentDescription = null, tint = AccentMint, modifier = Modifier.size(14.dp))
                Text(strings.protectionActiveLabel, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Outlined.OfflineBolt, contentDescription = null, tint = TextMuted, modifier = Modifier.size(14.dp))
                Text(strings.offlineModeLabel, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
        }

        // Pure editorial clock face with razor-thin muted amber arc (zero glow)
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(modifier = Modifier.size(272.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 2.5.dp.toPx()
                    drawCircle(
                        color = HairlineBorder,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    drawArc(
                        color = AccentIndigo,
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Butt),
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = clockFmt.format(Date(nowMs)),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 62.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextChalk,
                    )
                    Text(
                        text = ":${secsFmt.format(Date(nowMs))}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 15.sp,
                        color = TextMuted,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = dateFmt.format(Date(nowMs)),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                    )
                }
            }

            Spacer(Modifier.height(32.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(36.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    OverlineLabel(strings.elapsedLabel)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = formatHms(elapsedSec),
                        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = TextChalk,
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    OverlineLabel(if (targetSec > 0) strings.remainingLabel else strings.openEndedLabel)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (targetSec > 0) formatHms(remainingSec) else "∞",
                        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = AccentIndigo,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = listOfNotNull(
                    session?.subjectNameSnapshot?.takeIf(String::isNotBlank),
                    session?.bankTitleSnapshot?.takeIf(String::isNotBlank),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PrimaryGradientButton(
                text = strings.finishAndUnlock,
                testTag = "focus_finish_unlock_btn",
                onClick = onFinishAndUnlock,
            )
            TextButton(
                onClick = { showEmergencyDialog = true },
                modifier = Modifier.testTag("focus_emergency_btn"),
            ) {
                Icon(Icons.Outlined.Warning, contentDescription = null, tint = DangerCoral.copy(alpha = 0.7f), modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    strings.emergencyExitHoldHint,
                    color = DangerCoral.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }

    if (showEmergencyDialog) {
        AlertDialog(
            onDismissRequest = { showEmergencyDialog = false },
            title = { Text(strings.emergencyExitTitle) },
            text = { Text(strings.emergencyExitWarning) },
            confirmButton = {
                Button(
                    onClick = {
                        showEmergencyDialog = false
                        onEmergencyExit()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerCoral, contentColor = ObsidianDeep),
                    modifier = Modifier.testTag("confirm_emergency_exit_btn"),
                ) { Text(strings.emergencyExitConfirm) }
            },
            dismissButton = {
                TextButton(onClick = { showEmergencyDialog = false }) { Text(strings.cancel) }
            },
        )
    }
}

@Composable
fun UnlockChallengeScreen(
    session: StudySessionEntity?,
    allQuestions: List<QuestionWithRubric>,
    lastEvaluation: EvaluationResult?,
    isEvaluating: Boolean,
    onBackToFocus: () -> Unit,
    onSubmitAnswer: (QuestionWithRubric, String) -> Unit,
    onNextQuestion: () -> Unit,
    onFinishedToDashboard: () -> Unit,
    onEmergencyExit: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var userAnswer by remember { mutableStateOf("") }
    var showEmergencyDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = session?.status != SessionStatus.COMPLETED.name) {
        onBackToFocus()
    }

    if (session?.status == SessionStatus.COMPLETED.name) {
        Box(
            modifier = Modifier.fillMaxSize().background(ObsidianBg).padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier.size(72.dp).clip(CircleShape).background(AccentMint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.LockOpen, contentDescription = null, tint = AccentMint, modifier = Modifier.size(34.dp))
                }
                Spacer(Modifier.height(22.dp))
                Text(strings.unlockCompleteTitle, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                Text(
                    strings.unlockCompleteBody,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(18.dp))
                StatusBadge(
                    text = "${session.currentConsecutiveCorrect}/${session.requiredConsecutiveCorrect} · ${formatHms(session.elapsedSeconds)}",
                    accent = AccentMint,
                )
                Spacer(Modifier.height(30.dp))
                PrimaryGradientButton(
                    text = strings.returnToDashboard,
                    testTag = "unlock_return_dashboard_btn",
                    onClick = onFinishedToDashboard,
                )
            }
        }
        return
    }

    val questionOrder = remember(session?.activeQuestionOrderJson) {
        JsonListCodec.decodeStringList(session?.activeQuestionOrderJson)
    }
    val cursor = session?.activeQuestionCursor ?: 0
    val currentQuestionId = questionOrder.getOrNull(cursor % questionOrder.size.coerceAtLeast(1))
    val currentItem = remember(allQuestions, currentQuestionId, session?.bankId, session?.subjectId) {
        allQuestions.firstOrNull { it.question.id == currentQuestionId }
            ?: session?.bankId?.let { bid -> allQuestions.firstOrNull { it.question.bankId == bid } }
            ?: session?.subjectId?.let { sid -> allQuestions.firstOrNull { it.question.subjectId == sid } }
    }

    val target = session?.requiredConsecutiveCorrect ?: 1
    val streak = session?.currentConsecutiveCorrect ?: 0
    val isQuestionPersian = remember(currentItem?.question?.prompt) {
        containsPersian(currentItem?.question?.prompt.orEmpty())
    }

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        FocusTopBar(
            title = strings.unlockTitle,
            onBack = onBackToFocus,
            actions = {
                TextButton(onClick = { showEmergencyDialog = true }) {
                    Text(strings.emergencyExitHoldHint, color = DangerCoral.copy(alpha = 0.85f))
                }
            },
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Clean horizontal streak bar
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OverlineLabel(strings.streakProgressLabel)
                    Text(
                        text = "$streak / $target",
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = AccentMint,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    repeat(target.coerceAtMost(14)) { idx ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (idx < streak) AccentMint else HairlineBorder)
                        )
                    }
                }
            }

            HairlineRule()

            if (currentItem == null) {
                Text("No questions available in this session's pool.", color = WarningAmber)
            } else {
                val q = currentItem.question
                val qType = runCatching { QuestionType.valueOf(q.questionType) }.getOrDefault(QuestionType.SHORT_ANSWER)
                val mcqOptions = remember(q.mcqOptionsJson) { JsonListCodec.decodeStringList(q.mcqOptionsJson) }

                CompositionLocalProvider(
                    LocalLayoutDirection provides if (isQuestionPersian) LayoutDirection.Rtl else LayoutDirection.Ltr
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "${q.questionType.replace("_", " ")} · ${q.difficulty}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                        )
                        Text(
                            text = q.prompt,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }

                    if (lastEvaluation == null) {
                        if (qType == QuestionType.MCQ && mcqOptions.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                mcqOptions.forEachIndexed { idx, opt ->
                                    val selected = userAnswer == idx.toString()
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { userAnswer = idx.toString() }
                                            .border(
                                                width = 1.dp,
                                                color = if (selected) AccentIndigo else HairlineBorder,
                                                shape = RoundedCornerShape(10.dp),
                                            ),
                                        color = if (selected) AccentIndigo.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
                                        shape = RoundedCornerShape(10.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            RadioButton(selected = selected, onClick = { userAnswer = idx.toString() })
                                            Text(opt, style = MaterialTheme.typography.bodyLarge)
                                        }
                                    }
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = userAnswer,
                                onValueChange = { userAnswer = it },
                                label = { Text(strings.yourAnswerLabel) },
                                placeholder = { Text(strings.yourAnswerPlaceholder) },
                                minLines = 3,
                                modifier = Modifier.fillMaxWidth().testTag("unlock_answer_input"),
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(strings.mathSymbolsHint, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                listOf("=", "^", "√", "π", "×", "÷", "≤", "≥", "→").forEach { sym ->
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(SurfaceElevated)
                                            .border(1.dp, HairlineBorder, RoundedCornerShape(6.dp))
                                            .clickable { userAnswer += sym }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(sym, fontFamily = JetBrainsMonoFontFamily)
                                    }
                                }
                            }
                        }
                    }
                }

                if (lastEvaluation != null) {
                    val accent = if (lastEvaluation.isCorrect) AccentMint else DangerCoral
                    GlassCard(
                        containerColor = accent.copy(alpha = 0.07f),
                        borderColor = accent.copy(alpha = 0.35f),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(
                                    imageVector = if (lastEvaluation.isCorrect) Icons.Outlined.CheckCircle else Icons.Outlined.Warning,
                                    contentDescription = null,
                                    tint = accent,
                                )
                                Text(
                                    text = if (lastEvaluation.isCorrect) strings.correctVerdict else strings.incorrectVerdict,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = accent,
                                )
                            }
                            Text(
                                text = "${(lastEvaluation.score * 100).toInt()}%",
                                style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = accent,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        EvaluationModeBadge(mode = lastEvaluation.evaluationMode)
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { lastEvaluation.score.toFloat().coerceIn(0f, 1f) },
                            color = accent,
                            trackColor = HairlineBorder,
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                        )
                        if (lastEvaluation.feedback.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(lastEvaluation.feedback, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (lastEvaluation.matchedConcepts.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "${strings.matchedConcepts}: ${lastEvaluation.matchedConcepts.joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = AccentMint,
                            )
                        }
                        if (lastEvaluation.missingConcepts.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "${strings.missingConcepts}: ${lastEvaluation.missingConcepts.joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = WarningAmber,
                            )
                        }
                        if (!lastEvaluation.isCorrect) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "${strings.referenceAnswerLabel}: ${q.referenceAnswer}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        Box(modifier = Modifier.padding(20.dp)) {
            if (isEvaluating) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AccentIndigo)
                }
            } else if (lastEvaluation != null) {
                PrimaryGradientButton(
                    text = strings.nextQuestion,
                    testTag = "unlock_next_question_btn",
                    onClick = {
                        userAnswer = ""
                        onNextQuestion()
                    },
                )
            } else if (currentItem != null) {
                PrimaryGradientButton(
                    text = strings.submitAnswer,
                    enabled = userAnswer.isNotBlank(),
                    testTag = "unlock_submit_answer_btn",
                    onClick = { onSubmitAnswer(currentItem, userAnswer) },
                )
            }
        }
    }

    if (showEmergencyDialog) {
        AlertDialog(
            onDismissRequest = { showEmergencyDialog = false },
            title = { Text(strings.emergencyExitTitle) },
            text = { Text(strings.emergencyExitWarning) },
            confirmButton = {
                Button(
                    onClick = {
                        showEmergencyDialog = false
                        onEmergencyExit()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerCoral, contentColor = ObsidianDeep),
                ) { Text(strings.emergencyExitConfirm) }
            },
            dismissButton = {
                TextButton(onClick = { showEmergencyDialog = false }) { Text(strings.cancel) }
            },
        )
    }
}

private fun formatHms(totalSeconds: Long): String {
    val hrs = totalSeconds / 3600
    val mins = (totalSeconds % 3600) / 60
    val secs = totalSeconds % 60
    return if (hrs > 0) "%d:%02d:%02d".format(hrs, mins, secs) else "%02d:%02d".format(mins, secs)
}

private fun containsPersian(text: String): Boolean =
    text.any { it in '\u0600'..'\u06FF' }
