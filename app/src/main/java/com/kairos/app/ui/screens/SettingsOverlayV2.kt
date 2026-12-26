package com.kairos.app.ui.screens

import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.kairos.app.ui.theme.LocalKairosColors
import androidx.compose.material.icons.rounded.Person
import com.kairos.app.ui.kairos2.KairoGlassSample
import android.app.TimePickerDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.material.icons.rounded.Info
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairos.app.BuildConfig
import com.kairos.app.audio.KairosSfxEvent
import com.kairos.app.backup.BackupPreview
import com.kairos.app.data.preferences.DarkAccent
import com.kairos.app.data.preferences.KaiVoicePack
import com.kairos.app.data.preferences.LightAccent
import com.kairos.app.data.preferences.ThemeMode
import com.kairos.app.data.preferences.UserPreferences
import com.kairos.app.ui.bits.GlideSelect
import com.kairos.app.ui.kairos2.Kairos2Tokens
import com.kairos.app.ui.kairos2.rememberReducedMotion
import com.kairos.app.ui.voice.KaiVoiceEvent
import com.kairos.app.ui.voice.KairoVoiceGuide
import com.kairos.app.ui.voice.KairoVoiceLinesCatalog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private enum class SettingsPanelSection(val title: String) {
    ROOT("Settings"),
    PROFILE("Local Profile"),
    APPEARANCE("Appearance"),
    KAI("Kai & Audio"),
    STUDY("Study Preferences"),
    NOTIFICATIONS("Notifications"),
    CALENDAR("Calendars & Permissions"),
    BACKUP("Backup & Restore")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsOverlayV2(
    preferences: UserPreferences,
    gearBounds: Rect? = null,
    hasCalendarPermission: Boolean,
    backupPreview: BackupPreview?,
    backupInFlight: Boolean,
    onDismiss: () -> Unit,
    onPlaySfx: (KairosSfxEvent) -> Unit,
    onReplayTour: () -> Unit = {},
    onPickProfilePhoto: () -> Unit,
    onSaveProfileDetails: (name: String, bio: String, photoPath: String) -> Unit,
    onThemeMode: (ThemeMode) -> Unit,
    onDarkAccent: (DarkAccent) -> Unit,
    onLightAccent: (LightAccent) -> Unit,
    onCutoffTime: (hour: Int, minute: Int) -> Unit,
    onFocusCycle: (Int, Int) -> Unit,
    onNormalStopwatch: (Boolean) -> Unit,
    onWaitPromptMinutes: (Int) -> Unit,
    onGoals: (Int, Int) -> Unit,
    onSfxEnabled: (Boolean) -> Unit,
    onHapticsEnabled: (Boolean) -> Unit,
    onVoiceEnabled: (Boolean) -> Unit,
    onKaiVoicePack: (KaiVoicePack) -> Unit,
    onKaiReactionsEnabled: (Boolean) -> Unit,
    onKaiAutoAppearEnabled: (Boolean) -> Unit,
    onSubtitlesEnabled: (Boolean) -> Unit,
    onShowContinueStudyingHome: (Boolean) -> Unit = {},
    onExamRemindersEnabled: (Boolean) -> Unit,
    onRevisionRemindersEnabled: (Boolean) -> Unit,
    onInactivityReminderEnabled: (Boolean) -> Unit,
    onCalendarPreferences: (defaultPriority: Int, twoWaySync: Boolean) -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onTriggerCreateBackup: () -> Unit,
    onTriggerRestoreBackup: () -> Unit,
    onConfirmRestoreBackup: () -> Unit,
    onCancelRestorePreview: () -> Unit
) {
    val context = LocalContext.current
    val reducedMotion = rememberReducedMotion()
    val scope = rememberCoroutineScope()

    var activeSection by remember { mutableStateOf(SettingsPanelSection.ROOT) }
    var visible by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val voiceTester = remember(context) { KairoVoiceGuide(context) }
    DisposableEffect(voiceTester) { onDispose { voiceTester.shutdown() } }
    val haptics = LocalHapticFeedback.current
    var pendingHapticsEnable by remember { mutableStateOf(false) }
    LaunchedEffect(preferences.hapticsEnabled) {
        if (preferences.hapticsEnabled && pendingHapticsEnable) {
            pendingHapticsEnable = false
            haptics.performHapticFeedback(HapticFeedbackType.ToggleOn)
        }
    }
    val colors = LocalKairosColors.current
    val motionMillis = if (reducedMotion) 0 else 390
    val progress = animateFloatAsState(
        if (visible) 1f else 0f, tween(motionMillis, easing = CubicBezierEasing(.22f, 1f, .36f, 1f)),
        label = "Settings Lens Bloom"
    )
    LaunchedEffect(Unit) {
        visible = true
        if (!reducedMotion) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    fun dismissSmoothly() {
        if (closing) return
        closing = true
        onPlaySfx(KairosSfxEvent.SETTINGS_CLOSE)
        scope.launch {
            visible = false
            delay(motionMillis.toLong())
            onDismiss()
        }
    }
    BackHandler {
        if (activeSection != SettingsPanelSection.ROOT) activeSection = SettingsPanelSection.ROOT
        else dismissSmoothly()
    }

    val lensShape = remember(reducedMotion, gearBounds) {
        object : Shape {
            override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
                if (reducedMotion) return Outline.Rectangle(Rect(Offset.Zero, size))
                val fraction = progress.value
                val rootOrigin = origin
                val start = gearBounds?.translate(-rootOrigin) ?: Rect(size.width - 72f, 24f, size.width - 24f, 72f)
                val rect = Rect(
                    start.left * (1 - fraction), start.top * (1 - fraction),
                    start.right + (size.width - start.right) * fraction,
                    start.bottom + (size.height - start.bottom) * fraction
                )
                return Outline.Rounded(RoundRect(rect, CornerRadius(start.width * .5f * (1 - fraction))))
            }
        }
    }
    val showGlassSample by remember(reducedMotion) {
        androidx.compose.runtime.derivedStateOf { !reducedMotion && progress.value in .001f..0.97f }
    }
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }
        .graphicsLayer { shape = lensShape; clip = true }
        .drawWithCache {
            val rim = Stroke(1.dp.toPx())
            onDrawWithContent {
                drawContent()
                val alpha = (1f - progress.value) * .6f
                if (alpha > 0f) drawRoundRect(colors.accent.copy(alpha = alpha),
                    cornerRadius = CornerRadius(24.dp.toPx()), style = rim)
            }
        }
    ) {
        if (showGlassSample) {
            KairoGlassSample(Modifier.fillMaxSize())
        }
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (reducedMotion) 1f else .38f + progress.value * .62f }
            .background(colors.background))
        Column(Modifier.fillMaxSize().graphicsLayer { alpha = ((progress.value - .42f) / .58f).coerceIn(0f, 1f) }
            .statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 23.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (activeSection != SettingsPanelSection.ROOT) {
                    IconButton(onClick = { activeSection = SettingsPanelSection.ROOT }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = colors.textPrimary)
                    }
                }
                Text(activeSection.title, color = colors.textPrimary, fontSize = 26.sp,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = ::dismissSmoothly) {
                    Icon(Icons.Rounded.Close, "Close Settings", tint = colors.textPrimary)
                }
            }
            val indexScroll = rememberScrollState()
            val detailScroll = rememberScrollState()
            Column(Modifier.fillMaxWidth().verticalScroll(if (activeSection == SettingsPanelSection.ROOT) indexScroll else detailScroll)) {
                AnimatedContent(
                    targetState = activeSection,
                    transitionSpec = { fadeIn(tween(if (reducedMotion) 0 else 190)) togetherWith fadeOut(tween(if (reducedMotion) 0 else 140)) },
                    label = "settingsSubpanel"
                ) { section ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        when (section) {
                            SettingsPanelSection.ROOT -> {
                                SettingsCategoryRow(
                                    preferences.studentName.ifBlank { "Your profile" }, "Local profile",
                                    Icons.Rounded.Person,
                                ) { activeSection = SettingsPanelSection.PROFILE }
                                val groups = listOf(
                                    "Personalize" to listOf(
                                        Triple(SettingsPanelSection.APPEARANCE, "Theme & accent", Icons.Rounded.Palette),
                                        Triple(SettingsPanelSection.KAI, "Voice, sound & reactions", Icons.Rounded.SmartToy)
                                    ),
                                    "Study & planning" to listOf(
                                        Triple(SettingsPanelSection.STUDY, "Timers, goals & reset", Icons.Rounded.Timer),
                                        Triple(SettingsPanelSection.NOTIFICATIONS, "Exam & study reminders", Icons.Rounded.Notifications),
                                        Triple(SettingsPanelSection.CALENDAR, "Sync & access", Icons.Rounded.CalendarMonth)
                                    ),
                                    "Data" to listOf(
                                        Triple(SettingsPanelSection.BACKUP, "Save or restore your data", Icons.Rounded.Backup)
                                    )
                                )
                                groups.forEach { (heading, items) ->
                                    Text(heading, color = colors.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(top = 10.dp))
                                    Column {
                                        items.forEach { (section, subtitle, icon) ->
                                            SettingsCategoryRow(section.title, subtitle, icon) {
                                                onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                                                activeSection = section
                                            }
                                        }
                                    }
                                }
                                SettingsCategoryRow(
                                    "Check for updates",
                                    "Version ${BuildConfig.VERSION_NAME}",
                                    Icons.Rounded.Info,
                                ) {
                                    onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                                    val releasePage = Uri.parse("https://github.com/notdropkun/Kairo/releases/latest")
                                    val browserIntent = Intent(Intent.ACTION_VIEW, releasePage)
                                        .addCategory(Intent.CATEGORY_BROWSABLE)
                                    try {
                                        context.startActivity(browserIntent)
                                    } catch (_: ActivityNotFoundException) {
                                        Toast.makeText(context, "No browser available", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }

                            SettingsPanelSection.PROFILE -> {
                                var nameDraft by remember(preferences.studentName) { mutableStateOf(preferences.studentName) }
                                var bioDraft by remember(preferences.profileBio) { mutableStateOf(preferences.profileBio) }
                                OutlinedTextField(
                                    value = nameDraft,
                                    onValueChange = { nameDraft = it },
                                    label = { Text("Display Name") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = bioDraft,
                                    onValueChange = { bioDraft = it },
                                    label = { Text("Bio / Goal Tagline") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedButton(
                                    onClick = {
                                        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                                        onPickProfilePhoto()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(46.dp)
                                ) { Text("Choose Portrait Photo") }
                                Button(
                                    onClick = {
                                        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                                        onSaveProfileDetails(nameDraft, bioDraft, preferences.profilePhotoPath)
                                        activeSection = SettingsPanelSection.ROOT
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Kairos2Tokens.Sapphire, contentColor = Kairos2Tokens.Graphite),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(46.dp)
                                ) { Text("Save Profile", fontWeight = FontWeight.Bold) }
                            }

                            SettingsPanelSection.APPEARANCE -> {
                                Text("Theme Mode", color = Kairos2Tokens.MutedGray, fontSize = 12.sp)
                                GlideSelect(
                                    options = listOf("Dark Graphite", "Light"),
                                    selectedIndex = if (preferences.themeMode == ThemeMode.DARK) 0 else 1,
                                    onSelect = {
                                        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                                        onThemeMode(if (it == 0) ThemeMode.DARK else ThemeMode.LIGHT)
                                    }
                                )
                                Text("Accent", color = Kairos2Tokens.MutedGray, fontSize = 12.sp)
                                if (preferences.themeMode == ThemeMode.DARK) {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        DarkAccent.entries.forEach { acc ->
                                            FilterChip(
                                                selected = preferences.darkAccent == acc,
                                                onClick = {
                                                    onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                                                    onDarkAccent(acc)
                                                },
                                                label = { Text(if (acc == DarkAccent.MERCURY) "Liquid Mercury" else acc.name.lowercase().replaceFirstChar { it.uppercase() }) }
                                            )
                                        }
                                    }
                                } else {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        LightAccent.entries.forEach { acc ->
                                            FilterChip(
                                                selected = preferences.lightAccent == acc,
                                                onClick = {
                                                    onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                                                    onLightAccent(acc)
                                                },
                                                label = { Text(acc.name.replace('_', ' ')) }
                                            )
                                        }
                                    }
                                }
                            }

                            SettingsPanelSection.KAI -> {
                                Text("Voice Pack", color = Kairos2Tokens.MutedGray, fontSize = 12.sp)
                                GlideSelect(
                                    options = listOf("Calm", "Chill"),
                                    selectedIndex = if (preferences.kaiVoicePack == KaiVoicePack.CALM) 0 else 1,
                                    onSelect = {
                                        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                                        onKaiVoicePack(if (it == 0) KaiVoicePack.CALM else KaiVoicePack.CHILL)
                                    }
                                )
                                SettingsToggleRow("Kai Voice", preferences.voiceEnabled, onVoiceEnabled)
                                SettingsToggleRow("Sound Effects (SFX)", preferences.sfxEnabled, onSfxEnabled)
                                SettingsToggleRow("Haptic feedback", preferences.hapticsEnabled) { enabled ->
                                    pendingHapticsEnable = enabled
                                    onHapticsEnabled(enabled)
                                }
                                SettingsToggleRow("Tap Reactions", preferences.kaiReactionsEnabled, onKaiReactionsEnabled)
                                SettingsToggleRow("Auto-Appear on Home", preferences.kaiAutoAppearEnabled, onKaiAutoAppearEnabled)
                                SettingsToggleRow("Show Voice Subtitles", preferences.subtitlesEnabled, onSubtitlesEnabled)
                                OutlinedButton(
                                    onClick = {
                                        voiceTester.speakLine(
                                            KairoVoiceLinesCatalog.clipForEvent(
                                                KaiVoiceEvent.HOME_READY,
                                                preferences.kaiVoicePack
                                            )
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(46.dp)
                                ) { Text("Preview Kai Voice (${preferences.kaiVoicePack.label})") }
                                OutlinedButton(
                                    onClick = {
                                        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                                        onReplayTour()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(46.dp)
                                ) { Text("Replay Guided Tour") }
                            }

                            SettingsPanelSection.STUDY -> {
                                // Standard Android TimePickerDialog for Study-Day Cutoff (default 04:00, NO elaborate analog clock)
                                val cutoffLabel = "%02d:%02d".format(
                                    Locale.US,
                                    preferences.studyDayCutoffHour,
                                    preferences.studyDayCutoffMinute
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Kairos2Tokens.GraphiteElevated)
                                        .clickable {
                                            onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                                            TimePickerDialog(
                                                context,
                                                { _, hourOfDay, minute ->
                                                    onCutoffTime(hourOfDay, minute)
                                                },
                                                preferences.studyDayCutoffHour,
                                                preferences.studyDayCutoffMinute,
                                                true
                                            ).show()
                                        }
                                        .padding(14.dp)
                                ) {
                                    Column {
                                        Text("Study-Day Reset Time", color = Kairos2Tokens.OffWhite, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                        Text("Default 04:00 • Sessions before reset count toward prior day", color = Kairos2Tokens.MutedGray, fontSize = 11.sp)
                                    }
                                    Text(
                                        text = cutoffLabel,
                                        color = Kairos2Tokens.Sapphire,
                                        fontFamily = Kairos2Tokens.SpaceMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp
                                    )
                                }

                                Text("Default Focus Cycle (${preferences.defaultFocusMinutes}m / ${preferences.defaultRestMinutes}m)", color = Kairos2Tokens.MutedGray, fontSize = 12.sp)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(25, 45, 60, 90).forEach { mins ->
                                        FilterChip(
                                            selected = preferences.defaultFocusMinutes == mins,
                                            onClick = { onFocusCycle(mins, preferences.defaultRestMinutes) },
                                            label = { Text("${mins}m") }
                                        )
                                    }
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(5, 10, 15).forEach { rest ->
                                        FilterChip(
                                            selected = preferences.defaultRestMinutes == rest,
                                            onClick = { onFocusCycle(preferences.defaultFocusMinutes, rest) },
                                            label = { Text("${rest}m rest") }
                                        )
                                    }
                                }
                                SettingsToggleRow("Default Open Stopwatch Mode", preferences.normalModeStopwatch, onNormalStopwatch)
                                SettingsToggleRow("Continue Studying Card on Home", preferences.showContinueStudyingHome, onShowContinueStudyingHome)
                                Text("YouTube Pause Check-in (${preferences.waitPromptMinutes}m)", color = Kairos2Tokens.MutedGray, fontSize = 12.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(3, 5, 10, 15).forEach { w ->
                                        FilterChip(
                                            selected = preferences.waitPromptMinutes == w,
                                            onClick = { onWaitPromptMinutes(w) },
                                            label = { Text("${w}m") }
                                        )
                                    }
                                }
                                Text("Daily / Weekly Goal (${preferences.dailyGoalMinutes}m / ${preferences.weeklyGoalMinutes}m)", color = Kairos2Tokens.MutedGray, fontSize = 12.sp)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(120, 240, 360, 480).forEach { d ->
                                        FilterChip(
                                            selected = preferences.dailyGoalMinutes == d,
                                            onClick = { onGoals(d, (d * 7).coerceAtMost(5040)) },
                                            label = { Text("${d / 60}h/day") }
                                        )
                                    }
                                }
                            }

                            SettingsPanelSection.NOTIFICATIONS -> {
                                SettingsToggleRow("Exam Countdown Reminders", preferences.examRemindersEnabled, onExamRemindersEnabled)
                                SettingsToggleRow("Revision Reminders", preferences.revisionRemindersEnabled, onRevisionRemindersEnabled)
                                SettingsToggleRow("Gentle 2-Day Inactivity Check-in", preferences.inactivityReminderEnabled, onInactivityReminderEnabled)
                                Text(
                                    text = "Calm local notifications only — never punitive, never resets focus progress, and adapts quietly.",
                                    color = Kairos2Tokens.MutedGray,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp
                                )
                            }

                            SettingsPanelSection.CALENDAR -> {
                                Text("Default Event Priority", color = Kairos2Tokens.MutedGray, fontSize = 12.sp)
                                GlideSelect(
                                    options = listOf("Normal", "Important", "High"),
                                    selectedIndex = (preferences.calendarPriorityDefault - 1).coerceIn(0, 2),
                                    onSelect = { idx ->
                                        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                                        onCalendarPreferences(idx + 1, preferences.calendarTwoWaySyncEnabled)
                                    }
                                )
                                SettingsToggleRow(
                                    title = "Two-Way Phone/Google Calendar Sync",
                                    checked = preferences.calendarTwoWaySyncEnabled,
                                    onCheckedChange = { enabled ->
                                        onCalendarPreferences(preferences.calendarPriorityDefault, enabled)
                                    }
                                )
                                if (!hasCalendarPermission) {
                                    OutlinedButton(
                                        onClick = onRequestCalendarPermission,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().height(46.dp)
                                    ) { Text("Grant Calendar Permission") }
                                }
                            }

                            SettingsPanelSection.BACKUP -> {
                                Text(
                                    text = "Creates an encrypted/checksummed archive of every exam, tick, session, practice log, mock, imported file, thumbnail, and preference. Supports Local Storage and Google Drive via Android's document picker.",
                                    color = Kairos2Tokens.MutedGray,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp
                                )
                                Button(
                                    enabled = !backupInFlight,
                                    onClick = {
                                        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                                        onTriggerCreateBackup()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Kairos2Tokens.Sapphire, contentColor = Kairos2Tokens.Graphite),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Text(if (backupInFlight) "Working…" else "Create Backup (.kairos)", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    enabled = !backupInFlight,
                                    onClick = {
                                        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                                        onTriggerRestoreBackup()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Text("Restore Backup (.kairos)", color = Kairos2Tokens.Amethyst, fontWeight = FontWeight.Bold)
                                }
                                Text(
                                    text = "Note: Android OS permissions (Overlay, Notifications, Calendar) and home-screen widgets are OS-managed and must be re-granted/pinned manually after uninstalling.",
                                    color = Kairos2Tokens.MutedGray.copy(alpha = 0.85f),
                                    fontSize = 10.sp,
                                    lineHeight = 15.sp
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    // Restore Preview Confirmation Dialog
    backupPreview?.let { preview ->
        val counts = preview.counts
        AlertDialog(
            containerColor = Kairos2Tokens.GraphiteElevated,
            onDismissRequest = onCancelRestorePreview,
            title = { Text("Restore Kairos Backup?", color = Kairos2Tokens.OffWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Archive v${preview.formatVersion} • App ${preview.appVersionName}",
                        color = Kairos2Tokens.Sapphire,
                        fontFamily = Kairos2Tokens.SpaceMonoFamily,
                        fontSize = 11.sp
                    )
                    Text(
                        text = "${counts["exam_groups"] ?: 0} exams • ${counts["subject_papers"] ?: 0} papers • ${counts["syllabus_topics"] ?: 0} chapters\n" +
                            "${counts["focus_sessions"] ?: 0} sessions • ${counts["question_practice_logs"] ?: 0} practice logs • ${counts["mock_test_attempts"] ?: 0} mocks\n" +
                            "${counts["local_resources"] ?: 0} local resources • ${preview.attachmentCount} attachment(s)",
                        color = Kairos2Tokens.OffWhite,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                    Text(
                        text = "Existing app data will be replaced atomically (with automatic rollback on failure).",
                        color = Kairos2Tokens.MutedGray,
                        fontSize = 11.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !backupInFlight,
                    onClick = onConfirmRestoreBackup,
                    colors = ButtonDefaults.buttonColors(containerColor = Kairos2Tokens.Sapphire, contentColor = Kairos2Tokens.Graphite)
                ) { Text("Restore Now", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = onCancelRestorePreview) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SettingsCategoryRow(label: String, detail: String, icon: ImageVector, onClick: () -> Unit) {
    val colors = LocalKairosColors.current
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Icon(icon, null, tint = colors.accent, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(detail, color = colors.textSecondary, fontSize = 11.sp)
        }
        Text("\u203A", color = colors.textSecondary, fontSize = 20.sp)
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.textSecondary.copy(alpha = .15f)))
}

@Composable
private fun SettingsToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val feedback = LocalHapticFeedback.current
    val change: (Boolean) -> Unit = { next ->
        if (next != checked) {
            feedback.performHapticFeedback(if (next) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
            onCheckedChange(next)
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Kairos2Tokens.GraphiteElevated)
            .clickable { change(!checked) }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(title, color = Kairos2Tokens.OffWhite, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = change)
    }
}
