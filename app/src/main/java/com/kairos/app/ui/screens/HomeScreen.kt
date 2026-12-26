package com.kairos.app.ui.screens

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairos.app.audio.KairosSfxEvent
import com.kairos.app.domain.StudyPlanEngine
import com.kairos.app.focus.FocusPhase
import com.kairos.app.ui.KairosUiState
import com.kairos.app.ui.kairos2.DailyAsciiArtCanvas
import com.kairos.app.ui.kairos2.DailyAsciiPreset
import com.kairos.app.ui.kairos2.KaiExpression
import com.kairos.app.ui.kairos2.KaiMechanicalCompanion
import com.kairos.app.ui.kairos2.Kairos2Tokens
import com.kairos.app.ui.kairos2.rememberReducedMotion
import com.kairos.app.ui.voice.KaiTourStop
import com.kairos.app.ui.voice.kaiTourAnchor
import com.kairos.app.ui.voice.kaiTourLanding
import com.kairos.app.ui.voice.KaiVoiceEvent
import com.kairos.app.ui.voice.KairoVoiceGuide
import com.kairos.app.ui.voice.KairoVoiceLinesCatalog
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

@Composable
fun HomeScreen(
    state: KairosUiState,
    contentPadding: PaddingValues,
    onPlaySfx: (KairosSfxEvent) -> Unit,
    onCacheDailyAscii: (dateIso: String, presetName: String) -> Unit,
    onOpenExamsTab: () -> Unit,
    onOpenStudyPlan: (LocalDate) -> Unit,
    onResumeStudy: (com.kairos.app.domain.StudyFocusTarget) -> Unit,
    onDismissContinueStudying: () -> Unit = {},
    onNotify: (String) -> Unit,
    artActive: Boolean = true,
    tourActive: Boolean = false,
    tourHomeStop: Boolean = false
) {
    val context = LocalContext.current
    val reducedMotion = rememberReducedMotion()
    val zone = ZoneId.systemDefault()
    val todayDate by produceState(LocalDate.now(zone), zone) {
        while (isActive) {
            value = LocalDate.now(zone)
            val nextDay = value.plusDays(1).atStartOfDay(zone).toInstant()
            delay(Duration.between(Instant.now(), nextDay).toMillis().coerceIn(1L, 60_000L))
        }
    }
    val todayIso = todayDate.toString()

    // Daily deterministic ASCII preset cached to preferences
    val todayPreset = remember(todayIso, state.preferences.dailyAsciiCachedDateIso, state.preferences.dailyAsciiCachedPreset) {
        if (state.preferences.dailyAsciiCachedDateIso == todayIso &&
            state.preferences.dailyAsciiCachedPreset.isNotBlank()
        ) {
            runCatching { DailyAsciiPreset.valueOf(state.preferences.dailyAsciiCachedPreset) }
                .getOrElse { DailyAsciiPreset.forDate(todayDate) }
        } else {
            DailyAsciiPreset.forDate(todayDate)
        }
    }

    LaunchedEffect(todayIso, todayPreset) {
        if (state.preferences.dailyAsciiCachedDateIso != todayIso ||
            state.preferences.dailyAsciiCachedPreset != todayPreset.name
        ) {
            onCacheDailyAscii(todayIso, todayPreset.name)
        }
    }

    val cursorAlpha = if (reducedMotion) remember { mutableStateOf(0.75f) } else {
        rememberInfiniteTransition(label = "homeCursor").animateFloat(
            initialValue = 1f, targetValue = 1f,
            animationSpec = infiniteRepeatable(keyframes {
                durationMillis = 3700
                1f at 2450
                0.12f at 2670
                0.12f at 3470
            }, RepeatMode.Restart),
            label = "cursorBlink"
        )
    }

    val voiceGuide = remember(context) { KairoVoiceGuide(context) }
    val isSpeaking by voiceGuide.isSpeaking.collectAsState()
    val speakingAmplitude by voiceGuide.speakingAmplitude.collectAsState()
    var reactionMessage by remember { mutableStateOf<String?>(null) }
    var reactionExpression by remember { mutableStateOf(KaiExpression.NEUTRAL) }
    var lastTapElapsedMs by remember { mutableLongStateOf(0L) }
    var captionId by remember { mutableIntStateOf(0) }

    fun narrate(line: com.kairos.app.ui.voice.KairoVoiceLine) {
        if (!state.preferences.voiceEnabled) return
        val id = ++captionId
        reactionMessage = line.script.takeIf { state.preferences.subtitlesEnabled }
        voiceGuide.playBundledLine(line) { if (captionId == id) reactionMessage = null }
    }

    DisposableEffect(voiceGuide) {
        onDispose { voiceGuide.shutdown() }
    }

    val homeScroll = rememberScrollState()
    LaunchedEffect(tourHomeStop) {
        if (tourHomeStop) homeScroll.scrollTo(0)
    }
    LaunchedEffect(tourActive) {
        if (tourActive) {
            voiceGuide.stop()
            reactionMessage = null
        }
    }

    var autoGreeted by rememberSaveable { mutableStateOf(tourActive) }
    LaunchedEffect(
        state.preferences.hasCompletedTour,
        state.preferences.kaiAutoAppearEnabled,
        state.preferences.voiceEnabled,
        state.focusState.phase
    ) {
        if (!autoGreeted &&
            state.preferences.hasCompletedTour &&
            state.preferences.kaiAutoAppearEnabled &&
            state.focusState.phase == FocusPhase.IDLE
        ) {
            autoGreeted = true
            val hour = java.time.LocalTime.now(zone).hour
            val opener = when {
                hour < 5 -> com.kairos.app.ui.voice.KairoVoiceLinesCatalog.situationalLine(
                    com.kairos.app.ui.voice.KaiSituationalEvent.LATE_NIGHT,
                    state.preferences.kaiVoicePack
                )
                hour in 5..10 -> com.kairos.app.ui.voice.KairoVoiceLinesCatalog.situationalLine(
                    com.kairos.app.ui.voice.KaiSituationalEvent.MORNING_FRESH,
                    state.preferences.kaiVoicePack
                )
                else -> KairoVoiceLinesCatalog.clipForEvent(
                    KaiVoiceEvent.HOME_READY,
                    state.preferences.kaiVoicePack
                )
            }
            reactionExpression = opener.expression
            narrate(opener)
        }
    }

    LaunchedEffect(reactionExpression) {
        if (reactionExpression != KaiExpression.NEUTRAL) {
            delay(2100L)
            reactionExpression = KaiExpression.NEUTRAL
        }
    }

    val locale = Locale.getDefault()
    val fullDate = remember(locale) { DateTimeFormatter.ofPattern("d MMMM uuuu", locale) }
    val shortDate = remember(locale) { DateTimeFormatter.ofPattern("EEE, d MMM", locale) }
    val upcomingExam = remember(state.subjectPapers, state.examGroups, todayDate, zone) {
        val activeGroups = state.examGroups.filter { it.archivedAtMs == null }.map { it.id }.toSet()
        state.subjectPapers.asSequence()
            .map { it.paper }
            .filter { !it.isDeleted && it.examDateTimeMs > 0L && it.examGroupId in activeGroups }
            .filter { Instant.ofEpochMilli(it.examDateTimeMs).atZone(zone).toLocalDate() >= todayDate }
            .minWithOrNull(compareBy({ it.examDateTimeMs }, { it.id }))
    }
    val examDate = upcomingExam?.let { Instant.ofEpochMilli(it.examDateTimeMs).atZone(zone).toLocalDate() }
    val targetDaysInt = examDate?.let { ChronoUnit.DAYS.between(todayDate, it).toInt() } ?: 0
    val animatedDays by animateIntAsState(
        targetValue = targetDaysInt,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 420),
        label = "countdownDays"
    )
    val dates = remember(todayDate) { List(5) { todayDate.plusDays(it.toLong()) } }
    var selectedDateIso by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedDate = dates.firstOrNull { it.toString() == selectedDateIso } ?: todayDate
    val nextTask = remember(selectedDate, state.studyPlanTasks) {
        StudyPlanEngine.buildOverview(selectedDate, state.studyPlanTasks).todayTasks.firstOrNull { !it.isCompleted }
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)
    ) {
        val topSpace = contentPadding.calculateTopPadding() + 8.dp
        val bottomSpace = contentPadding.calculateBottomPadding() + 4.dp
        val viewportHeight = (maxHeight - topSpace - bottomSpace).coerceAtLeast(0.dp)
        val rigSize = minOf(156.dp, maxWidth * 0.44f)
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(homeScroll)
                .padding(top = topSpace, bottom = bottomSpace).heightIn(min = viewportHeight),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().kaiTourAnchor(KaiTourStop.HOME), verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Ready when",
                            color = Kairos2Tokens.OffWhite,
                            fontSize = 31.sp,
                            fontWeight = FontWeight.Light,
                            letterSpacing = (-0.8).sp,
                            lineHeight = 36.sp
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "you are.",
                                color = Kairos2Tokens.OffWhite,
                                fontSize = 31.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.8).sp,
                                lineHeight = 36.sp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .width(10.dp)
                                    .height(26.dp)
                                    .graphicsLayer { alpha = cursorAlpha.value }
                                    .background(Kairos2Tokens.Sapphire, RoundedCornerShape(2.dp))
                            )
                        }
                    }
                    Box(Modifier.size(rigSize).kaiTourLanding()) {
                        if (!tourActive) {
                            val gazeBiasX = (dates.indexOf(selectedDate) - 2) * 0.16f
                            KaiMechanicalCompanion(
                                size = rigSize,
                                expression = reactionExpression,
                                assembledParts = 4,
                                awakeningActive = false,
                                isSpeaking = isSpeaking,
                                speakingAmplitude = speakingAmplitude,
                                gazeBiasX = gazeBiasX,
                                gazeBiasY = 0.08f,
                                reducedMotion = reducedMotion,
                                onTapReaction = { reaction ->
                                    val now = SystemClock.elapsedRealtime()
                                    if (now - lastTapElapsedMs < 350L) return@KaiMechanicalCompanion
                                    lastTapElapsedMs = now
                                    onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                                    if (state.preferences.kaiReactionsEnabled) {
                                        val reactionClip = KairoVoiceLinesCatalog.nextReactionLine(reaction)
                                        reactionExpression = reactionClip.expression
                                        narrate(reactionClip)
                                    }
                                }
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = isSpeaking && reactionMessage != null && state.preferences.subtitlesEnabled,
                    enter = fadeIn(tween(200)),
                    exit = fadeOut(tween(200))
                ) {
                    Text(
                        text = reactionMessage.orEmpty(),
                        color = Kairos2Tokens.MutedGray,
                        fontFamily = Kairos2Tokens.SpaceMonoFamily,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp, start = 12.dp, end = 12.dp)
                    )
                }

                HomeHairline()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) {
                        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                        onOpenExamsTab()
                    }.padding(vertical = 12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("EXAM", color = Kairos2Tokens.MutedGray, fontFamily = Kairos2Tokens.SpaceMonoFamily, fontSize = 11.sp)
                        Text(upcomingExam?.name ?: "No upcoming exam", color = Kairos2Tokens.OffWhite,
                            fontSize = 25.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(examDate?.format(fullDate) ?: "View exams", color = Kairos2Tokens.MutedGray, fontSize = 14.sp)
                    }
                    if (examDate != null) {
                        Spacer(Modifier.width(10.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(animatedDays.toString().padStart(2, '0'), color = Kairos2Tokens.Sapphire,
                                fontWeight = FontWeight.Bold, fontSize = 46.sp, lineHeight = 52.sp)
                            Text("DAYS LEFT", color = Kairos2Tokens.Sapphire, fontFamily = Kairos2Tokens.SpaceMonoFamily, fontSize = 10.sp)
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth().selectableGroup().padding(vertical = 14.dp)) {
                    dates.forEach { date ->
                        val selected = date == selectedDate
                        val tint = if (selected) Kairos2Tokens.Sapphire else Kairos2Tokens.TitaniumLight
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f).selectable(selected, role = Role.Tab) {
                                onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                                selectedDateIso = date.toString()
                            }.semantics { contentDescription = date.format(fullDate) }.padding(vertical = 5.dp)
                        ) {
                            val label = if (date == todayDate) "TODAY" else date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).uppercase(locale)
                            Text(label, color = if (selected) tint else Kairos2Tokens.MutedGray,
                                fontFamily = Kairos2Tokens.SpaceMonoFamily, fontSize = 10.sp, maxLines = 1)
                            Text(date.dayOfMonth.toString().padStart(2, '0'), color = tint,
                                fontFamily = Kairos2Tokens.SpaceMonoFamily, fontSize = 22.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                            if (selected) Box(Modifier.size(18.dp, 2.dp).background(tint, RoundedCornerShape(2.dp)))
                            else Spacer(Modifier.height(2.dp))
                        }
                    }
                }
                HomeHairline()
                val planShape = RoundedCornerShape(20.dp)
                Row(
                    modifier = Modifier.padding(top = 20.dp).fillMaxWidth().clip(planShape)
                        .background(Kairos2Tokens.GraphiteElevated).border(1.dp, Kairos2Tokens.Hairline, planShape)
                        .clickable(role = Role.Button) {
                            onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                            onOpenStudyPlan(selectedDate)
                        }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(Modifier.size(44.dp).background(Kairos2Tokens.Sapphire.copy(alpha = .13f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Outlined.MenuBook, null, tint = Kairos2Tokens.Sapphire)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (selectedDate == todayDate) "Today’s study plan" else "Study plan · ${selectedDate.format(shortDate)}",
                            color = Kairos2Tokens.OffWhite, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(nextTask?.let { "${it.title} · ${it.estimatedMinutes} min" } ?: "View planned tasks",
                            color = Kairos2Tokens.MutedGray, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = Kairos2Tokens.Sapphire, modifier = Modifier.size(20.dp))
                }
            }
            AnimatedVisibility(
                visible = state.preferences.showContinueStudyingHome,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(180))
            ) {
                com.kairos.app.ui.components.StudyContinuityPanel(
                    state = state,
                    onResume = onResumeStudy,
                    onNotify = onNotify,
                    onDismiss = {
                        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                        onDismissContinueStudying()
                    }
                )
            }
            DailyAsciiArtCanvas(
                preset = todayPreset,
                reducedMotion = reducedMotion || !artActive,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .height((viewportHeight * 0.33f).coerceIn(185.dp, 285.dp))
            )
        }
    }
}

@Composable
private fun HomeHairline() {
    Spacer(Modifier.fillMaxWidth().height(1.dp).background(Kairos2Tokens.Hairline))
}
