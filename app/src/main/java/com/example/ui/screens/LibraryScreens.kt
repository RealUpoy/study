package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.QuestionBankEntity
import com.example.data.local.QuestionWithRubric
import com.example.data.local.StudySessionEntity
import com.example.data.local.SubjectEntity
import com.example.data.repository.SubjectDeleteImpact
import com.example.domain.model.Difficulty
import com.example.domain.model.RubricSource
import com.example.domain.model.SessionStatus
import com.example.ui.components.ColorDotPicker
import com.example.ui.components.FocusTopBar
import com.example.ui.components.HairlineRule
import com.example.ui.components.OverlineLabel
import com.example.ui.components.SegmentedControl
import com.example.ui.components.StatusBadge
import com.example.ui.components.SubjectIconPicker
import com.example.ui.components.parseHexColor
import com.example.ui.components.resolveSubjectIcon
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AccentIndigo
import com.example.ui.theme.AccentMint
import com.example.ui.theme.DangerCoral
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianDeep
import com.example.ui.theme.SubjectPaletteHex
import com.example.ui.theme.TextMuted
import com.example.ui.theme.WarningAmber

@Composable
fun LibraryScreen(
    initialTab: Int,
    initialSubjectId: String?,
    subjects: List<SubjectEntity>,
    banks: List<QuestionBankEntity>,
    questions: List<QuestionWithRubric>,
    sessions: List<StudySessionEntity>,
    deleteImpact: SubjectDeleteImpact?,
    onSaveSubject: (id: String?, nameEn: String, nameFa: String, desc: String, colorHex: String, iconName: String, onSaved: (String) -> Unit) -> Unit,
    onRequestDeleteSubject: (String) -> Unit,
    onDismissDeleteSubject: () -> Unit,
    onConfirmDeleteSubject: () -> Unit,
    onImportSamplePack: () -> Unit,
    onCreateBank: (subjectId: String, title: String, chapter: String) -> Unit,
    onDeleteBank: (String) -> Unit,
    onAddManualQuestion: (subjectId: String?, bankId: String?) -> Unit,
    onEditQuestion: (subjectId: String, bankId: String, questionId: String) -> Unit,
    onDuplicateQuestion: (String) -> Unit,
    onDeleteQuestion: (String) -> Unit,
    onExportBank: (android.net.Uri, bankId: String?, subjectId: String?, asCsv: Boolean) -> Unit,
    onImportQuestions: (android.net.Uri, subjectId: String, bankId: String?) -> Unit,
    onOpenPdfImport: () -> Unit,
    onStartSession: (subjectId: String?, bankId: String?) -> Unit,
) {
    val strings = LocalAppStrings.current
    val lang = LocalAppLanguage.current

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var searchQuery by remember { mutableStateOf("") }
    var showSubjectDialog by remember { mutableStateOf(false) }
    var editingSubject by remember { mutableStateOf<SubjectEntity?>(null) }
    var showBankDialog by remember { mutableStateOf(false) }
    var showImportTargetDialog by remember { mutableStateOf(false) }
    var pendingImportUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var showExportMenu by remember { mutableStateOf(false) }

    var filterSubjectId by remember(initialSubjectId) { mutableStateOf(initialSubjectId.orEmpty()) }
    var filterBankId by remember { mutableStateOf("") }
    var filterChapter by remember { mutableStateOf("ALL") }
    var filterDifficulty by remember { mutableStateOf("ALL") }

    val subjectMinutes = remember(sessions) {
        sessions.filter { !it.subjectId.isNullOrBlank() }
            .groupBy { it.subjectId!! }
            .mapValues { (_, list) ->
                list.sumOf { (it.elapsedSeconds / 60L).toInt().coerceAtLeast(if (it.status == SessionStatus.COMPLETED.name) 1 else 0) }
            }
    }

    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            if (subjects.isEmpty()) {
                pendingImportUri = uri
                editingSubject = null
                showSubjectDialog = true
            } else {
                pendingImportUri = uri
                showImportTargetDialog = true
            }
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            onExportBank(uri, filterBankId.ifBlank { null }, filterSubjectId.ifBlank { null }, false)
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            onExportBank(uri, filterBankId.ifBlank { null }, filterSubjectId.ifBlank { null }, true)
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        Column(modifier = Modifier.fillMaxSize()) {
            FocusTopBar(
                title = strings.navLibrary,
                actions = {
                    if (selectedTab == 1) {
                        IconButton(
                            onClick = { importPicker.launch(arrayOf("application/json", "text/csv", "text/comma-separated-values", "text/plain")) },
                            modifier = Modifier.testTag("library_import_btn"),
                        ) {
                            Icon(Icons.Outlined.Upload, contentDescription = "Import JSON/CSV", tint = MaterialTheme.colorScheme.onBackground)
                        }
                        Box {
                            IconButton(
                                onClick = { showExportMenu = true },
                                modifier = Modifier.testTag("library_export_btn"),
                            ) {
                                Icon(Icons.Outlined.Download, contentDescription = "Export", tint = MaterialTheme.colorScheme.onBackground)
                            }
                            DropdownMenu(expanded = showExportMenu, onDismissRequest = { showExportMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Export JSON") },
                                    onClick = {
                                        showExportMenu = false
                                        exportJsonLauncher.launch("focus_study_bank.json")
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Export CSV (UTF-8)") },
                                    onClick = {
                                        showExportMenu = false
                                        exportCsvLauncher.launch("focus_study_bank.csv")
                                    },
                                )
                            }
                        }
                    }
                },
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SegmentedControl(
                    options = listOf(strings.subjects, strings.questionBanks),
                    selectedIndex = selectedTab,
                    onSelect = {
                        selectedTab = it
                        searchQuery = ""
                    },
                    testTagPrefix = "library_tab",
                )

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    placeholder = { Text(strings.search) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("library_search_input"),
                )
            }

            if (selectedTab == 0) {
                val visibleSubjects = remember(subjects, searchQuery) {
                    if (searchQuery.isBlank()) subjects
                    else subjects.filter {
                        it.nameEn.contains(searchQuery, ignoreCase = true) ||
                            it.nameFa.contains(searchQuery, ignoreCase = true) ||
                            it.description.contains(searchQuery, ignoreCase = true)
                    }
                }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 92.dp),
                ) {
                    if (visibleSubjects.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(strings.noSubjectsYet, style = MaterialTheme.typography.bodyLarge, color = TextMuted)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedButton(onClick = { editingSubject = null; showSubjectDialog = true }) {
                                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(strings.addSubject)
                                    }
                                    if (subjects.isEmpty()) {
                                        OutlinedButton(onClick = onImportSamplePack) {
                                            Text("Import Sample Pack")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        items(visibleSubjects, key = { it.id }) { subj ->
                            val bCount = banks.count { it.subjectId == subj.id }
                            val qCount = questions.count { it.question.subjectId == subj.id }
                            val mins = subjectMinutes[subj.id] ?: 0
                            val displayName = if (lang == AppLanguage.FA && subj.nameFa.isNotBlank()) subj.nameFa else subj.nameEn
                            val accent = parseHexColor(subj.colorHex)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        filterSubjectId = subj.id
                                        filterBankId = ""
                                        selectedTab = 1
                                    }
                                    .padding(vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = resolveSubjectIcon(subj.iconName),
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Box(Modifier.size(6.dp).clip(CircleShape).background(accent))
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
                                    Text(
                                        text = "$bCount ${strings.banksCountSuffix} · $qCount ${strings.questionsCountSuffix}" +
                                            if (mins > 0) " · ${mins}m" else "",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = TextMuted,
                                    )
                                }
                                IconButton(
                                    onClick = { editingSubject = subj; showSubjectDialog = true },
                                    modifier = Modifier.testTag("edit_subject_${subj.id}"),
                                ) {
                                    Icon(Icons.Outlined.Edit, contentDescription = strings.edit, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onRequestDeleteSubject(subj.id) },
                                    modifier = Modifier.testTag("delete_subject_${subj.id}"),
                                ) {
                                    Icon(Icons.Outlined.Delete, contentDescription = strings.delete, tint = DangerCoral.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
                                }
                            }
                            HairlineRule()
                        }
                    }
                }
            } else {
                // Question Banks segment
                val visibleBanks = remember(banks, filterSubjectId) {
                    if (filterSubjectId.isBlank()) banks else banks.filter { it.subjectId == filterSubjectId }
                }
                val scopedQuestions = remember(questions, filterSubjectId, filterBankId) {
                    questions.filter { item ->
                        (filterSubjectId.isBlank() || item.question.subjectId == filterSubjectId) &&
                            (filterBankId.isBlank() || item.question.bankId == filterBankId)
                    }
                }
                val chapters = remember(scopedQuestions) {
                    scopedQuestions.mapNotNull { it.question.chapter.takeIf(String::isNotBlank) }.distinct().sorted()
                }
                val filteredQuestions = remember(scopedQuestions, filterChapter, filterDifficulty, searchQuery) {
                    scopedQuestions.filter { item ->
                        val q = item.question
                        (filterChapter == "ALL" || q.chapter == filterChapter) &&
                            (filterDifficulty == "ALL" || q.difficulty == filterDifficulty) &&
                            (searchQuery.isBlank() ||
                                q.prompt.contains(searchQuery, ignoreCase = true) ||
                                q.referenceAnswer.contains(searchQuery, ignoreCase = true) ||
                                q.chapter.contains(searchQuery, ignoreCase = true) ||
                                q.topic.contains(searchQuery, ignoreCase = true))
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 92.dp),
                ) {
                    item {
                        // Action strip
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (subjects.isEmpty()) {
                                        editingSubject = null
                                        showSubjectDialog = true
                                    } else showBankDialog = true
                                },
                                modifier = Modifier.testTag("create_bank_btn"),
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.createBank)
                            }
                            OutlinedButton(
                                onClick = onOpenPdfImport,
                                modifier = Modifier.testTag("library_pdf_import_btn"),
                            ) {
                                Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp), tint = AccentIndigo)
                                Spacer(Modifier.width(4.dp))
                                Text(strings.generateFromPdf)
                            }
                            if (scopedQuestions.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { onStartSession(filterSubjectId.ifBlank { null }, filterBankId.ifBlank { null }) },
                                ) {
                                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp), tint = AccentMint)
                                    Spacer(Modifier.width(4.dp))
                                    Text(strings.startStudying)
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))

                        // Subject filter row
                        if (subjects.isNotEmpty()) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                FilterChip(
                                    selected = filterSubjectId.isBlank(),
                                    onClick = { filterSubjectId = ""; filterBankId = ""; filterChapter = "ALL" },
                                    label = { Text(strings.all) },
                                )
                                subjects.forEach { subj ->
                                    val label = if (lang == AppLanguage.FA && subj.nameFa.isNotBlank()) subj.nameFa else subj.nameEn
                                    FilterChip(
                                        selected = filterSubjectId == subj.id,
                                        onClick = {
                                            filterSubjectId = subj.id
                                            filterBankId = ""
                                            filterChapter = "ALL"
                                        },
                                        label = { Text(label) },
                                    )
                                }
                            }
                        }

                        // Bank filter row
                        if (visibleBanks.isNotEmpty()) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                FilterChip(
                                    selected = filterBankId.isBlank(),
                                    onClick = { filterBankId = "" },
                                    label = { Text("${strings.all} ${strings.banksCountSuffix}") },
                                )
                                visibleBanks.forEach { bank ->
                                    val cnt = questions.count { it.question.bankId == bank.id }
                                    FilterChip(
                                        selected = filterBankId == bank.id,
                                        onClick = { filterBankId = bank.id },
                                        label = { Text("${bank.title} ($cnt)") },
                                    )
                                }
                            }
                        }

                        // Difficulty & Chapter filters
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            FilterChip(selected = filterDifficulty == "ALL", onClick = { filterDifficulty = "ALL" }, label = { Text(strings.filterAll) })
                            Difficulty.entries.forEach { d ->
                                FilterChip(
                                    selected = filterDifficulty == d.name,
                                    onClick = { filterDifficulty = d.name },
                                    label = { Text(d.name.lowercase().replaceFirstChar { it.uppercase() }) },
                                )
                            }
                            chapters.forEach { ch ->
                                FilterChip(
                                    selected = filterChapter == ch,
                                    onClick = { filterChapter = if (filterChapter == ch) "ALL" else ch },
                                    label = { Text(ch) },
                                )
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                        HairlineRule()
                    }

                    if (filteredQuestions.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(strings.noQuestionsYet, style = MaterialTheme.typography.bodyLarge, color = TextMuted)
                            }
                        }
                    } else {
                        items(filteredQuestions, key = { it.question.id }) { item ->
                            val q = item.question
                            val subj = subjects.firstOrNull { it.id == q.subjectId }
                            val isAiRubric = item.rubric?.rubricSource == RubricSource.AI.name
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onEditQuestion(q.subjectId, q.bankId, q.id) }
                                    .padding(vertical = 14.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (subj != null) {
                                        Box(
                                            Modifier.size(7.dp).clip(CircleShape).background(parseHexColor(subj.colorHex))
                                        )
                                        Text(
                                            text = if (lang == AppLanguage.FA && subj.nameFa.isNotBlank()) subj.nameFa else subj.nameEn,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted,
                                        )
                                        Text("·", color = TextMuted, style = MaterialTheme.typography.labelSmall)
                                    }
                                    Text(
                                        text = "${q.questionType.replace("_", " ")} · ${q.difficulty}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted,
                                        modifier = Modifier.weight(1f),
                                    )
                                    StatusBadge(
                                        text = if (isAiRubric) strings.rubricCached else strings.basicLocalMatch,
                                        accent = if (isAiRubric) AccentMint else WarningAmber,
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = q.prompt,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = listOfNotNull(q.chapter.takeIf(String::isNotBlank), q.topic.takeIf(String::isNotBlank))
                                            .joinToString(" / "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    IconButton(
                                        onClick = { onDuplicateQuestion(q.id) },
                                        modifier = Modifier.testTag("duplicate_question_${q.id}"),
                                    ) {
                                        Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplicate", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
                                    }
                                    IconButton(onClick = { onDeleteQuestion(q.id) }) {
                                        Icon(Icons.Outlined.Delete, contentDescription = strings.delete, tint = DangerCoral.copy(alpha = 0.8f), modifier = Modifier.size(17.dp))
                                    }
                                }
                            }
                            HairlineRule()
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                if (selectedTab == 0) {
                    editingSubject = null
                    showSubjectDialog = true
                } else {
                    onAddManualQuestion(filterSubjectId.ifBlank { null }, filterBankId.ifBlank { null })
                }
            },
            containerColor = AccentIndigo,
            contentColor = ObsidianDeep,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag(if (selectedTab == 0) "add_subject_fab" else "add_manual_question_fab"),
        ) {
            Icon(Icons.Outlined.Add, contentDescription = if (selectedTab == 0) strings.addSubject else strings.createQuestionManual)
        }
    }

    if (showSubjectDialog) {
        SubjectEditorDialog(
            initial = editingSubject,
            onDismiss = {
                showSubjectDialog = false
                if (subjects.isEmpty()) pendingImportUri = null
            },
            onConfirm = { nameEn, nameFa, desc, colorHex, iconName ->
                onSaveSubject(editingSubject?.id, nameEn, nameFa, desc, colorHex, iconName) { savedId ->
                    val uri = pendingImportUri
                    if (uri != null) {
                        pendingImportUri = null
                        onImportQuestions(uri, savedId, null)
                    }
                }
                showSubjectDialog = false
            },
        )
    }

    if (showBankDialog) {
        var title by remember { mutableStateOf("") }
        var chapter by remember { mutableStateOf("") }
        var subjId by remember { mutableStateOf(filterSubjectId.ifBlank { subjects.firstOrNull()?.id.orEmpty() }) }
        AlertDialog(
            onDismissRequest = { showBankDialog = false },
            title = { Text(strings.createBank) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OverlineLabel(strings.fieldSubject)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        subjects.forEach { s ->
                            FilterChip(selected = subjId == s.id, onClick = { subjId = s.id }, label = { Text(s.nameEn) })
                        }
                    }
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(strings.bankTitleLabel) }, singleLine = true)
                    OutlinedTextField(value = chapter, onValueChange = { chapter = it }, label = { Text(strings.bankChapterLabel) }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    enabled = title.isNotBlank() && subjId.isNotBlank(),
                    onClick = {
                        onCreateBank(subjId, title, chapter)
                        showBankDialog = false
                    },
                ) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showBankDialog = false }) { Text(strings.cancel) } },
        )
    }

    if (showImportTargetDialog && pendingImportUri != null) {
        var targetSubjId by remember { mutableStateOf(filterSubjectId.ifBlank { subjects.firstOrNull()?.id.orEmpty() }) }
        AlertDialog(
            onDismissRequest = { showImportTargetDialog = false; pendingImportUri = null },
            title = { Text("Import into Subject") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Choose which subject should receive the imported JSON or CSV questions:", style = MaterialTheme.typography.bodyMedium)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        subjects.forEach { s ->
                            FilterChip(selected = targetSubjId == s.id, onClick = { targetSubjId = s.id }, label = { Text(s.nameEn) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = targetSubjId.isNotBlank(),
                    onClick = {
                        pendingImportUri?.let { onImportQuestions(it, targetSubjId, filterBankId.ifBlank { null }) }
                        pendingImportUri = null
                        showImportTargetDialog = false
                    },
                ) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showImportTargetDialog = false; pendingImportUri = null }) { Text(strings.cancel) }
            },
        )
    }

    // Mandatory impact-aware Subject deletion confirmation dialog
    if (deleteImpact != null) {
        AlertDialog(
            onDismissRequest = onDismissDeleteSubject,
            title = { Text("Delete \"${deleteImpact.subjectName}\"?") },
            text = {
                Text(
                    "This will permanently delete ${deleteImpact.bankCount} question bank(s) and ${deleteImpact.questionCount} question(s) attached to this subject. This action cannot be undone.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmDeleteSubject,
                    colors = ButtonDefaults.buttonColors(containerColor = DangerCoral, contentColor = ObsidianDeep),
                    modifier = Modifier.testTag("confirm_delete_subject_btn"),
                ) { Text(strings.delete) }
            },
            dismissButton = {
                TextButton(onClick = onDismissDeleteSubject) { Text(strings.cancel) }
            },
        )
    }
}

@Composable
fun SubjectEditorDialog(
    initial: SubjectEntity?,
    onDismiss: () -> Unit,
    onConfirm: (nameEn: String, nameFa: String, description: String, colorHex: String, iconName: String) -> Unit,
) {
    val strings = LocalAppStrings.current
    var nameEn by remember { mutableStateOf(initial?.nameEn.orEmpty()) }
    var nameFa by remember { mutableStateOf(initial?.nameFa.orEmpty()) }
    var desc by remember { mutableStateOf(initial?.description.orEmpty()) }
    var colorHex by remember { mutableStateOf(initial?.colorHex ?: SubjectPaletteHex.first()) }
    var iconName by remember { mutableStateOf(initial?.iconName ?: "menu_book") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) strings.addSubject else strings.editSubject) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = nameEn,
                    onValueChange = { nameEn = it },
                    label = { Text(strings.subjectNameEn) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("subject_name_en_input"),
                )
                OutlinedTextField(
                    value = nameFa,
                    onValueChange = { nameFa = it },
                    label = { Text(strings.subjectNameFa) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Description (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                OverlineLabel(strings.chooseColor)
                ColorDotPicker(SubjectPaletteHex, colorHex) { colorHex = it }
                OverlineLabel("Icon")
                SubjectIconPicker(selectedKey = iconName, accent = parseHexColor(colorHex)) { iconName = it }
            }
        },
        confirmButton = {
            Button(
                enabled = nameEn.isNotBlank() || nameFa.isNotBlank(),
                onClick = { onConfirm(nameEn, nameFa, desc, colorHex, iconName) },
                modifier = Modifier.testTag("save_subject_confirm_btn"),
            ) { Text(strings.save) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } },
    )
}
