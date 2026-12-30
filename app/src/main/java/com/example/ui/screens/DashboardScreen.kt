package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.QuestionBankEntity
import com.example.data.local.QuestionWithRubric
import com.example.data.local.StudySessionEntity
import com.example.data.local.StudyStatisticsDailyEntity
import com.example.data.local.SubjectEntity
import com.example.domain.model.SessionStatus
import com.example.service.FocusProtectionSnapshot
import com.example.ui.components.GlassCard
import com.example.ui.components.HairlineRule
import com.example.ui.components.LanguageTogglePill
import com.example.ui.components.OverlineLabel
import com.example.ui.components.PrimaryGradientButton
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.parseHexColor
import com.example.ui.components.resolveSubjectIcon
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AccentIndigo
import com.example.ui.theme.AccentMint
import com.example.ui.theme.DangerCoral
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.WarningAmber
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    subjects: List<SubjectEntity>,
    banks: List<QuestionBankEntity>,
    questions: List<QuestionWithRubric>,
    sessions: List<StudySessionEntity>,
    dailyStats: List<StudyStatisticsDailyEntity>,
    protection: FocusProtectionSnapshot,
    onStartStudying: (subjectId: String?) -> Unit,
    onOpenLibrarySubjects: () -> Unit,
    onOpenSubjectInLibrary: (subjectId: String) -> Unit,
    onImportSamplePack: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenPermissions: () -> Unit,
    onResumeActiveSession: (String) -> Unit,
) {
    val strings = LocalAppStrings.current
    val todayKey = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val todayStat = dailyStats.firstOrNull { it.dateKey == todayKey }
    val todayMinutes = todayStat?.totalMinutes ?: 0
    val bestStreak = dailyStats.maxOfOrNull { it.longestStreak } ?: 0
    val activeSession = sessions.firstOrNull {
        it.status == SessionStatus.ACTIVE.name || it.status == SessionStatus.UNLOCKING.name
    }

    val last7Days = remember(dailyStats) {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val map = dailyStats.associateBy { it.dateKey }
        (6 downTo 0).map { offset ->
            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -offset) }
            map[fmt.format(cal.time)]?.totalMinutes ?: 0
        }
    }
    val weeklyTotal = last7Days.sum()

    // Rank subjects by most recent session activity, then creation time
    val recentSubjects = remember(subjects, sessions) {
        val lastStudyMap = sessions
            .filter { !it.subjectId.isNullOrBlank() }
            .groupBy { it.subjectId!! }
            .mapValues { (_, list) -> list.maxOfOrNull { it.startedAt } ?: 0L }
        subjects.sortedWith(
            compareByDescending<SubjectEntity> { lastStudyMap[it.id] ?: 0L }
                .thenByDescending { it.updatedAt }
        )
    }

    val subjectMinutes = remember(sessions) {
        sessions.filter { !it.subjectId.isNullOrBlank() }
            .groupBy { it.subjectId!! }
            .mapValues { (_, list) ->
                list.sumOf { (it.elapsedSeconds / 60L).toInt().coerceAtLeast(if (it.status == SessionStatus.COMPLETED.name) 1 else 0) }
            }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
    ) {
        // Editorial top wordmark + language toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = strings.appName,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            LanguageTogglePill(current = language, onSelect = onLanguageChange)
        }

        Spacer(Modifier.height(10.dp))

        // Quiet single-line status summary + tappable protection chip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = "${strings.focusMinutesToday} ",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted,
                )
                Text(
                    text = "${todayMinutes}m",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text("·", color = TextMuted)
                Text(
                    text = "${bestStreak}d",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = strings.currentStreak.lowercase(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val protAccent = if (protection.activeCount >= 2) AccentMint else WarningAmber
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onOpenPermissions)
                    .testTag("dashboard_protection_pill")
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Shield,
                    contentDescription = strings.managePermissions,
                    tint = protAccent,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "${protection.activeCount}/4",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = protAccent,
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        HairlineRule()
        Spacer(Modifier.height(22.dp))

        // Active session recovery banner (only when one exists)
        if (activeSession != null) {
            GlassCard(
                containerColor = AccentMint.copy(alpha = 0.08f),
                borderColor = AccentMint.copy(alpha = 0.35f),
                onClick = { onResumeActiveSession(activeSession.id) },
                modifier = Modifier.fillMaxWidth().testTag("resume_active_session_card"),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = AccentMint)
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = strings.statusActive,
                            style = MaterialTheme.typography.labelMedium,
                            color = AccentMint,
                        )
                        Text(
                            text = activeSession.bankTitleSnapshot,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = AccentMint,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        // Primary editorial CTA
        PrimaryGradientButton(
            text = "${strings.startStudying}  →",
            testTag = "dashboard_start_study_btn",
            onClick = { onStartStudying(null) },
        )

        Spacer(Modifier.height(6.dp))
        Text(
            text = if (questions.isNotEmpty()) {
                "${subjects.size} ${strings.subjects.lowercase()} · ${banks.size} ${strings.banksCountSuffix} · ${questions.size} ${strings.questionsCountSuffix}"
            } else {
                strings.startStudyingSub
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            modifier = Modifier.padding(start = 2.dp),
        )

        Spacer(Modifier.height(28.dp))

        // Subjects list (hairline-divided editorial rows) or intentional empty state
        SectionHeader(
            title = if (recentSubjects.isEmpty()) strings.subjects else strings.subjects,
            actionLabel = if (recentSubjects.isNotEmpty()) strings.all else null,
            onAction = if (recentSubjects.isNotEmpty()) onOpenLibrarySubjects else null,
        )
        Spacer(Modifier.height(4.dp))
        HairlineRule()

        if (recentSubjects.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = strings.noSubjectsYet,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onOpenLibrarySubjects,
                        modifier = Modifier.weight(1f).testTag("empty_create_subject_btn"),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.addSubject, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onImportSamplePack,
                        modifier = Modifier.weight(1f).testTag("empty_import_sample_btn"),
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sample Pack", maxLines = 1)
                    }
                }
            }
            HairlineRule()
        } else {
            recentSubjects.take(5).forEach { subj ->
                val displayName = if (language == AppLanguage.FA && subj.nameFa.isNotBlank()) subj.nameFa else subj.nameEn
                val qCount = questions.count { it.question.subjectId == subj.id }
                val mins = subjectMinutes[subj.id] ?: 0
                val dotColor = parseHexColor(subj.colorHex)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenSubjectInLibrary(subj.id) }
                        .padding(vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(
                        imageVector = resolveSubjectIcon(subj.iconName),
                        contentDescription = null,
                        tint = dotColor,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                        }
                        if (subj.description.isNotBlank()) {
                            Text(
                                text = subj.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "${qCount}q",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        if (mins > 0) {
                            Text(
                                text = "${mins}m",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = TextMuted,
                            )
                        }
                    }
                }
                HairlineRule()
            }
        }

        Spacer(Modifier.height(26.dp))

        // Compact Weekly Spark-bar Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenStats)
                .testTag("dashboard_weekly_stats_row")
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OverlineLabel(text = "This week")
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "${weeklyTotal}m",
                        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "${strings.studyStatistics} →",
                        style = MaterialTheme.typography.labelMedium,
                        color = AccentIndigo,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
            }
            val maxVal = last7Days.maxOrNull()?.coerceAtLeast(15) ?: 15
            Canvas(
                modifier = Modifier
                    .width(126.dp)
                    .height(42.dp)
            ) {
                val count = last7Days.size
                val slot = size.width / count
                val barW = slot * 0.56f
                last7Days.forEachIndexed { idx, mins ->
                    val frac = (mins.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                    val h = (size.height * frac).coerceAtLeast(3.dp.toPx())
                    val x = idx * slot + (slot - barW) / 2f
                    val y = size.height - h
                    drawRoundRect(
                        color = if (mins > 0) AccentIndigo else SurfaceElevated,
                        topLeft = Offset(x, y),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                    )
                }
            }
        }

        if (sessions.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            HairlineRule()
            Spacer(Modifier.height(18.dp))
            SectionHeader(title = strings.recentSessions)
            Spacer(Modifier.height(4.dp))
            sessions.take(3).forEach { s ->
                RecentSessionRow(session = s)
                HairlineRule()
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun RecentSessionRow(session: StudySessionEntity) {
    val strings = LocalAppStrings.current
    val (label, accent) = when (session.status) {
        SessionStatus.COMPLETED.name -> strings.statusCompleted to AccentMint
        SessionStatus.EMERGENCY_EXIT.name -> strings.statusEmergency to DangerCoral
        else -> strings.statusActive to AccentIndigo
    }
    val dateFmt = remember { SimpleDateFormat("MMM d · HH:mm", Locale.getDefault()) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = session.bankTitleSnapshot,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${session.subjectNameSnapshot} · ${dateFmt.format(Date(session.startedAt))}",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            StatusBadge(text = label, accent = accent)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${(session.elapsedSeconds / 60L).coerceAtLeast(0)}m · ${session.currentConsecutiveCorrect}/${session.requiredConsecutiveCorrect}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = TextMuted,
            )
        }
    }
}
