package com.kairos.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.kairos.app.audio.KairosSfxEvent
import com.kairos.app.data.local.ExamGroupEntity
import com.kairos.app.data.local.LocalResourceEntity
import com.kairos.app.data.local.LocalResourceStore
import com.kairos.app.data.local.MockTestAttemptEntity
import com.kairos.app.data.local.QuestionPracticeLogEntity
import com.kairos.app.data.local.StudyPlanTaskEntity
import com.kairos.app.data.local.RevisionBlockEntity
import com.kairos.app.data.local.ConfidenceRating
import com.kairos.app.domain.StudyContinuity
import com.kairos.app.domain.StudyFocusTarget
import com.kairos.app.domain.RevisionReadiness
import com.kairos.app.ui.components.ResourceBookmarkDialog
import com.kairos.app.ui.components.StudyContinuityPanel
import com.kairos.app.ui.components.StudyPlanAssistant
import com.kairos.app.domain.PlanMove
import com.kairos.app.domain.StudyOption
import com.kairos.app.domain.StudyPlanPreview
import com.kairos.app.data.local.SyllabusTopicEntity
import com.kairos.app.data.local.TopicStatus
import com.kairos.app.domain.Cbse12Stream
import com.kairos.app.domain.Cbse2027Schedule
import com.kairos.app.domain.ChapterAnalyticsCalculator
import com.kairos.app.domain.EXAM_COLOR_PALETTE
import com.kairos.app.domain.ExamAiImporterParser
import com.kairos.app.domain.ExamTemplateId
import com.kairos.app.domain.ExamTemplatesCatalog
import com.kairos.app.domain.OfficialExamTemplate
import com.kairos.app.domain.ParsedAiExamItem
import com.kairos.app.domain.StudyDayCalculator
import com.kairos.app.ui.KairosUiState
import com.kairos.app.ui.SubjectPaperSummary
import com.kairos.app.ui.bits.GlideSelect
import com.kairos.app.ui.bits.SpecularActionButton
import com.kairos.app.ui.kairos2.Kairos2Tokens
import com.kairos.app.ui.voice.KaiTourStop
import com.kairos.app.ui.voice.kaiTourAnchor
import com.kairos.app.ui.kairos2.rememberReducedMotion
import com.kairos.app.ui.theme.LocalKairosColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

object ExamFolderMath {
    /**
     * Spec §8: Countdown targets the nearest upcoming paper in the exam folder;
     * distinguishes Today, Future (Nd left), No date, and Ended cleanly.
     */
    fun countdownBadge(
        paperDateEpochsMs: List<Long>,
        today: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault()
    ): String {
        val dates = paperDateEpochsMs
            .filter { it > 0L }
            .map { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
            .sorted()
        if (dates.isEmpty()) return "No date"
        val upcoming = dates.firstOrNull { !it.isBefore(today) } ?: return "Ended"
        val days = ChronoUnit.DAYS.between(today, upcoming)
        return if (days == 0L) "Today" else "${days}d left"
    }
}

private data class ChapterLibraryTarget(val paper: SubjectPaperSummary, val chapter: NumberedExamChapter)

/**
 * Spec §8, §12 & §14: Exams V2/V2.1 + Today's Study Plan & Embedded Pending Tasks + 4-Section Chapter Library.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExamsScreen(
    state: KairosUiState,
    contentPadding: PaddingValues,
    onResumeStudy: (StudyFocusTarget) -> Unit,
    onSaveBookmark: (String?, String, String, String, String, Int?) -> Unit,
    onPlaySfx: (KairosSfxEvent) -> Unit,
    onAddExamWithSubject: (
        examTitle: String,
        subjectName: String,
        examDateEpochMs: Long,
        targetHours: Float,
        bulkSyllabusText: String,
        pinToCalendar: Boolean,
        colorHex: Long,
        maxMarks: Int,
        priority: Int
    ) -> Unit,
    onAddExamFromTemplate: (
        template: OfficialExamTemplate,
        cbse12Stream: Cbse12Stream,
        examDateEpochMs: Long,
        colorHex: Long,
        pinToCalendar: Boolean,
        selectedSubjectNames: Set<String>?
    ) -> Unit,
    onQuickExamPreset: (ExamTemplateId) -> Unit,
    onDismissExamPreset: (ExamTemplateId) -> Unit,
    onApplyOfficialCbseDates: (String) -> Unit,
    onImportExamsFromAi: (
        items: List<ParsedAiExamItem>,
        colorHex: Long,
        pinToCalendar: Boolean
    ) -> Unit,
    onUpdateSubjectPaperDetails: (
        paperId: String,
        newName: String,
        examDateEpochMs: Long,
        maxMarks: Int,
        priority: Int,
        targetHours: Float,
        addedChaptersRaw: String,
        removedTopicIds: List<String>
    ) -> Unit,
    onReorderExamGroup: (groupId: String, moveEarlier: Boolean) -> Unit,
    onDeleteExamGroup: (groupId: String) -> Unit,
    onRestoreExamGroup: (groupId: String) -> Unit,
    onSetExamArchived: (String, Boolean) -> Unit,
    onToggleTopicDone: (SyllabusTopicEntity) -> Unit,
    onUpdatePaperRating: (paperId: String, rating: Int) -> Unit,
    onDeleteTopic: (String) -> Unit,
    onDeleteSubjectPaper: (String) -> Unit,
    onScheduleRevision: (SyllabusTopicEntity, SubjectPaperSummary, Long) -> Unit,
    onRescheduleRevision: (RevisionBlockEntity, Long) -> Unit,
    onSkipRevision: (RevisionBlockEntity) -> Unit,
    previewStudyPlan: suspend (Int, Int) -> StudyPlanPreview,
    onAddRecommendation: (StudyOption, Int, () -> Unit) -> Unit,
    onApplyReplan: (List<PlanMove>, Int, (Boolean) -> Unit) -> Unit,
    onUndoReplan: (() -> Unit) -> Unit,
    onAddStudyPlanTask: (title: String, minutes: Int, paperId: String?, date: LocalDate) -> Unit,
    onTogglePlanTaskDone: (StudyPlanTaskEntity) -> Unit,
    onMovePlanTask: (taskId: String, moveEarlier: Boolean) -> Unit,
    onRemovePlanTask: (taskId: String) -> Unit,
    onReschedulePendingToToday: (StudyPlanTaskEntity) -> Unit,
    onDismissPlanTask: (taskId: String) -> Unit,
    onLogQuestionPractice: (paperId: String, topicId: String, correct: Int, incorrect: Int, skipped: Int, source: String, notes: String) -> Unit,
    onDeletePracticeLog: (String) -> Unit,
    onAddMockAttempt: (paperId: String, topicId: String, label: String, dateIso: String, obtained: Double, max: Double, negPerWrong: Double) -> Unit,
    onDeleteMockAttempt: (String) -> Unit,
    onImportLocalResource: (paperId: String, topicId: String, uri: Uri, title: String?) -> Unit,
    onDeleteLocalResource: (LocalResourceEntity) -> Unit,
    onAssignLectureNoteTopic: (noteId: String, paperId: String, topicId: String) -> Unit,
    onDeleteLectureNote: (String) -> Unit,
    onNotify: (String) -> Unit = {},
    tourPlanStop: Boolean = false,
    isActive: Boolean = true,
    requestedPlanDate: LocalDate? = null,
    planOpenRequest: Int = 0,
    onUseCurrentStudyDay: () -> Unit = {}
) {
    val reducedMotion = rememberReducedMotion()
    val haptics = LocalHapticFeedback.current
    var pendingCompletionId by remember { mutableStateOf<String?>(null) }
    val completionConfirmed = state.studyPlanTasks.any { it.id == pendingCompletionId && it.isCompleted }
    LaunchedEffect(completionConfirmed) {
        if (completionConfirmed) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            pendingCompletionId = null
        }
    }
    val zone = ZoneId.systemDefault()
    val today by produceState(LocalDate.now(zone), zone) {
        while (true) {
            value = LocalDate.now(zone)
            val midnight = value.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            delay((midnight - System.currentTimeMillis()).coerceIn(1L, 60_000L))
        }
    }
    val planDate = requestedPlanDate.takeUnless { tourPlanStop } ?: state.todayLogicalDate
    val isCurrentStudyDay = planDate == state.todayLogicalDate
    val planOverview = remember(planDate, state.studyPlanTasks, state.studyPlanOverview, isCurrentStudyDay) {
        if (isCurrentStudyDay) state.studyPlanOverview
        else com.kairos.app.domain.StudyPlanEngine.buildOverview(planDate, state.studyPlanTasks)
            .copy(pendingTasks = emptyList())
    }

    var openedFolderId by rememberSaveable { mutableStateOf<String?>(null) }
    var openedPaperId by rememberSaveable { mutableStateOf<String?>(null) }
    val folderMotion = remember { ExamFolderMotion() }
    var lastDeletedGroup by remember { mutableStateOf<ExamGroupEntity?>(null) }
    var showAddExamSheet by remember { mutableStateOf(false) }
    var confirmOfficialDatesFor by remember { mutableStateOf<String?>(null) }
    var initialAddTabIndex by remember { mutableIntStateOf(0) }
    var editingSummary by remember { mutableStateOf<SubjectPaperSummary?>(null) }
    var revisionTopicPair by remember { mutableStateOf<Pair<SyllabusTopicEntity, SubjectPaperSummary>?>(null) }
    var showStudyAssistant by remember { mutableStateOf(false) }
    var showArchived by remember { mutableStateOf(false) }
    var confirmArchiveId by remember { mutableStateOf<String?>(null) }
    var libraryTarget by remember { mutableStateOf<ChapterLibraryTarget?>(null) }
    var showAddPlanTaskDialog by remember { mutableStateOf(false) }
    var studyPlanExpanded by rememberSaveable { mutableStateOf(true) }

    val openedFolder = state.examGroups.firstOrNull { it.id == openedFolderId }
    val folderPairs = remember(state.examGroups, state.subjectPapers) {
        state.examGroups.filter { it.archivedAtMs == null }.map { group ->
            group to state.subjectPapers.filter { it.paper.examGroupId == group.id }
        }
    }

    val folderPapers = folderPairs.firstOrNull { it.first.id == openedFolderId }?.second.orEmpty()
    val openedPaper = folderPapers.firstOrNull { it.paper.id == openedPaperId }
    val subjectColors = remember(state.subjectPapers) {
        ExamFolderAppearance.colorsByPaper(state.subjectPapers.map { it.paper })
    }
    val openedTopics = state.topicsByPaper[openedPaperId].orEmpty()
    val chapters = remember(openedTopics) { ExamFolderAppearance.numberedChapters(openedTopics) }
    val rootListState = rememberLazyListState()
    val folderListState = key(openedFolderId, openedPaperId) { rememberLazyListState() }
    val listState = if (openedFolder == null) rootListState else folderListState
    fun leaveFolder() {
        folderMotion.previewId = null
        folderMotion.openingId = null
        if (openedPaper != null) openedPaperId = null else openedFolderId = null
    }
    BackHandler(enabled = isActive && (openedFolder != null || folderMotion.previewId != null || folderMotion.openingId != null)) {
        when {
            folderMotion.openingId != null -> folderMotion.openingId = null
            folderMotion.previewId != null -> folderMotion.previewId = null
            else -> leaveFolder()
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (scrolling) {
                folderMotion.previewId = null
                folderMotion.openingId = null
            }
        }
    }
    LaunchedEffect(isActive) {
        if (!isActive) {
            folderMotion.previewId = null
            folderMotion.openingId = null
        }
    }
    LaunchedEffect(planOpenRequest) {
        if (planOpenRequest > 0 && requestedPlanDate != null) {
            openedFolderId = null
            openedPaperId = null
            folderMotion.previewId = null
            studyPlanExpanded = true
            rootListState.scrollToItem(0)
        }
    }
    LaunchedEffect(tourPlanStop) {
        if (tourPlanStop) {
            openedFolderId = null
            openedPaperId = null
            folderMotion.previewId = null
            rootListState.scrollToItem(0)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = contentPadding.calculateTopPadding() + 10.dp,
                bottom = contentPadding.calculateBottomPadding() + 92.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(contentPadding)
        ) {
            if (openedFolder != null) {
                val examTint = Color(openedFolder.colorHex)
                val folderTint = openedPaper?.let { subjectColors.getValue(it.paper.id) } ?: examTint
                val groupIdx = state.examGroups.indexOfFirst { it.id == openedFolder.id }
                item(key = "folder_title") {
                    Column {
                        TextButton(onClick = ::leaveFolder) {
                            Text(if (openedPaper == null) "Back to Exams" else "Back to subjects")
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                openedPaper?.paper?.name ?: openedFolder.title,
                                color = if (openedPaper == null) Kairos2Tokens.OffWhite else folderTint,
                                fontSize = 25.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f), maxLines = 3, overflow = TextOverflow.Ellipsis
                            )
                            if (openedPaper == null) {
                                IconButton(enabled = groupIdx > 0, onClick = { onReorderExamGroup(openedFolder.id, true) }) {
                                    Icon(Icons.Rounded.ArrowUpward, "Move earlier", tint = folderTint)
                                }
                                IconButton(
                                    enabled = groupIdx in 0 until state.examGroups.lastIndex,
                                    onClick = { onReorderExamGroup(openedFolder.id, false) }
                                ) { Icon(Icons.Rounded.ArrowDownward, "Move later", tint = folderTint) }
                                IconButton(onClick = {
                                    lastDeletedGroup = openedFolder
                                    leaveFolder()
                                    onDeleteExamGroup(openedFolder.id)
                                }) { Icon(Icons.Rounded.DeleteOutline, "Delete folder", tint = Color(0xFFC96279)) }
                            } else {
                                IconButton(onClick = { editingSummary = openedPaper }) {
                                    Icon(Icons.Rounded.Edit, "Edit paper", tint = folderTint)
                                }
                                IconButton(onClick = {
                                    leaveFolder()
                                    onDeleteSubjectPaper(openedPaper.paper.id)
                                }) { Icon(Icons.Rounded.DeleteOutline, "Delete paper", tint = Color(0xFFC96279)) }
                            }
                        }
                        val dates = openedPaper?.let { listOf(it.paper.examDateTimeMs) }
                            ?: folderPapers.map { it.paper.examDateTimeMs }
                        Text(ExamFolderMath.countdownBadge(dates, today, zone), color = folderTint, fontSize = 12.sp)
                        if (openedPaper == null && openedFolder.datasetVersion in setOf("cbse-class10-2026-27-v1", "cbse-class12-2026-27-v1")) {
                            TextButton(onClick = { confirmOfficialDatesFor = openedFolder.id }) {
                                Text("Update official dates")
                            }
                        }
                        if (openedPaper != null) {
                            Row {
                                (1..5).forEach { star ->
                                    val selected = star <= openedPaper.paper.masteryRating
                                    IconButton(onClick = { onUpdatePaperRating(openedPaper.paper.id, star) }) {
                                        Icon(
                                            if (selected) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                            contentDescription = "Rate paper $star of 5",
                                            tint = if (selected) Kairos2Tokens.Sapphire else Kairos2Tokens.MutedGray
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (openedPaper == null) {
                    item(key = "archive-exam") {
                        TextButton(onClick = { confirmArchiveId = openedFolder.id }) { Text("Archive exam") }
                    }
                    if (folderPapers.isEmpty()) item { Text("No subjects yet.", color = Kairos2Tokens.MutedGray) }
                    examFolderRows(folderPapers, { it.paper.id }) { subject, tileModifier ->
                        val paper = subject.paper
                        ExamFolderTile(
                            id = paper.id, title = paper.name,
                            detail = if (paper.examDateTimeMs > 0L) {
                                Instant.ofEpochMilli(paper.examDateTimeMs).atZone(zone).toLocalDate()
                                    .format(DateTimeFormatter.ofPattern("d MMM uuuu"))
                            } else "No date",
                            badge = ExamFolderMath.countdownBadge(listOf(paper.examDateTimeMs), today, zone),
                            tint = subjectColors.getValue(paper.id), motion = folderMotion, reducedMotion = reducedMotion,
                            onOpen = {
                                onPlaySfx(KairosSfxEvent.FOLDER_OPEN)
                                openedPaperId = paper.id
                            },
                            modifier = tileModifier
                        )
                    }
                } else {
                    item(key = "readiness-${openedPaper.paper.id}") {
                        SubjectReadinessPanel(state, openedTopics,
                            onReview = { revisionTopicPair = it to openedPaper },
                            onOpenChapter = { topic ->
                                chapters.firstOrNull { it.topic.id == topic.id }?.let {
                                    libraryTarget = ChapterLibraryTarget(openedPaper, it)
                                }
                            })
                    }
                    if (chapters.isEmpty()) item { Text("Use Edit to add chapters.", color = Kairos2Tokens.MutedGray) }
                    examFolderRows(chapters, { it.topic.id }) { chapter, tileModifier ->
                        val topic = chapter.topic
                        val complete = topic.status == TopicStatus.CONFIDENT || topic.status == TopicStatus.REVISED
                        ExamFolderTile(
                            id = topic.id, title = chapter.title,
                            detail = if (complete) "Complete" else "Chapter resources",
                            badge = null, chapterLabel = chapter.label,
                            tint = folderTint, motion = folderMotion, reducedMotion = reducedMotion,
                            onOpen = {
                                onPlaySfx(KairosSfxEvent.FOLDER_OPEN)
                                libraryTarget = ChapterLibraryTarget(openedPaper, chapter)
                            },
                            modifier = tileModifier,
                            actions = {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    IconButton(onClick = {
                                        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                                        onToggleTopicDone(topic)
                                    }) {
                                        Icon(
                                            if (complete) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                            contentDescription = if (complete) "Mark ${topic.title} incomplete" else "Mark ${topic.title} complete",
                                            tint = if (complete) Kairos2Tokens.Sapphire else Kairos2Tokens.MutedGray
                                        )
                                    }
                                    IconButton(onClick = { revisionTopicPair = topic to openedPaper }) {
                                        Icon(Icons.Rounded.EventRepeat, "Schedule revision for ${topic.title}", tint = Kairos2Tokens.Sapphire)
                                    }
                                }
                            }
                        )
                    }
                }
                return@LazyColumn
            }

            item(key = "today_study_plan") {
                TodayStudyPlanCard(
                    overview = planOverview,
                    title = if (planDate == today) "Today’s study plan" else
                        "Study plan · ${planDate.format(DateTimeFormatter.ofPattern("d MMM uuuu"))}",
                    isCurrentStudyDay = isCurrentStudyDay,
                    onUseCurrentStudyDay = onUseCurrentStudyDay,
                    expanded = studyPlanExpanded,
                    reducedMotion = reducedMotion,
                    onToggleExpand = {
                        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                        studyPlanExpanded = !studyPlanExpanded
                    },
                    onSuggestPlan = {
                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                        showStudyAssistant = true
                    },
                    onAddTask = {
                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                        showAddPlanTaskDialog = true
                    },
                    onToggleDone = { task ->
                        haptics.performHapticFeedback(if (task.isCompleted) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                        pendingCompletionId = task.id.takeUnless { task.isCompleted }
                        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                        onTogglePlanTaskDone(task)
                    },
                    onOpenFocus = { task ->
                        val paper = state.subjectPapers.firstOrNull { it.paper.id == task.subjectPaperId }?.paper
                        val topic = paper?.id?.let(state.topicsByPaper::get).orEmpty().firstOrNull { it.id == task.topicId }
                        onResumeStudy(StudyFocusTarget(
                            com.kairos.app.data.local.FocusMode.NORMAL, paper?.id, topic?.id, task.estimatedMinutes
                        ))
                    },
                    onMoveTask = { id, earlier ->
                        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                        onMovePlanTask(id, earlier)
                    },
                    onRemoveTask = { id -> onRemovePlanTask(id) },
                    onReschedulePending = { task ->
                        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                        onReschedulePendingToToday(task)
                    },
                    onDismissPending = { id -> onDismissPlanTask(id) }
                )
            }

            // 2. Folder Grid Header
            val presets = listOf(ExamTemplateId.JEE_MAIN to "JEE Main", ExamTemplateId.NEET_UG to "NEET",
                ExamTemplateId.CBSE_CLASS_12 to "CBSE XII PCM").filter { (id, _) ->
                id.name !in state.preferences.dismissedExamPresets && state.examGroups.none { it.presetId == id.name }
            }
            if (presets.isNotEmpty()) {
                item(key = "quick_exam_presets") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        presets.forEach { (id, label) ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier
                                .clip(RoundedCornerShape(10.dp)).background(Kairos2Tokens.GraphitePanel)) {
                                TextButton(onClick = { onQuickExamPreset(id) }) { Text(label) }
                                IconButton(onClick = { onDismissExamPreset(id) }, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Rounded.Close, "Dismiss $label preset", modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }
                }
            }

            if (state.examGroups.any { it.archivedAtMs != null }) item(key = "archived-exams") {
                TextButton(onClick = { showArchived = true }) { Text("Archived exams") }
            }
            item(key = "folders_header") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Text(
                            text = "EXAM FOLDERS",
                            color = Kairos2Tokens.SubtleSlate,
                            fontFamily = Kairos2Tokens.SpaceMonoFamily,
                            fontSize = 11.sp,
                            letterSpacing = 1.4.sp
                        )
                        Text(
                            text = "${folderPairs.size} folder(s) • ${folderPairs.sumOf { it.second.size }} paper(s)",
                            color = Kairos2Tokens.OffWhite,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Kairos2Tokens.Sapphire.copy(alpha = 0.16f))
                                .border(1.dp, Kairos2Tokens.Sapphire.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                .clickable {
                                    onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                                    initialAddTabIndex = 0
                                    showAddExamSheet = true
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = Kairos2Tokens.Sapphire, modifier = Modifier.size(16.dp))
                            Text("Add", color = Kairos2Tokens.Sapphire, fontFamily = Kairos2Tokens.SpaceMonoFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Undo banner if folder was just deleted
            lastDeletedGroup?.let { deleted ->
                item(key = "undo_delete_banner") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Kairos2Tokens.GraphiteElevated)
                            .border(1.dp, Kairos2Tokens.Sapphire.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "Removed ${deleted.title}",
                            color = Kairos2Tokens.OffWhite,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                                onRestoreExamGroup(deleted.id)
                                lastDeletedGroup = null
                            }
                        ) {
                            Text("Undo", color = Kairos2Tokens.Sapphire, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 3. 2-Column Exam Folder Grid V2 (~143dp card height, NO corner arrow icon)
            if (folderPairs.isEmpty()) {
                item(key = "empty_folders") {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Kairos2Tokens.GraphitePanel)
                            .border(1.dp, Kairos2Tokens.FolderOutline, RoundedCornerShape(18.dp))
                            .padding(18.dp)
                    ) {
                        Text("No exam folders yet", color = Kairos2Tokens.OffWhite, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "Load CBSE Class X / XII, JEE Main 2027, NEET 2026 baseline, or import custom exams.",
                            color = Kairos2Tokens.MutedGray,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
            } else {
                examFolderRows(folderPairs, { it.first.id }) { (group, papers), tileModifier ->
                    val countdown = ExamFolderMath.countdownBadge(papers.map { it.paper.examDateTimeMs }, today, zone)
                    val totalChapters = papers.sumOf { it.totalTopics }
                    ExamFolderTile(
                        id = group.id, title = group.title,
                        detail = if (totalChapters > 0) "${papers.sumOf { it.completedTopics }}/$totalChapters chapters complete"
                            else "${papers.size} subjects",
                        badge = countdown, tint = Color(group.colorHex), motion = folderMotion, reducedMotion = reducedMotion,
                        onOpen = {
                            onPlaySfx(KairosSfxEvent.FOLDER_OPEN)
                            openedPaperId = null
                            openedFolderId = group.id
                        },
                        modifier = tileModifier
                    )
                }
            }
        }
    }

    // Exact 4-Section Chapter Library Sheet (Spec §8 & §14: Saved Lectures, Question Practice Logger, Mock Test Analysis, Local Resources)
    libraryTarget?.let { (paperSummary, chapter) ->
        ChapterLibrary4SectionSheet(
            paperSummary = paperSummary,
            chapter = chapter,
            subjectTint = subjectColors[paperSummary.paper.id] ?: Kairos2Tokens.Sapphire,
            state = state,
            onDismiss = { libraryTarget = null },
            onResumeStudy = {
                libraryTarget = null
                onResumeStudy(it)
            },
            onSaveBookmark = onSaveBookmark,
            onPlaySfx = onPlaySfx,
            onAssignLectureNoteTopic = onAssignLectureNoteTopic,
            onDeleteLectureNote = onDeleteLectureNote,
            onLogPractice = onLogQuestionPractice,
            onDeletePractice = onDeletePracticeLog,
            onAddMock = onAddMockAttempt,
            onDeleteMock = onDeleteMockAttempt,
            onImportLocalResource = onImportLocalResource,
            onDeleteLocalResource = onDeleteLocalResource,
            onNotify = onNotify
        )
    }

    // Add Plan Task Dialog
    confirmOfficialDatesFor?.let { groupId ->
        val group = state.examGroups.firstOrNull { it.id == groupId }
        val templateId = ExamTemplateId.entries.firstOrNull { it.name == group?.presetId }
        val preview = state.subjectPapers.filter { it.paper.examGroupId == groupId }.mapNotNull { summary ->
            val date = templateId?.let { Cbse2027Schedule.find(it, summary.paper.subjectCode)?.date } ?: return@mapNotNull null
            "${summary.paper.name}: ${date.format(DateTimeFormatter.ofPattern("d MMM uuuu"))}"
        }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmOfficialDatesFor = null },
            title = { Text("Apply CBSE 2027 dates?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("This replaces matched subject dates, including manual edits. Chapters and study history remain unchanged.")
                    preview.forEach { Text(it, modifier = Modifier.padding(top = 4.dp)) }
                    Text("Review any previously exported Google Calendar events separately.", modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = {
                TextButton(enabled = preview.isNotEmpty(), onClick = {
                    onApplyOfficialCbseDates(groupId)
                    confirmOfficialDatesFor = null
                }) { Text("Apply dates") }
            },
            dismissButton = { TextButton(onClick = { confirmOfficialDatesFor = null }) { Text("Cancel") } }
        )
    }

    if (showAddPlanTaskDialog) {
        var titleDraft by remember { mutableStateOf("") }
        var minsDraft by remember { mutableStateOf("30") }
        var pickedPaperId by remember { mutableStateOf<String?>(state.subjectPapers.firstOrNull()?.paper?.id) }
        ModalBottomSheet(
            containerColor = Kairos2Tokens.GraphiteElevated,
            onDismissRequest = { showAddPlanTaskDialog = false }
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text("Add Today's Plan Task", color = Kairos2Tokens.OffWhite, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = titleDraft,
                    onValueChange = { titleDraft = it },
                    label = { Text("Task title (e.g. Solve Electrostatics PYQs)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = minsDraft,
                    onValueChange = { minsDraft = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Estimated minutes") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (state.subjectPapers.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = pickedPaperId == null,
                            onClick = { pickedPaperId = null },
                            label = { Text("General", fontSize = 11.sp) }
                        )
                        state.subjectPapers.take(6).forEach { sp ->
                            FilterChip(
                                selected = pickedPaperId == sp.paper.id,
                                onClick = { pickedPaperId = sp.paper.id },
                                label = { Text(sp.paper.name.substringBefore(" ("), fontSize = 11.sp) }
                            )
                        }
                    }
                }
                Button(
                    enabled = titleDraft.isNotBlank(),
                    onClick = {
                        onAddStudyPlanTask(
                            titleDraft.trim(),
                            minsDraft.toIntOrNull()?.coerceIn(5, 360) ?: 30,
                            pickedPaperId,
                            planDate
                        )
                        showAddPlanTaskDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Kairos2Tokens.Sapphire, contentColor = Kairos2Tokens.Graphite),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Save Task", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    if (showAddExamSheet) {
        AddExamBottomSheet(
            initialTabIndex = initialAddTabIndex,
            initialTemplate = ExamTemplatesCatalog.all.first(),
            onDismiss = { showAddExamSheet = false },
            onSaveManual = { examTitle, subject, epochMs, hrs, syllabus, pin, colorHex, maxMarks, priority ->
                onAddExamWithSubject(examTitle, subject, epochMs, hrs, syllabus, pin, colorHex, maxMarks, priority)
                showAddExamSheet = false
            },
            onSaveTemplate = { tmpl, stream, epochMs, colorHex, pin, selectedSubjects ->
                onAddExamFromTemplate(tmpl, stream, epochMs, colorHex, pin, selectedSubjects)
                showAddExamSheet = false
            },
            onSaveAiImport = { items, colorHex, pin ->
                onImportExamsFromAi(items, colorHex, pin)
                showAddExamSheet = false
            },
            onNotify = onNotify
        )
    }

    editingSummary?.let { summary ->
        EditSubjectPaperSheet(
            summary = summary,
            topics = state.topicsByPaper[summary.paper.id].orEmpty(),
            onDismiss = { editingSummary = null },
            onSave = { newName, dateMs, marks, priority, hrs, addedRaw, removedIds ->
                onUpdateSubjectPaperDetails(summary.paper.id, newName, dateMs, marks, priority, hrs, addedRaw, removedIds)
                editingSummary = null
            }
        )
    }

    confirmArchiveId?.let { id ->
        AlertDialog(
            onDismissRequest = { confirmArchiveId = null },
            title = { Text("Archive this exam?") },
            text = { Text("Its chapters and study history stay saved. Restore it from Archived exams.") },
            confirmButton = { TextButton(onClick = {
                onSetExamArchived(id, true)
                confirmArchiveId = null
                openedPaperId = null
                openedFolderId = null
            }) { Text("Archive") } },
            dismissButton = { TextButton(onClick = { confirmArchiveId = null }) { Text("Cancel") } }
        )
    }
    if (showArchived) AlertDialog(
        onDismissRequest = { showArchived = false },
        title = { Text("Archived exams") },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                state.examGroups.filter { it.archivedAtMs != null }.forEach { group ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(group.title, modifier = Modifier.weight(1f))
                        TextButton(onClick = { onSetExamArchived(group.id, false) }) { Text("Restore") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { showArchived = false }) { Text("Close") } }
    )
    if (showStudyAssistant) StudyPlanAssistant(previewStudyPlan, onAddRecommendation, onApplyReplan,
        onUndoReplan, onResumeStudy, onDismiss = { showStudyAssistant = false })

    revisionTopicPair?.let { (topic, paper) ->
        ScheduleRevisionSheet(
            topic = topic,
            paper = paper,
            revisions = state.revisionBlocks.filter { it.topicId == topic.id && !it.isCompleted },
            onDismiss = { revisionTopicPair = null },
            onConfirm = { editing, daysOffset ->
                if (editing == null) onScheduleRevision(topic, paper, daysOffset)
                else onRescheduleRevision(editing, daysOffset)
                revisionTopicPair = null
            },
            onSkip = onSkipRevision
        )
    }
}

@Composable
private fun SubjectReadinessPanel(
    state: KairosUiState,
    topics: List<SyllabusTopicEntity>,
    onReview: (SyllabusTopicEntity) -> Unit,
    onOpenChapter: (SyllabusTopicEntity) -> Unit
) {
    val cutoff = state.preferences.studyDayCutoffHour to state.preferences.studyDayCutoffMinute
    val readiness = remember(topics, state.sessions, state.revisionBlocks, state.todayLogicalDate, cutoff) {
        RevisionReadiness.forSubject(topics, state.sessions, state.revisionBlocks, state.todayLogicalDate,
            ZoneId.systemDefault(), cutoff.first, cutoff.second)
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().background(Kairos2Tokens.GraphitePanel, RoundedCornerShape(16.dp)).padding(14.dp)
    ) {
        Text("Readiness", color = Kairos2Tokens.OffWhite, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        val syllabus = if (readiness.chosenCount == 0) "Unavailable" else
            "${readiness.completedCount} of ${readiness.chosenCount} chapters complete"
        val review = if (readiness.reviewEligibleCount == 0) "Unavailable" else
            "${readiness.reviewedCount} of ${readiness.reviewEligibleCount} eligible chapters reviewed"
        Text("Syllabus · $syllabus", color = Kairos2Tokens.OffWhite, fontSize = 13.sp)
        Text("Revision · $review", color = Kairos2Tokens.OffWhite, fontSize = 13.sp)
        Text("Eligible chapters are completed or have a revision planned.", color = Kairos2Tokens.MutedGray, fontSize = 12.sp)
        if (readiness.answeredCount == 0) {
            Text("Confidence · Unknown · ${readiness.chosenCount} unanswered", color = Kairos2Tokens.MutedGray, fontSize = 13.sp)
        } else {
            Text("Confidence · ${readiness.answeredCount} of ${readiness.chosenCount} rated",
                color = Kairos2Tokens.OffWhite, fontSize = 13.sp)
            Text(
                "${readiness.confidence[ConfidenceRating.ROUGH] ?: 0} need more practice · " +
                    "${readiness.confidence[ConfidenceRating.OKAY] ?: 0} understood most · " +
                    "${readiness.confidence[ConfidenceRating.SOLID] ?: 0} confident",
                color = Kairos2Tokens.MutedGray, fontSize = 12.sp
            )
        }
        readiness.incomplete.firstOrNull()?.let { topic ->
            TextButton(onClick = { onOpenChapter(topic) }) { Text("${readiness.incomplete.size} incomplete · ${topic.title}") }
        }
        readiness.due.firstOrNull()?.let { block ->
            topics.firstOrNull { it.id == block.topicId }?.let { topic ->
                TextButton(onClick = { onReview(topic) }) { Text("${readiness.due.size} due · ${topic.title}") }
            }
        }
    }
}

@Composable
private fun TodayStudyPlanCard(
    overview: com.kairos.app.domain.StudyPlanOverview,
    title: String,
    isCurrentStudyDay: Boolean,
    onUseCurrentStudyDay: () -> Unit,
    expanded: Boolean,
    reducedMotion: Boolean,
    onToggleExpand: () -> Unit,
    onSuggestPlan: () -> Unit,
    onAddTask: () -> Unit,
    onToggleDone: (StudyPlanTaskEntity) -> Unit,
    onOpenFocus: (StudyPlanTaskEntity) -> Unit,
    onMoveTask: (String, Boolean) -> Unit,
    onRemoveTask: (String) -> Unit,
    onReschedulePending: (StudyPlanTaskEntity) -> Unit,
    onDismissPending: (String) -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Kairos2Tokens.GraphitePanel)
            .border(1.dp, Kairos2Tokens.FolderOutline, RoundedCornerShape(18.dp))
            .padding(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .kaiTourAnchor(KaiTourStop.EXAMS)
                .clickable(onClick = onToggleExpand)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Kairos2Tokens.Sapphire,
                    fontFamily = Kairos2Tokens.SpaceMonoFamily,
                    fontSize = 11.sp,
                    letterSpacing = 1.2.sp
                )
                Text(
                    text = if (overview.totalCount == 0) {
                        "No tasks planned"
                    } else {
                        val adaptedCount = overview.todayTasks.count { it.rescheduledFromDateIso != null && !it.isCompleted }
                        val base = "${overview.completedCount}/${overview.totalCount} done • ${overview.plannedMinutes}m planned"
                        if (adaptedCount > 0) "$base • $adaptedCount adapted" else base
                    },
                    color = Kairos2Tokens.OffWhite,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = Kairos2Tokens.MutedGray
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = if (reducedMotion) fadeIn() else expandVertically() + fadeIn(),
            exit = if (reducedMotion) fadeOut() else shrinkVertically() + fadeOut()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!isCurrentStudyDay) TextButton(onClick = onUseCurrentStudyDay) {
                    Text("Current study day", fontSize = 11.5.sp)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isCurrentStudyDay) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .height(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Kairos2Tokens.GraphiteElevated)
                                .border(1.dp, Kairos2Tokens.FolderOutline, RoundedCornerShape(10.dp))
                                .clickable(onClick = onSuggestPlan)
                                .padding(horizontal = 12.dp)
                        ) {
                            Text(
                                text = "Study options",
                                color = Kairos2Tokens.OffWhite,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .height(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Kairos2Tokens.Sapphire.copy(alpha = 0.14f))
                            .border(1.dp, Kairos2Tokens.Sapphire.copy(alpha = 0.42f), RoundedCornerShape(10.dp))
                            .clickable(onClick = onAddTask)
                            .padding(horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = Kairos2Tokens.Sapphire,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Add task",
                            color = Kairos2Tokens.Sapphire,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                val slotFormatter = DateTimeFormatter.ofPattern("h:mm a")
                val slotZone = ZoneId.systemDefault()
                overview.todayTasks.forEachIndexed { idx, task ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Kairos2Tokens.GraphiteElevated)
                            .clickable { onToggleDone(task) }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = if (task.isCompleted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (task.isCompleted) Color(0xFF34A87F) else Kairos2Tokens.Sapphire,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = task.title,
                                color = if (task.isCompleted) Kairos2Tokens.MutedGray else Kairos2Tokens.OffWhite,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val meta = if (task.explanation.isNotBlank()) {
                                "${task.estimatedMinutes}m • ${task.explanation}"
                            } else {
                                "${task.estimatedMinutes}m"
                            }
                            val slot = task.plannedStartMs?.let { Instant.ofEpochMilli(it).atZone(slotZone).format(slotFormatter) }
                            Text(listOfNotNull(slot, meta).joinToString(" · "), color = Kairos2Tokens.MutedGray,
                                fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (!task.isCompleted) {
                            IconButton(onClick = { onOpenFocus(task) }, modifier = Modifier.size(38.dp)) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Open Focus for ${task.title}",
                                    tint = Kairos2Tokens.Sapphire, modifier = Modifier.size(18.dp))
                            }
                        }
                        if (idx > 0) {
                            IconButton(onClick = { onMoveTask(task.id, true) }, modifier = Modifier.size(26.dp)) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", tint = Kairos2Tokens.MutedGray, modifier = Modifier.size(14.dp))
                            }
                        }
                        IconButton(onClick = { onRemoveTask(task.id) }, modifier = Modifier.size(26.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = Kairos2Tokens.MutedGray, modifier = Modifier.size(14.dp))
                        }
                    }
                }

                // Embedded Pending Tasks from earlier days (calm, guilt-free)
                if (overview.pendingTasks.isNotEmpty()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF101319))
                            .border(1.dp, Kairos2Tokens.FolderOutline.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "PENDING TASKS (${overview.pendingTasks.size})",
                            color = Kairos2Tokens.SubtleSlate,
                            fontFamily = Kairos2Tokens.SpaceMonoFamily,
                            fontSize = 10.sp,
                            letterSpacing = 1.sp
                        )
                        overview.pendingTasks.take(4).forEach { pending ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = pending.title,
                                    color = Kairos2Tokens.OffWhite,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(onClick = { onReschedulePending(pending) }, modifier = Modifier.height(30.dp)) {
                                        Text("Today", color = Kairos2Tokens.Sapphire, fontSize = 11.sp)
                                    }
                                    TextButton(onClick = { onDismissPending(pending.id) }, modifier = Modifier.height(30.dp)) {
                                        Text("Dismiss", color = Kairos2Tokens.MutedGray, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun <T> LazyListScope.examFolderRows(
    entries: List<T>,
    itemId: (T) -> String,
    content: @Composable (T, Modifier) -> Unit
) {
    items(entries.chunked(2), key = { row -> row.joinToString("_") { itemId(it) } }) { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            row.forEach { entry -> key(itemId(entry)) { content(entry, Modifier.weight(1f)) } }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/**
 * Spec §8 & §14: Exact 4-section Chapter Library:
 * 0 = Saved Lectures
 * 1 = Question Practice Logger
 * 2 = Mock Test Analysis
 * 3 = Local Resources
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChapterLibrary4SectionSheet(
    paperSummary: SubjectPaperSummary,
    chapter: NumberedExamChapter,
    subjectTint: Color,
    state: KairosUiState,
    onDismiss: () -> Unit,
    onResumeStudy: (StudyFocusTarget) -> Unit,
    onSaveBookmark: (String?, String, String, String, String, Int?) -> Unit,
    onPlaySfx: (KairosSfxEvent) -> Unit,
    onAssignLectureNoteTopic: (String, String, String) -> Unit,
    onDeleteLectureNote: (String) -> Unit,
    onLogPractice: (String, String, Int, Int, Int, String, String) -> Unit,
    onDeletePractice: (String) -> Unit,
    onAddMock: (String, String, String, String, Double, Double, Double) -> Unit,
    onDeleteMock: (String) -> Unit,
    onImportLocalResource: (String, String, Uri, String?) -> Unit,
    onDeleteLocalResource: (LocalResourceEntity) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    var sectionIndex by remember { mutableIntStateOf(0) }
    var showBookmark by remember { mutableStateOf(false) }
    var bookmarkToEdit by remember { mutableStateOf<LocalResourceEntity?>(null) }
    val paperId = paperSummary.paper.id
    val topic = chapter.topic

    val safImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportLocalResource(paperId, topic.id, uri, null)
        }
    }
    if (showBookmark) {
        ResourceBookmarkDialog(
            state = state,
            onDismiss = { showBookmark = false },
            onSave = onSaveBookmark,
            existing = bookmarkToEdit,
            initialPaperId = paperId,
            initialTopicId = topic.id
        )
    }

    val chaptersByLecture = remember(state.sessions, state.lectureSegments, paperId) {
        val sessionsById = state.sessions.asSequence().filter { !it.isDeleted && it.subjectPaperId == paperId }
            .associateBy { it.id }
        state.lectureSegments.asSequence().filterNot { it.isDeleted }.mapNotNull { segment ->
            sessionsById[segment.focusSessionId]?.topicId?.let { segment.lectureKey to it }
        }.groupBy({ it.first }, { it.second })
    }
    val subjectNotes = remember(state.lectureNotes, chaptersByLecture, paperId, topic.id) {
        state.lectureNotes.filter { note ->
            !note.isDeleted && note.subjectPaperId == paperId &&
                (chaptersByLecture[note.lectureKey]?.contains(topic.id) ?: true)
        }
    }
    val unassignedNotes = remember(state.lectureNotes) {
        state.lectureNotes.filter { !it.isDeleted && it.subjectPaperId == null }.take(12)
    }
    val practiceLogs = remember(state.practiceLogs, paperId, topic.id) {
        state.practiceLogs.filter { it.subjectPaperId == paperId && it.topicId == topic.id }
    }
    val practiceSummary = remember(practiceLogs) {
        ChapterAnalyticsCalculator.summarizePracticeLogs(practiceLogs)
    }
    val mockAttempts = remember(state.mockAttempts, paperId, topic.id) {
        state.mockAttempts.filter { it.subjectPaperId == paperId && it.topicId == topic.id }
    }
    val mockSummary = remember(mockAttempts) {
        ChapterAnalyticsCalculator.summarizeMocks(mockAttempts)
    }
    val resources = remember(state.localResources, paperId, topic.id) {
        state.localResources.filter { it.subjectPaperId == paperId && it.topicId == topic.id }
    }

    ModalBottomSheet(
        containerColor = Kairos2Tokens.GraphiteElevated,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        onDismissRequest = onDismiss
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 18.dp, vertical = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "${paperSummary.paper.name} · ${chapter.label}",
                        color = subjectTint, fontFamily = Kairos2Tokens.SpaceMonoFamily, fontSize = 11.sp
                    )
                    Text(chapter.title, color = Kairos2Tokens.OffWhite, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Kairos2Tokens.MutedGray)
                }
            }

            GlideSelect(
                options = listOf("Lectures", "Practice", "Mocks", "Resources"),
                selectedIndex = sectionIndex,
                onSelect = {
                    onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                    sectionIndex = it
                }
            )

            when (sectionIndex) {
                0 -> {
                    StudyContinuityPanel(state, onResumeStudy, onNotify, paperId, topic.id)
                    // 1. Saved Lectures
                    if (subjectNotes.isEmpty()) {
                        Text("No saved lecture notes for this subject yet.", color = Kairos2Tokens.MutedGray, fontSize = 13.sp)
                    } else {
                        Text("Chapter and subject notes", color = Kairos2Tokens.SubtleSlate, fontSize = 12.sp)
                        subjectNotes.forEach { note ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Kairos2Tokens.GraphitePanel)
                                    .padding(12.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(note.lectureTitle, color = Kairos2Tokens.Sapphire, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val position = if (note.timestampMs < 0) "Position unknown"
                                        else StudyDayCalculator.formatDurationHms(note.timestampMs)
                                    Text("$position • ${note.noteText}", color = Kairos2Tokens.OffWhite, fontSize = 13.sp)
                                }
                                IconButton(onClick = { onDeleteLectureNote(note.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete note", tint = Kairos2Tokens.MutedGray, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    if (unassignedNotes.isNotEmpty()) {
                        Text("Assign Unclassified Lecture Notes", color = Kairos2Tokens.SubtleSlate, fontFamily = Kairos2Tokens.SpaceMonoFamily, fontSize = 11.sp)
                        unassignedNotes.forEach { note ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Kairos2Tokens.Graphite)
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(note.lectureTitle, color = Kairos2Tokens.OffWhite, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(note.noteText, color = Kairos2Tokens.MutedGray, fontSize = 11.sp, maxLines = 1)
                                }
                                TextButton(onClick = { onAssignLectureNoteTopic(note.id, paperId, topic.id) }) {
                                    Text("Attach", color = Kairos2Tokens.Sapphire, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // 2. Question Practice Logger
                    val accStr = practiceSummary.accuracyFraction?.let { "${(it * 100.0).roundToInt()}%" } ?: "—"
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Kairos2Tokens.GraphitePanel)
                            .padding(12.dp)
                    ) {
                        Text("Correct ${practiceSummary.totalCorrect} / ${practiceSummary.attempted}", color = Kairos2Tokens.OffWhite, fontFamily = Kairos2Tokens.SpaceMonoFamily, fontSize = 12.sp)
                        Text("Accuracy: $accStr", color = Kairos2Tokens.Sapphire, fontFamily = Kairos2Tokens.SpaceMonoFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    var cStr by remember { mutableStateOf("") }
                    var iStr by remember { mutableStateOf("") }
                    var sStr by remember { mutableStateOf("") }
                    var srcStr by remember { mutableStateOf("") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(value = cStr, onValueChange = { cStr = it.filter { ch -> ch.isDigit() } }, label = { Text("Correct") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = iStr, onValueChange = { iStr = it.filter { ch -> ch.isDigit() } }, label = { Text("Wrong") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = sStr, onValueChange = { sStr = it.filter { ch -> ch.isDigit() } }, label = { Text("Skip") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = srcStr, onValueChange = { srcStr = it }, label = { Text("Source (e.g. HC Verma, NCERT Exemplar)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            onLogPractice(
                                paperId,
                                topic.id,
                                cStr.toIntOrNull() ?: 0,
                                iStr.toIntOrNull() ?: 0,
                                sStr.toIntOrNull() ?: 0,
                                srcStr.trim(),
                                ""
                            )
                            cStr = ""; iStr = ""; sStr = ""; srcStr = ""
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Kairos2Tokens.Sapphire, contentColor = Kairos2Tokens.Graphite),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) { Text("Log Practice", fontWeight = FontWeight.Bold) }

                    practiceLogs.forEach { log ->
                        val logAcc = ChapterAnalyticsCalculator.computeAccuracy(log.correctCount, log.incorrectCount)
                            ?.let { "${(it * 100).roundToInt()}%" } ?: "—"
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Kairos2Tokens.GraphitePanel)
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(log.sourceLabel.ifBlank { log.logicalDateIso }, color = Kairos2Tokens.OffWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text("${log.correctCount}✓ ${log.incorrectCount}✗ ${log.skippedCount} skip • $logAcc", color = Kairos2Tokens.MutedGray, fontFamily = Kairos2Tokens.SpaceMonoFamily, fontSize = 11.sp)
                            }
                            IconButton(onClick = { onDeletePractice(log.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Kairos2Tokens.MutedGray, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                2 -> {
                    // 3. Mock Test Analysis
                    val latest = mockSummary.latestPercentage?.let { "%.1f%%".format(Locale.US, it) } ?: "—"
                    val best = mockSummary.bestPercentage?.let { "%.1f%%".format(Locale.US, it) } ?: "—"
                    val avg = mockSummary.averagePercentage?.let { "%.1f%%".format(Locale.US, it) } ?: "—"
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Kairos2Tokens.GraphitePanel)
                            .padding(12.dp)
                    ) {
                        Text("Latest $latest", color = Kairos2Tokens.OffWhite, fontFamily = Kairos2Tokens.SpaceMonoFamily, fontSize = 11.sp)
                        Text("Best $best", color = Color(0xFF34A87F), fontFamily = Kairos2Tokens.SpaceMonoFamily, fontSize = 11.sp)
                        Text("Avg $avg", color = Kairos2Tokens.Sapphire, fontFamily = Kairos2Tokens.SpaceMonoFamily, fontSize = 11.sp)
                    }

                    var testName by remember { mutableStateOf("") }
                    var obtainedStr by remember { mutableStateOf("") }
                    var maxStr by remember { mutableStateOf("") }
                    OutlinedTextField(value = testName, onValueChange = { testName = it }, label = { Text("Mock test title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(value = obtainedStr, onValueChange = { obtainedStr = it }, label = { Text("Marks scored") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = maxStr, onValueChange = { maxStr = it }, label = { Text("Max marks") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Button(
                        enabled = testName.isNotBlank(),
                        onClick = {
                            onAddMock(
                                paperId,
                                topic.id,
                                testName.trim(),
                                LocalDate.now().toString(),
                                obtainedStr.toDoubleOrNull() ?: 0.0,
                                maxStr.toDoubleOrNull()?.coerceAtLeast(1.0) ?: 100.0,
                                0.0
                            )
                            testName = ""; obtainedStr = ""; maxStr = ""
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Kairos2Tokens.Amethyst, contentColor = Kairos2Tokens.Graphite),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) { Text("Record Mock Attempt", fontWeight = FontWeight.Bold) }

                    mockSummary.attempts.reversed().forEach { item ->
                        val a = item.attempt
                        val pctText = item.percentageScore?.let { "%.1f%%".format(Locale.US, it) } ?: "—"
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Kairos2Tokens.GraphitePanel)
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(a.testLabel, color = Kairos2Tokens.OffWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text("${a.obtainedMarks}/${a.maxMarks} ($pctText) • ${a.testDateIso}", color = Kairos2Tokens.MutedGray, fontFamily = Kairos2Tokens.SpaceMonoFamily, fontSize = 11.sp)
                            }
                            IconButton(onClick = { onDeleteMock(a.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Kairos2Tokens.MutedGray, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                3 -> {
                    // 4. Local Resources
                    OutlinedButton(
                        onClick = { safImportLauncher.launch(arrayOf("*/*")) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import Local PDF / Note")
                    }
                    OutlinedButton(
                        onClick = {
                            bookmarkToEdit = null
                            showBookmark = true
                        },
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) { Text("Add web bookmark") }

                    if (resources.isEmpty()) {
                        Text("No files or bookmarks yet.", color = Kairos2Tokens.MutedGray, fontSize = 13.sp)
                    } else {
                        resources.forEach { res ->
                            val kb = (res.sizeBytes / 1024L).coerceAtLeast(1L)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Kairos2Tokens.GraphitePanel)
                                    .clickable {
                                        if (res.webUrl != null) {
                                            val savedUrl = StudyContinuity.resourceUrl(res.webUrl)
                                            if (savedUrl == null) onNotify("This bookmark URL is unavailable")
                                            else runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(savedUrl))) }
                                                .onFailure { onNotify("No installed app can open this bookmark") }
                                            return@clickable
                                        }
                                        val file = LocalResourceStore.resolveFile(context, res.relativePath)
                                        if (file != null && file.exists()) {
                                            runCatching {
                                                val uri = FileProvider.getUriForFile(
                                                    context,
                                                    "${context.packageName}.fileprovider",
                                                    file
                                                )
                                                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                                    setDataAndType(uri, res.mimeType.ifBlank { "*/*" })
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                context.startActivity(viewIntent)
                                            }.onFailure {
                                                onNotify("No installed viewer for ${res.mimeType}")
                                            }
                                        } else {
                                            onNotify("File missing locally")
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(res.title, color = Kairos2Tokens.OffWhite, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(res.webUrl ?: "${res.originalFileName} • ${kb} KB", color = Kairos2Tokens.MutedGray,
                                        fontFamily = Kairos2Tokens.SpaceMonoFamily, fontSize = 10.sp, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis)
                                }
                                if (res.webUrl != null) {
                                    IconButton(onClick = {
                                        bookmarkToEdit = res
                                        showBookmark = true
                                    }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit bookmark",
                                            tint = Kairos2Tokens.Sapphire, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open", tint = Kairos2Tokens.Sapphire, modifier = Modifier.size(16.dp))
                                IconButton(onClick = { onDeleteLocalResource(res) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = Kairos2Tokens.MutedGray, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun EditSubjectPaperSheet(
    summary: SubjectPaperSummary,
    topics: List<SyllabusTopicEntity>,
    onDismiss: () -> Unit,
    onSave: (String, Long, Int, Int, Float, String, List<String>) -> Unit
) {
    val colors = LocalKairosColors.current
    val paper = summary.paper
    var nameDraft by remember(paper.id) { mutableStateOf(paper.name) }
    var marksText by remember(paper.id) { mutableStateOf(paper.maxMarks.toString()) }
    var hoursText by remember(paper.id) { mutableStateOf(paper.targetHours.toInt().toString()) }
    var priority by remember(paper.id) { mutableIntStateOf(paper.priority) }
    var dateMs by remember(paper.id) { mutableLongStateOf(paper.examDateTimeMs) }
    var showDatePicker by remember { mutableStateOf(false) }

    var pendingChapterInput by remember { mutableStateOf("") }
    var stagedNewChapters by remember { mutableStateOf(listOf<String>()) }
    var removedTopicIds by remember(paper.id) { mutableStateOf(setOf<String>()) }
    val remainingTopics = topics.filter { it.id !in removedTopicIds }

    val zone = ZoneId.systemDefault()
    val dateLabel = remember(dateMs) {
        if (dateMs <= 0L) "Set date"
        else Instant.ofEpochMilli(dateMs).atZone(zone).toLocalDate().format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))
    }

    ModalBottomSheet(
        containerColor = Kairos2Tokens.GraphiteElevated,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        onDismissRequest = onDismiss
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Edit Paper Details", color = Kairos2Tokens.OffWhite, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Kairos2Tokens.MutedGray)
                }
            }
            OutlinedTextField(value = nameDraft, onValueChange = { nameDraft = it }, label = { Text("Subject Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(value = marksText, onValueChange = { marksText = it.filter { ch -> ch.isDigit() } }, label = { Text("Marks") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = hoursText, onValueChange = { hoursText = it.filter { ch -> ch.isDigit() } }, label = { Text("Target Hrs") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1 to "Normal", 2 to "Important", 3 to "High").forEach { (lvl, lbl) ->
                    FilterChip(selected = priority == lvl, onClick = { priority = lvl }, label = { Text(lbl, fontSize = 11.sp) })
                }
                OutlinedButton(onClick = { showDatePicker = true }, shape = RoundedCornerShape(999.dp), modifier = Modifier.height(34.dp)) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(dateLabel, fontSize = 11.sp)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = pendingChapterInput,
                    onValueChange = { pendingChapterInput = it },
                    label = { Text("Add chapter") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        val c = pendingChapterInput.trim()
                        if (c.isNotEmpty()) { stagedNewChapters = stagedNewChapters + c; pendingChapterInput = "" }
                    }),
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = {
                        val c = pendingChapterInput.trim()
                        if (c.isNotEmpty()) { stagedNewChapters = stagedNewChapters + c; pendingChapterInput = "" }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(50.dp)
                ) { Icon(Icons.Rounded.Add, contentDescription = "Add chapter") }
            }

            stagedNewChapters.forEachIndexed { idx, ch ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(colors.accent.copy(alpha = 0.14f)).padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text("+ $ch", color = Kairos2Tokens.OffWhite, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = { stagedNewChapters = stagedNewChapters.filterIndexed { i, _ -> i != idx } }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = colors.danger, modifier = Modifier.size(16.dp))
                    }
                }
            }

            remainingTopics.forEach { t ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Kairos2Tokens.GraphitePanel).padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(t.title, color = Kairos2Tokens.OffWhite, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = { removedTopicIds = removedTopicIds + t.id }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = colors.danger, modifier = Modifier.size(16.dp))
                    }
                }
            }

            SpecularActionButton(
                text = "Save Changes",
                enabled = nameDraft.isNotBlank(),
                height = 50.dp,
                onClick = {
                    val addedAll = (stagedNewChapters + listOfNotNull(pendingChapterInput.trim().takeIf { it.isNotEmpty() })).joinToString("\n")
                    onSave(
                        nameDraft.trim(),
                        dateMs,
                        marksText.toIntOrNull()?.coerceIn(1, 2000) ?: 100,
                        priority,
                        (hoursText.toFloatOrNull() ?: paper.targetHours).coerceAtLeast(1f),
                        addedAll,
                        removedTopicIds.toList()
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = if (dateMs > 0L) dateMs else System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { dateMs = it }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = pickerState) }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AddExamBottomSheet(
    initialTabIndex: Int,
    initialTemplate: OfficialExamTemplate,
    onDismiss: () -> Unit,
    onSaveManual: (String, String, Long, Float, String, Boolean, Long, Int, Int) -> Unit,
    onSaveTemplate: (OfficialExamTemplate, Cbse12Stream, Long, Long, Boolean, Set<String>?) -> Unit,
    onSaveAiImport: (List<ParsedAiExamItem>, Long, Boolean) -> Unit,
    onNotify: (String) -> Unit
) {
    val colors = LocalKairosColors.current
    val clipboard = LocalClipboardManager.current
    val zone = ZoneId.systemDefault()

    var tabIndex by remember(initialTabIndex) { mutableIntStateOf(initialTabIndex.coerceIn(0, 1)) }
    var chosenColorHex by remember(initialTemplate) { mutableLongStateOf(initialTemplate.defaultColorHex) }
    var pinToCalendar by remember { mutableStateOf(true) }
    var selectedDateMs by remember(initialTemplate) { mutableLongStateOf(initialTemplate.defaultExamEpochMs()) }
    var showDatePicker by remember { mutableStateOf(false) }

    var selectedTemplate by remember(initialTemplate) { mutableStateOf(initialTemplate) }
    var useSecondarySession by remember { mutableStateOf(false) }
    var cbse12Stream by remember { mutableStateOf(Cbse12Stream.SCIENCE) }

    val availableSubjects = remember(selectedTemplate, cbse12Stream) {
        selectedTemplate.selectableSubjects(cbse12Stream)
    }
    val isCbsePreset = Cbse2027Schedule.classNumber(selectedTemplate.id) != null
    var subjectSearch by remember(selectedTemplate) { mutableStateOf("") }
    var selectedSubjectNames by remember(selectedTemplate) {
        mutableStateOf(if (isCbsePreset) emptySet<String>()
            else availableSubjects.filter { it.isCoreDefault }.map { it.name }.toSet())
    }

    var customGroup by remember { mutableStateOf("") }
    var customSubject by remember { mutableStateOf("") }
    var customMarksText by remember { mutableStateOf("100") }
    var customPriority by remember { mutableIntStateOf(2) }
    var customHours by remember { mutableIntStateOf(20) }
    var customSyllabus by remember { mutableStateOf("") }
    var aiRawText by remember { mutableStateOf("") }
    val parsedAiItems = remember(aiRawText) { ExamAiImporterParser.parse(aiRawText) }

    val dateLabel = remember(selectedDateMs) {
        Instant.ofEpochMilli(selectedDateMs).atZone(zone).toLocalDate().format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))
    }

    ModalBottomSheet(
        containerColor = Kairos2Tokens.GraphiteElevated,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
            ) {
            GlideSelect(
                options = listOf("Presets", "Manual"),
                selectedIndex = tabIndex,
                onSelect = { idx ->
                    tabIndex = idx
                    if (idx == 0) selectedDateMs = selectedTemplate.defaultExamEpochMs(useSecondarySession)
                }
            )

            when (tabIndex) {
                0 -> {
                    ExamTemplatesCatalog.all.forEach { tmpl ->
                        val isSelected = tmpl.id == selectedTemplate.id
                        val tCol = Color(tmpl.defaultColorHex)
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Kairos2Tokens.GraphitePanel)
                                .border(if (isSelected) 1.5.dp else 1.dp, if (isSelected) tCol else Kairos2Tokens.FolderOutline, RoundedCornerShape(14.dp))
                                .clickable {
                                    selectedTemplate = tmpl
                                    useSecondarySession = false
                                    chosenColorHex = tmpl.defaultColorHex
                                    selectedDateMs = tmpl.defaultExamEpochMs(false)
                                }
                                .padding(12.dp)
                        ) {
                            Text(tmpl.examName, color = Kairos2Tokens.OffWhite, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(tmpl.scheduleStatusBadge, color = if (tmpl.isOfficialDateConfirmed) tCol else Kairos2Tokens.Amethyst, fontSize = 11.sp)
                            Text(tmpl.subtitle, color = Kairos2Tokens.MutedGray, fontSize = 11.sp)

                            if (isSelected) {
                                if (tmpl.id == ExamTemplateId.CBSE_CLASS_12) {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(Cbse12Stream.SCIENCE, Cbse12Stream.COMMERCE, Cbse12Stream.HUMANITIES).forEach { stream ->
                                            FilterChip(selected = cbse12Stream == stream, onClick = { cbse12Stream = stream }, label = { Text(stream.label, fontSize = 10.sp) })
                                        }
                                    }
                                }
                                Text("Subjects (${selectedSubjectNames.size} selected)", color = tCol, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                if (isCbsePreset) {
                                    OutlinedTextField(
                                        value = subjectSearch, onValueChange = { subjectSearch = it },
                                        label = { Text("Find subject or code") }, singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (availableSubjects.any { it.name in selectedSubjectNames && it.chapters.isEmpty() }) {
                                        Text("Selected electives without bundled chapters can be edited after import.",
                                            color = Kairos2Tokens.MutedGray, fontSize = 11.sp)
                                    }
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    availableSubjects.filter { spec ->
                                        subjectSearch.isBlank() || spec.name.contains(subjectSearch, ignoreCase = true) ||
                                            spec.subjectCode.orEmpty().contains(subjectSearch)
                                    }.forEach { spec ->
                                        val picked = spec.name in selectedSubjectNames
                                        FilterChip(
                                            selected = picked,
                                            onClick = {
                                                selectedSubjectNames = if (picked) {
                                                    selectedSubjectNames - spec.name
                                                } else {
                                                    selectedSubjectNames + spec.name
                                                }
                                            },
                                            label = {
                                                val date = Cbse2027Schedule.find(selectedTemplate.id, spec.subjectCode)?.date
                                                val label = if (date != null) "${spec.name} · ${spec.subjectCode} · ${date.format(DateTimeFormatter.ofPattern("d MMM"))}"
                                                else spec.name
                                                Text(label, fontSize = 10.sp)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    OutlinedTextField(value = customSubject, onValueChange = { customSubject = it }, label = { Text("Subject Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(value = customGroup, onValueChange = { customGroup = it }, label = { Text("Folder Label") }, singleLine = true, modifier = Modifier.weight(1.4f))
                        OutlinedTextField(value = customMarksText, onValueChange = { customMarksText = it.filter { ch -> ch.isDigit() } }, label = { Text("Marks") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(0.9f))
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1 to "Normal", 2 to "Important", 3 to "High").forEach { (lvl, lbl) ->
                            FilterChip(selected = customPriority == lvl, onClick = { customPriority = lvl }, label = { Text(lbl, fontSize = 11.sp) })
                        }
                        listOf(15, 30, 50).forEach { hrs ->
                            FilterChip(selected = customHours == hrs, onClick = { customHours = hrs }, label = { Text("${hrs}h", fontSize = 11.sp) })
                        }
                    }
                    OutlinedTextField(value = customSyllabus, onValueChange = { customSyllabus = it }, label = { Text("Chapters (1 per line)") }, minLines = 3, maxLines = 5, modifier = Modifier.fillMaxWidth())
                }
                2 -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { clipboard.setText(AnnotatedString(ExamAiImporterParser.CHATGPT_PROMPT)); onNotify("Prompt copied!") }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Prompt", fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = { clipboard.getText()?.text?.takeIf { it.isNotBlank() }?.let { aiRawText = it } }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Paste", fontSize = 12.sp)
                        }
                    }
                    OutlinedTextField(
                        value = aiRawText,
                        onValueChange = { aiRawText = it },
                        label = { Text("Paste ChatGPT JSON / response") },
                        minLines = 4,
                        maxLines = 7,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            if (parsedAiItems.isNotEmpty()) onSaveAiImport(parsedAiItems, chosenColorHex, pinToCalendar)
                        }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown && ev.key == Key.Enter && !ev.isShiftPressed && parsedAiItems.isNotEmpty()) {
                                    onSaveAiImport(parsedAiItems, chosenColorHex, pinToCalendar)
                                    true
                                } else false
                            }
                    )
                }
            }

            if (tabIndex == 1 || (tabIndex == 0 && !isCbsePreset)) {
                OutlinedButton(onClick = { showDatePicker = true }, shape = RoundedCornerShape(999.dp)) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Date: $dateLabel", fontSize = 12.sp)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EXAM_COLOR_PALETTE.forEach { swatch ->
                    val active = swatch.hex == chosenColorHex
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(swatch.hex))
                            .border(if (active) 2.5.dp else 0.dp, Color.White, CircleShape)
                            .clickable { chosenColorHex = swatch.hex }
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { pinToCalendar = !pinToCalendar }) {
                Checkbox(checked = pinToCalendar, onCheckedChange = { pinToCalendar = it })
                Text("Pin exam milestones to Calendar", color = Kairos2Tokens.MutedGray, fontSize = 12.sp)
            }
            }

            Spacer(Modifier.height(10.dp))
            SpecularActionButton(
                text = when (tabIndex) {
                    0 -> "Load ${selectedTemplate.badge}"
                    2 -> if (parsedAiItems.isEmpty()) "Paste Valid AI Output" else "Import ${parsedAiItems.size} Exam(s)"
                    else -> "Add Subject"
                },
                enabled = when (tabIndex) {
                    1 -> customSubject.isNotBlank() || customGroup.isNotBlank()
                    2 -> parsedAiItems.isNotEmpty()
                    else -> selectedSubjectNames.isNotEmpty()
                },
                height = 50.dp,
                onClick = {
                    when (tabIndex) {
                        0 -> onSaveTemplate(selectedTemplate, cbse12Stream, selectedDateMs, chosenColorHex, pinToCalendar, selectedSubjectNames)
                        1 -> onSaveManual(
                            customGroup.ifBlank { customSubject },
                            customSubject.ifBlank { customGroup },
                            selectedDateMs,
                            customHours.toFloat(),
                            customSyllabus,
                            pinToCalendar,
                            chosenColorHex,
                            customMarksText.toIntOrNull()?.coerceIn(1, 2000) ?: 100,
                            customPriority
                        )
                        2 -> if (parsedAiItems.isNotEmpty()) onSaveAiImport(parsedAiItems, chosenColorHex, pinToCalendar)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = selectedDateMs)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { selectedDateMs = it }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = pickerState) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleRevisionSheet(
    topic: SyllabusTopicEntity,
    paper: SubjectPaperSummary,
    revisions: List<RevisionBlockEntity>,
    onDismiss: () -> Unit,
    onConfirm: (RevisionBlockEntity?, Long) -> Unit,
    onSkip: (RevisionBlockEntity) -> Unit
) {
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var customDays by rememberSaveable { mutableStateOf("") }
    val editing = revisions.firstOrNull { it.id == editingId }
    val zone = ZoneId.systemDefault()
    val formatter = remember { DateTimeFormatter.ofPattern("MMM d, yyyy") }
    ModalBottomSheet(
        containerColor = Kairos2Tokens.GraphiteElevated,
        onDismissRequest = onDismiss
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Text(if (editing == null) "Schedule revision" else "Reschedule revision",
                color = Kairos2Tokens.OffWhite, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("${paper.paper.name} • ${topic.title}", color = Kairos2Tokens.MutedGray, fontSize = 13.sp)
            if (editing?.calendarEventId != null) {
                Text("This changes the revision in Kairo. The linked device event keeps its date.",
                    color = Kairos2Tokens.MutedGray, fontSize = 12.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("Tomorrow" to 1L, "+3d" to 3L, "+7d" to 7L).forEach { (label, days) ->
                    Button(
                        onClick = { onConfirm(editing, days) },
                        colors = ButtonDefaults.buttonColors(containerColor = Kairos2Tokens.Sapphire, contentColor = Kairos2Tokens.Graphite),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) { Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                }
            }
            val custom = customDays.toLongOrNull()?.takeIf { it in 1..365 }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(customDays, { customDays = it.filter(Char::isDigit).take(3) },
                    label = { Text("Custom days (1–365)") }, singleLine = true,
                    isError = customDays.isNotEmpty() && custom == null, modifier = Modifier.weight(1f))
                TextButton(enabled = custom != null, onClick = { custom?.let { onConfirm(editing, it) } }) { Text("Save date") }
            }
            if (editing != null) TextButton(onClick = { editingId = null }) { Text("Cancel reschedule") }
            revisions.sortedBy { it.scheduledAtMs }.forEach { block ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Instant.ofEpochMilli(block.scheduledAtMs).atZone(zone).format(formatter),
                        color = Kairos2Tokens.OffWhite, modifier = Modifier.weight(1f))
                    TextButton(onClick = { editingId = block.id }) { Text("Reschedule") }
                    TextButton(onClick = {
                        if (editingId == block.id) editingId = null
                        onSkip(block)
                    }) { Text("Skip") }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}
