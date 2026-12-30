package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.OfflineBolt
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.local.AiProviderConfigEntity
import com.example.data.local.StudySessionEntity
import com.example.data.local.StudyStatisticsDailyEntity
import com.example.data.preferences.FocusUserPrefs
import com.example.domain.model.ProviderType
import com.example.domain.model.SessionStatus
import com.example.service.FocusProtectionSnapshot
import com.example.ui.components.FocusTopBar
import com.example.ui.components.HairlineRule
import com.example.ui.components.LanguageTogglePill
import com.example.ui.components.OverlineLabel
import com.example.ui.components.StatusBadge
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
import com.example.ui.viewmodel.AsyncFeedback
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    sessions: List<StudySessionEntity>,
    onOpenStatistics: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val dayFmt = remember { SimpleDateFormat("EEEE, MMM d", Locale.getDefault()) }
    val grouped = remember(sessions) {
        sessions.groupBy { dayFmt.format(Date(it.startedAt)) }
    }

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        FocusTopBar(
            title = strings.navStats,
            actions = {
                TextButton(
                    onClick = onOpenStatistics,
                    modifier = Modifier.testTag("history_open_stats_btn"),
                ) {
                    Icon(Icons.Outlined.BarChart, contentDescription = null, tint = AccentIndigo, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.studyStatistics, color = AccentIndigo)
                }
            },
        )
        if (sessions.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 32.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(strings.noSessionsYet, style = MaterialTheme.typography.titleMedium)
                Text(strings.noSessionsHint, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            ) {
                grouped.forEach { (dateLabel, list) ->
                    item(key = "hdr_$dateLabel") {
                        Spacer(Modifier.height(10.dp))
                        OverlineLabel(text = dateLabel)
                        Spacer(Modifier.height(6.dp))
                        HairlineRule()
                    }
                    items(list, key = { it.id }) { session ->
                        RecentSessionRow(session = session)
                        HairlineRule()
                    }
                }
                item { Spacer(Modifier.height(20.dp)) }
            }
        }
    }
}

@Composable
fun StatisticsScreen(
    sessions: List<StudySessionEntity>,
    dailyStats: List<StudyStatisticsDailyEntity>,
    onBack: (() -> Unit)?,
) {
    val strings = LocalAppStrings.current
    val totalMinutes = dailyStats.sumOf { it.totalMinutes }
    val totalAttempts = dailyStats.sumOf { it.answersAttempted }
    val totalCorrect = dailyStats.sumOf { it.answersCorrect }
    val accuracy = if (totalAttempts > 0) (totalCorrect * 100) / totalAttempts else 0
    val completedCount = sessions.count { it.status == SessionStatus.COMPLETED.name }
    val emergencyCount = sessions.count { it.status == SessionStatus.EMERGENCY_EXIT.name }

    val last7Days = remember(dailyStats) {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val labelFmt = SimpleDateFormat("EEE", Locale.getDefault())
        val map = dailyStats.associateBy { it.dateKey }
        (6 downTo 0).map { offset ->
            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -offset) }
            val key = fmt.format(cal.time)
            labelFmt.format(cal.time).take(3) to (map[key]?.totalMinutes ?: 0)
        }
    }

    val subjectTotals = remember(sessions) {
        sessions.groupBy { it.subjectNameSnapshot.ifBlank { "General" } }
            .mapValues { (_, list) ->
                list.sumOf { (it.elapsedSeconds / 60L).toInt().coerceAtLeast(if (it.status == SessionStatus.COMPLETED.name) 1 else 0) }
            }
            .entries.sortedByDescending { it.value }
    }
    val maxSubjectMin = subjectTotals.maxOfOrNull { it.value }?.coerceAtLeast(1) ?: 1

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        FocusTopBar(title = strings.statsTitle, onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Crisp typographic metric ledger (no card boxes)
            Row(modifier = Modifier.fillMaxWidth()) {
                EditorialMetric(strings.totalFocusTime, "${totalMinutes}m", MaterialTheme.colorScheme.onBackground, Modifier.weight(1f))
                EditorialMetric(strings.unlockAccuracy, "$accuracy%", AccentIndigo, Modifier.weight(1f))
            }
            HairlineRule()
            Row(modifier = Modifier.fillMaxWidth()) {
                EditorialMetric(strings.completedSessions, "$completedCount", AccentMint, Modifier.weight(1f))
                EditorialMetric(strings.emergencyExitsLabel, "$emergencyCount", DangerCoral, Modifier.weight(1f))
            }
            HairlineRule()

            // Clean 7-day bar chart
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OverlineLabel(strings.weeklyActivity)
                val maxVal = last7Days.maxOfOrNull { it.second }?.coerceAtLeast(15) ?: 15
                Canvas(modifier = Modifier.fillMaxWidth().height(136.dp)) {
                    val slotWidth = size.width / last7Days.size
                    val barWidth = slotWidth * 0.44f
                    last7Days.forEachIndexed { idx, (_, minutes) ->
                        val frac = minutes.toFloat() / maxVal.toFloat()
                        val barHeight = (size.height - 4.dp.toPx()) * frac.coerceAtLeast(0.03f)
                        val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                        val y = size.height - barHeight
                        drawRoundRect(
                            color = SurfaceElevated,
                            topLeft = Offset(x, 0f),
                            size = Size(barWidth, size.height),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                        )
                        drawRoundRect(
                            color = if (minutes > 0) AccentIndigo else HairlineBorder,
                            topLeft = Offset(x, y),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                    last7Days.forEach { (label, mins) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            Text("${mins}m", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily))
                        }
                    }
                }
            }

            if (subjectTotals.isNotEmpty()) {
                HairlineRule()
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OverlineLabel(strings.subjectBreakdown)
                    subjectTotals.forEach { (subj, mins) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(subj, style = MaterialTheme.typography.bodyMedium)
                            Text("${mins}m", style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily), color = AccentMint)
                        }
                        LinearProgressIndicator(
                            progress = { mins.toFloat() / maxSubjectMin.toFloat() },
                            color = AccentIndigo,
                            trackColor = SurfaceElevated,
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun EditorialMetric(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OverlineLabel(label)
        Text(
            text = value,
            style = MaterialTheme.typography.headlineLarge.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Medium,
            ),
            color = color,
        )
    }
}

@Composable
fun SettingsScreen(
    prefs: FocusUserPrefs,
    aiProviders: List<AiProviderConfigEntity>,
    protection: FocusProtectionSnapshot,
    connectionState: AsyncFeedback,
    onLanguageChange: (AppLanguage) -> Unit,
    onSaveAiConfig: (providerId: String, baseUrl: String, modelName: String, newKey: String?, activate: Boolean) -> Unit,
    onSelectProvider: (String) -> Unit,
    onTestConnection: (ProviderType, baseUrl: String, modelName: String, typedKey: String?) -> Unit,
    onPassThresholdChange: (Double) -> Unit,
    onOnlineEvalToggle: (Boolean) -> Unit,
    onImmersiveToggle: (Boolean) -> Unit,
    onOverlayToggle: (Boolean) -> Unit,
    onAccessibilityToggle: (Boolean) -> Unit,
    onOpenPermissions: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val activeProvider = aiProviders.firstOrNull { it.isActive } ?: aiProviders.firstOrNull()
    var baseUrl by remember(activeProvider?.id, activeProvider?.baseUrl) { mutableStateOf(activeProvider?.baseUrl.orEmpty()) }
    var modelName by remember(activeProvider?.id, activeProvider?.modelName) { mutableStateOf(activeProvider?.modelName.orEmpty()) }
    var apiKeyInput by remember(activeProvider?.id) { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        FocusTopBar(title = strings.settingsTitle)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Language
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(strings.languageSection, style = MaterialTheme.typography.titleMedium)
                LanguageTogglePill(current = prefs.language, onSelect = onLanguageChange)
            }
            HairlineRule()

            // Local-first storage
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Storage, contentDescription = null, tint = AccentMint, modifier = Modifier.size(18.dp))
                    OverlineLabel(strings.backendSyncSection)
                    Spacer(Modifier.weight(1f))
                    StatusBadge(text = strings.offlineReady, accent = AccentMint)
                }
                Text(
                    "${strings.bearerTokenLabel} · ${strings.syncNow}",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    "All subjects, question banks, PDF metadata, rubrics, and session history live locally in Room SQLite. A pluggable SyncEngine boundary is kept ready for future cloud sync.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
            }
            HairlineRule()

            // BYO-Key AI Provider
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Key, contentDescription = null, tint = AccentIndigo, modifier = Modifier.size(18.dp))
                    OverlineLabel(strings.aiProviderSection)
                }
                Text(strings.keySecurityWarning, style = MaterialTheme.typography.bodySmall, color = WarningAmber)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    aiProviders.forEach { p ->
                        FilterChip(
                            selected = p.id == activeProvider?.id,
                            onClick = { onSelectProvider(p.id) },
                            label = { Text(p.displayName) },
                        )
                    }
                }
                if (activeProvider != null) {
                    Text(activeProvider.freeTierNote, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text(strings.baseUrlLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = modelName,
                        onValueChange = { modelName = it },
                        label = { Text(strings.modelNameLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        label = { Text(strings.apiKeyLabel) },
                        placeholder = {
                            Text(if (activeProvider.hasEncryptedApiKey) "•••••••• (Saved in Keystore)" else "Paste your API key")
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("settings_ai_key_input"),
                    )
                    Text(strings.apiKeyStoredNote, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                onSaveAiConfig(activeProvider.id, baseUrl, modelName, apiKeyInput.ifBlank { null }, true)
                                apiKeyInput = ""
                            },
                            modifier = Modifier.weight(1f).testTag("settings_save_ai_btn"),
                        ) { Text(strings.save) }
                        OutlinedButton(
                            onClick = {
                                val type = runCatching { ProviderType.valueOf(activeProvider.providerType) }
                                    .getOrDefault(ProviderType.CUSTOM)
                                onTestConnection(type, baseUrl, modelName, apiKeyInput.ifBlank { null })
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text(strings.testConnection) }
                    }
                    when (connectionState) {
                        is AsyncFeedback.Loading -> CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = AccentIndigo)
                        is AsyncFeedback.Success -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = AccentMint, modifier = Modifier.size(16.dp))
                            Text(connectionState.message, color = AccentMint, style = MaterialTheme.typography.bodySmall)
                        }
                        is AsyncFeedback.Error -> Text(connectionState.message, color = DangerCoral, style = MaterialTheme.typography.bodySmall)
                        else -> Unit
                    }
                }
            }
            HairlineRule()

            // Offline Evaluation
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.OfflineBolt, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(18.dp))
                    OverlineLabel(strings.evaluationSection)
                }
                Text(
                    "${strings.passThresholdLabel}: ${(prefs.defaultPassThreshold * 100).toInt()}%",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = prefs.defaultPassThreshold.toFloat(),
                    onValueChange = { onPassThresholdChange(it.toDouble()) },
                    valueRange = 0.45f..0.95f,
                )
                ToggleRow(strings.onlineEvalToggle, prefs.useOnlineAiEvaluation, onOnlineEvalToggle)
            }
            HairlineRule()

            // Focus Protections
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Shield, contentDescription = null, tint = AccentMint, modifier = Modifier.size(18.dp))
                    OverlineLabel(strings.focusProtectionSection)
                    Spacer(Modifier.weight(1f))
                    StatusBadge("${protection.activeCount}/4", if (protection.activeCount >= 2) AccentMint else WarningAmber)
                }
                ToggleRow(strings.immersiveToggle, prefs.immersiveModeEnabled, onImmersiveToggle)
                ToggleRow(strings.overlayToggle, prefs.overlayBannerEnabled, onOverlayToggle)
                ToggleRow(strings.accessibilityToggle, prefs.accessibilityGuardEnabled, onAccessibilityToggle)
                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onOpenPermissions,
                    modifier = Modifier.fillMaxWidth().testTag("settings_manage_permissions_btn"),
                ) { Text(strings.managePermissions) }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
