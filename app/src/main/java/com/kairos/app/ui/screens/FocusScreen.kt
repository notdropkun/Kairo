package com.kairos.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairos.app.audio.KairosSfxEvent
import com.kairos.app.data.local.ConfidenceRating
import com.kairos.app.data.local.FocusMode
import com.kairos.app.data.local.SyllabusTopicEntity
import com.kairos.app.domain.StudyDayCalculator
import com.kairos.app.focus.FocusCoordinator
import com.kairos.app.focus.FocusPhase
import com.kairos.app.focus.StudyMethod
import com.kairos.app.ui.KairosUiState
import com.kairos.app.ui.SubjectPaperSummary
import com.kairos.app.ui.bits.GlideSelect
import com.kairos.app.ui.voice.KaiTourStop
import com.kairos.app.ui.voice.kaiTourAnchor
import com.kairos.app.ui.kairos2.FocusRotaryChronograph
import com.kairos.app.ui.kairos2.Kairos2Tokens
import com.kairos.app.ui.theme.LocalKairosColors
import java.time.LocalTime

/**
 * Spec §5 & §14: Focus V4.
 * - Compact Normal / Lecture Pill sliding selector
 * - Normal mode: Rotary 0–120m (expand 3h) + 2s horizontal Hold + Open Timer + Notch/Crest/Summit SFX + running retreat
 * - YouTube mode: ONE-TAP Launch Floating Pill ONLY (no hold, no URL/subject form)
 * - Chronograph V3 entry accessible directly from Focus
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusScreen(
    state: KairosUiState,
    coordinator: FocusCoordinator,
    contentPadding: PaddingValues,
    contextRequest: com.kairos.app.domain.StudyFocusTarget?,
    onContextApplied: () -> Unit,
    showStudyPresets: Boolean,
    onOpenPresets: () -> Unit,
    onClosePresets: () -> Unit,
    onRequestNotificationsPermission: () -> Unit,
    onSetStudyReminderTime: (LocalTime?) -> Unit,
    onPlaySfx: (KairosSfxEvent) -> Unit,
    onSetFocusMinutes: (Int) -> Unit,
    onStartNormal: (useStopwatch: Boolean, paper: SubjectPaperSummary?, topic: SyllabusTopicEntity?, minutes: Int) -> Unit,
    onStartStudyMethod: (StudyMethod, SubjectPaperSummary?, SyllabusTopicEntity?) -> Unit,
    onStartYoutube: (paper: SubjectPaperSummary?, topic: SyllabusTopicEntity?) -> Unit,
    onStartManualLecture: (paper: SubjectPaperSummary?, topic: SyllabusTopicEntity?) -> Unit,
    onSubmitReflection: (String?, String, String?, String?, ConfidenceRating?, String, Int?) -> Unit,
    onOpenHistory: () -> Unit,
    tourMode: FocusMode? = null
) {
    val colors = LocalKairosColors.current
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val focus = state.focusState

    var selectedTabMode by rememberSaveable { mutableStateOf(FocusMode.NORMAL) }
    var useOpenTimer by remember(state.preferences.normalModeStopwatch) {
        mutableStateOf(state.preferences.normalModeStopwatch)
    }
    var dialMinutes by remember(state.preferences.defaultFocusMinutes) {
        mutableIntStateOf(state.preferences.defaultFocusMinutes.coerceIn(0, 180))
    }
    var selectedPaperId by rememberSaveable { mutableStateOf(state.subjectPapers.firstOrNull()?.paper?.id) }
    var selectedTopicId by rememberSaveable { mutableStateOf<String?>(null) }
    var showChapters by remember { mutableStateOf(false) }
    var quickNoteDraft by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(state.preferences.defaultFocusMinutes) {
        dialMinutes = state.preferences.defaultFocusMinutes.coerceIn(0, 180)
    }

    val selectedPaper = state.subjectPapers.firstOrNull { it.paper.id == selectedPaperId }
    val paperTopics = selectedPaperId?.let { state.topicsByPaper[it] }.orEmpty()
    val selectedTopic = paperTopics.firstOrNull { it.id == selectedTopicId }

    val isSessionActive = focus.phase != FocusPhase.IDLE && focus.phase != FocusPhase.REFLECTION_PENDING
    LaunchedEffect(contextRequest, focus.phase) {
        val request = contextRequest ?: return@LaunchedEffect
        if (focus.phase != FocusPhase.IDLE) return@LaunchedEffect
        selectedTabMode = request.mode
        selectedPaperId = request.paperId
        selectedTopicId = request.topicId
        request.minutes?.let {
            dialMinutes = it
            useOpenTimer = false
        }
        onContextApplied()
    }
    val activeMode = if (isSessionActive) focus.mode else tourMode ?: selectedTabMode
    val scrollState = rememberScrollState()
    LaunchedEffect(showStudyPresets) {
        if (showStudyPresets) selectedTabMode = FocusMode.NORMAL
    }
    LaunchedEffect(tourMode) {
        if (tourMode != null) scrollState.scrollTo(0)
    }
    if (showStudyPresets && focus.phase == FocusPhase.IDLE) {
        StudyPresetsScreen(
            contentPadding = contentPadding,
            reminderTime = state.preferences.studyReminderTime,
            onBack = onClosePresets,
            onReminderTimeChanged = { time ->
                onSetStudyReminderTime(time)
                if (time != null) onRequestNotificationsPermission()
            },
            onStart = { method ->
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onStartStudyMethod(method, selectedPaper, selectedTopic)
                onRequestNotificationsPermission()
            }
        )
        return
    }
    val totalSessionsToday = remember(
        state.historyBundle.timeline,
        state.todayLogicalDate,
        state.preferences.studyDayCutoffHour,
        state.preferences.studyDayCutoffMinute
    ) {
        state.historyBundle.timeline.count { node ->
            StudyDayCalculator.logicalDateFor(
                node.startedAtMs,
                state.preferences.studyDayCutoffHour,
                cutoffMinute = state.preferences.studyDayCutoffMinute
            ) == state.todayLogicalDate
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxSize()
            .consumeWindowInsets(contentPadding)
            .imePadding()
            .verticalScroll(scrollState)
            .padding(
                start = 18.dp,
                end = 18.dp,
                top = contentPadding.calculateTopPadding() + 12.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp
            )
    ) {
        // Mode Switcher + Chronograph button row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(modifier = Modifier.weight(1f)) {
                GlideSelect(
                    options = listOf("Study methods", "Lecture Pill"),
                    selectedIndex = if (activeMode == FocusMode.NORMAL) 0 else 1,
                    enabled = !isSessionActive,
                    onSelect = { idx ->
                        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                        selectedTabMode = if (idx == 0) FocusMode.NORMAL else FocusMode.YOUTUBE
                    }
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .height(42.dp)
                    .kaiTourAnchor(KaiTourStop.CHRONOGRAPH)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Kairos2Tokens.GraphitePanel)
                    .border(1.dp, Kairos2Tokens.FolderOutline, RoundedCornerShape(14.dp))
                    .clickable {
                        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                        onOpenHistory()
                    }
                    .padding(horizontal = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = "Chronograph",
                    tint = Kairos2Tokens.Sapphire,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (totalSessionsToday > 0) "Log ($totalSessionsToday)" else "Log",
                    color = Kairos2Tokens.OffWhite,
                    fontFamily = Kairos2Tokens.SpaceMonoFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Compact subject/chapter pre-tag row when idle (Normal mode uses it cleanly; YouTube mode stays clutter-free per Spec §14)
        if (activeMode == FocusMode.NORMAL && state.subjectPapers.isNotEmpty() && !isSessionActive) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                FilterChip(
                    selected = selectedPaperId == null,
                    onClick = {
                        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                        selectedPaperId = null
                        selectedTopicId = null
                    },
                    label = { Text("General", fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Kairos2Tokens.Sapphire.copy(alpha = 0.2f),
                        selectedLabelColor = Kairos2Tokens.Sapphire
                    )
                )
                state.subjectPapers.forEach { summary ->
                    FilterChip(
                        selected = selectedPaperId == summary.paper.id,
                        onClick = {
                            onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                            selectedPaperId = summary.paper.id
                            selectedTopicId = null
                        },
                        label = { Text(summary.paper.name, fontSize = 12.sp, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Kairos2Tokens.Sapphire.copy(alpha = 0.2f),
                            selectedLabelColor = Kairos2Tokens.Sapphire
                        )
                    )
                }
            }
        } else if (isSessionActive) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Kairos2Tokens.GraphiteElevated)
                    .border(1.dp, Kairos2Tokens.FolderOutline, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = focus.topicTitle?.let { "${focus.subjectName} • $it" } ?: focus.subjectName,
                    color = Kairos2Tokens.OffWhite,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = StudyDayCalculator.formatMinutesCompact(state.todayStudyMinutes) + " today",
                    color = Kairos2Tokens.Sapphire,
                    fontFamily = Kairos2Tokens.SpaceMonoFamily,
                    fontSize = 11.sp
                )
            }
        }

        if (!isSessionActive && paperTopics.isNotEmpty()) {
            Box {
                val hasChapter = selectedTopic != null
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (hasChapter) Kairos2Tokens.Sapphire.copy(alpha = 0.14f)
                            else Kairos2Tokens.GraphiteElevated
                        )
                        .border(
                            1.dp,
                            if (hasChapter) Kairos2Tokens.Sapphire.copy(alpha = 0.45f)
                            else Kairos2Tokens.FolderOutline,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable {
                            onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                            showChapters = true
                        }
                        .padding(horizontal = 12.dp)
                ) {
                    Text(
                        text = selectedTopic?.let { "Chapter · ${it.title}" } ?: "Choose chapter (optional)",
                        color = if (hasChapter) Kairos2Tokens.Sapphire else Kairos2Tokens.OffWhite,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = if (hasChapter) Kairos2Tokens.Sapphire else Kairos2Tokens.MutedGray,
                        modifier = Modifier.size(16.dp)
                    )
                }
                DropdownMenu(expanded = showChapters, onDismissRequest = { showChapters = false }) {
                    DropdownMenuItem(text = { Text("Subject only") }, onClick = {
                        selectedTopicId = null
                        showChapters = false
                    })
                    paperTopics.forEach { topic ->
                        DropdownMenuItem(text = { Text(topic.title) }, onClick = {
                            selectedTopicId = topic.id
                            showChapters = false
                        })
                    }
                }
            }
        }

        if (activeMode == FocusMode.NORMAL && focus.phase == FocusPhase.IDLE && tourMode == null) {
            TextButton(
                onClick = {
                    onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                    onOpenPresets()
                },
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("Presets", color = Kairos2Tokens.Sapphire)
            }
        }

        if (focus.phase == FocusPhase.STARTER_COMPLETE) {
            StudyMethodChoice(
                title = "Five minutes done",
                description = "You can keep studying or save these five minutes and stop.",
                continueLabel = "Keep studying",
                onContinue = coordinator::resumeFocus,
                onFinish = coordinator::finishFiveMinuteStart
            )
        } else if (focus.studyMethod == StudyMethod.FOCUS_53_17 &&
            (focus.phase == FocusPhase.RESTING || focus.phase == FocusPhase.REST_OVER)
        ) {
            val resting = focus.phase == FocusPhase.RESTING
            StudyMethodChoice(
                title = if (resting) "Break time" else "Break complete",
                description = if (resting) "${StudyDayCalculator.formatDurationHms(focus.restRemainingMs)} remaining"
                else "Start another block when you're ready.",
                continueLabel = if (resting) "Skip break" else "Start next block",
                onContinue = coordinator::skipRestAndContinue,
                onFinish = coordinator::finishSessionAndOpenReflection
            )
        } else if (activeMode == FocusMode.NORMAL) {
            val isPaused = focus.phase == FocusPhase.PAUSED
            val isResting = focus.phase == FocusPhase.RESTING || focus.phase == FocusPhase.REST_OVER
            FocusRotaryChronograph(
                isSessionActive = isSessionActive,
                isPaused = isPaused,
                isResting = isResting,
                isOpenTimer = if (isSessionActive) focus.useStopwatch else useOpenTimer,
                selectedMinutes = dialMinutes,
                activeElapsedMs = focus.activeStudyMs,
                blockRemainingMs = focus.blockRemainingMs,
                targetBlockMs = if (isResting) {
                    (state.preferences.defaultRestMinutes * 60_000L).coerceAtLeast(60_000L)
                } else {
                    focus.targetBlockMs
                },
                restRemainingMs = focus.restRemainingMs,
                canAddTimePacket = focus.canAddTimePacket && !isResting,
                remainingPacketAllowanceMin = focus.remainingPacketAllowanceMin,
                onToggleOpenTimer = { next ->
                    onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                    useOpenTimer = next
                },
                onMinutesChanged = { m ->
                    dialMinutes = m
                    onSetFocusMinutes(m)
                },
                onTickNotch = {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onPlaySfx(KairosSfxEvent.ROTARY_TICK)
                },
                onHoldFocusStart = { mins, openTimer ->
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onRequestNotificationsPermission()
                    onStartNormal(openTimer, selectedPaper, selectedTopic, mins)
                },
                onPauseToggle = {
                    onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                    if (isPaused) coordinator.resumeFocus() else coordinator.pauseFocus()
                },
                onEndSession = {
                    onPlaySfx(KairosSfxEvent.FOCUS_COMPLETE)
                    coordinator.finishSessionAndOpenReflection()
                },
                onAddPacket = { min ->
                    onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                    coordinator.addTimePacket(min)
                }
            )
        } else if (activeMode == FocusMode.YOUTUBE) {
            // Spec §5 & §14: YouTube Pill tab with ONE-TAP Launch Floating Pill ONLY
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Kairos2Tokens.GraphitePanel)
                    .border(1.dp, Kairos2Tokens.FolderOutline, RoundedCornerShape(22.dp))
                    .padding(20.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Kairos2Tokens.Sapphire.copy(alpha = 0.14f))
                            .border(1.dp, Kairos2Tokens.Sapphire.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SmartDisplay,
                            contentDescription = null,
                            tint = Kairos2Tokens.Sapphire,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isSessionActive) "Lecture Pill Active" else "Lecture Pill",
                            color = Kairos2Tokens.OffWhite,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isSessionActive) {
                                focus.currentLecture?.title ?: if (focus.manualLecture) {
                                    "Manual timer · no media capture"
                                } else "Timer armed — start any lecture in YouTube."
                            } else {
                                "Opens YouTube with the compact glass pill. Timer arms until your lecture plays."
                            },
                            color = Kairos2Tokens.MutedGray,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                }

                if (!state.hasOverlayPermission || !state.hasMediaListenerPermission) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PermissionRow(
                            title = "Display over other apps",
                            granted = state.hasOverlayPermission,
                            onClick = {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                )
                            }
                        )
                        PermissionRow(
                            title = "Notification access (lecture capture)",
                            granted = state.hasMediaListenerPermission,
                            onClick = {
                                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                            }
                        )
                    }
                }

                if (!isSessionActive) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .kaiTourAnchor(KaiTourStop.YOUTUBE)
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Kairos2Tokens.Sapphire.copy(alpha = 0.28f),
                                        Kairos2Tokens.Amethyst.copy(alpha = 0.24f)
                                    )
                                )
                            )
                            .border(1.dp, Kairos2Tokens.Sapphire.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                            .clickable {
                                onRequestNotificationsPermission()
                                onPlaySfx(KairosSfxEvent.FOCUS_START)
                                onStartYoutube(selectedPaper, selectedTopic)
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Kairos2Tokens.OffWhite,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Launch Lecture Pill",
                                color = Kairos2Tokens.OffWhite,
                                fontFamily = Kairos2Tokens.SpaceMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                    }
                    TextButton(onClick = {
                        onRequestNotificationsPermission()
                        onStartManualLecture(selectedPaper, selectedTopic)
                    }) { Text("Start manual lecture") }
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val paused = focus.phase == FocusPhase.PAUSED
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(Kairos2Tokens.Sapphire.copy(alpha = 0.16f))
                                .border(1.dp, Kairos2Tokens.Sapphire.copy(alpha = 0.5f), RoundedCornerShape(15.dp))
                                .clickable {
                                    onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                                    if (paused) coordinator.resumeFocus() else coordinator.pauseFocus()
                                }
                        ) {
                            Text(
                                text = if (paused) "Resume" else "Pause",
                                color = Kairos2Tokens.Sapphire,
                                fontFamily = Kairos2Tokens.SpaceMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(Color(0x36C96279))
                                .border(1.dp, Color(0xFFC96279), RoundedCornerShape(15.dp))
                                .clickable {
                                    onPlaySfx(KairosSfxEvent.FOCUS_COMPLETE)
                                    coordinator.finishSessionAndOpenReflection()
                                }
                        ) {
                            Text(
                                text = "Finish",
                                color = Color(0xFFFFB4C2),
                                fontFamily = Kairos2Tokens.SpaceMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }

        // Quick Timestamp Stamp bar while focusing
        AnimatedVisibility(
            visible = isSessionActive,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Kairos2Tokens.GraphitePanel)
                    .border(1.dp, Kairos2Tokens.FolderOutline, RoundedCornerShape(16.dp))
                    .padding(12.dp)
            ) {
                OutlinedTextField(
                    value = quickNoteDraft,
                    onValueChange = { quickNoteDraft = it },
                    placeholder = { Text("Why revisit this?", color = Kairos2Tokens.MutedGray, fontSize = 13.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Kairos2Tokens.OffWhite,
                        unfocusedTextColor = Kairos2Tokens.OffWhite,
                        focusedBorderColor = Kairos2Tokens.Sapphire,
                        unfocusedBorderColor = Kairos2Tokens.FolderOutline
                    ),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        if (quickNoteDraft.isNotBlank()) {
                            onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                            coordinator.saveTimestampNote(quickNoteDraft)
                            quickNoteDraft = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Kairos2Tokens.Sapphire,
                        contentColor = Kairos2Tokens.Graphite
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(52.dp)
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = "Save note")
                }
            }
        }
    }

    // Post-session reflection sheet
    if (focus.phase == FocusPhase.REFLECTION_PENDING) {
        var confidence by rememberSaveable(focus.sessionId) { mutableStateOf<ConfidenceRating?>(null) }
        var refNote by rememberSaveable(focus.sessionId) { mutableStateOf("") }
        var scheduleRevision by rememberSaveable(focus.sessionId) { mutableStateOf(false) }
        var daysText by rememberSaveable(focus.sessionId) { mutableStateOf("") }
        val dueDays = daysText.toIntOrNull()?.takeIf { it in 1..365 }

        ModalBottomSheet(
            containerColor = Kairos2Tokens.GraphiteElevated,
            onDismissRequest = { coordinator.dismissReflectionWithoutSavingExtra() }
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                val savedLabel = if (focus.activeStudyMs < 60_000L) {
                    "${(focus.activeStudyMs / 1000L).coerceAtLeast(1L)}s"
                } else {
                    StudyDayCalculator.formatMinutesCompact(focus.activeStudyMs / 60_000L)
                }
                Text(
                    text = "Saved • $savedLabel",
                    color = Kairos2Tokens.OffWhite,
                    fontFamily = Kairos2Tokens.SpaceMonoFamily,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "How solid did ${focus.topicTitle ?: focus.subjectName} feel?",
                    color = Kairos2Tokens.MutedGray,
                    fontSize = 13.sp
                )
                val ratings = listOf(
                    ConfidenceRating.ROUGH to "Need more practice",
                    ConfidenceRating.OKAY to "Understood most",
                    ConfidenceRating.SOLID to "Confident"
                )
                Column {
                    ratings.forEach { (rating, label) ->
                        FilterChip(
                            selected = confidence == rating,
                            onClick = {
                                onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                                confidence = rating
                                daysText = com.kairos.app.domain.RevisionReadiness.defaultDays(rating).toString()
                            },
                            label = { Text(label) }
                        )
                    }
                }
                if (focus.topicId != null && confidence != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = scheduleRevision, onCheckedChange = {
                            haptics.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                            scheduleRevision = it
                        })
                        Text("Schedule a revision")
                    }
                    if (scheduleRevision) {
                        OutlinedTextField(daysText, { daysText = it.filter(Char::isDigit).take(3) },
                            label = { Text("Days from this study day") }, singleLine = true,
                            isError = dueDays == null, modifier = Modifier.fillMaxWidth())
                    }
                }
                OutlinedTextField(
                    value = refNote,
                    onValueChange = { refNote = it },
                    label = { Text("Quick takeaway (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(
                        onClick = { coordinator.dismissReflectionWithoutSavingExtra() },
                        modifier = Modifier.height(46.dp)
                    ) { Text("Skip", color = Kairos2Tokens.MutedGray) }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = (confidence != null || refNote.isNotBlank()) && (!scheduleRevision || dueDays != null),
                        onClick = {
                            onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                            onSubmitReflection(
                                focus.subjectPaperId,
                                focus.subjectName,
                                focus.topicId,
                                focus.topicTitle,
                                confidence,
                                refNote,
                                dueDays.takeIf { scheduleRevision }
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Kairos2Tokens.Sapphire,
                            contentColor = Kairos2Tokens.Graphite
                        ),
                        modifier = Modifier.height(46.dp)
                    ) { Text("Save Reflection", fontWeight = FontWeight.SemiBold) }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Kairos2Tokens.GraphiteElevated)
            .clickable(enabled = !granted, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(title, color = Kairos2Tokens.OffWhite, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (granted) Color(0xFF34A87F) else Kairos2Tokens.Sapphire,
            modifier = Modifier.size(18.dp)
        )
    }
}
