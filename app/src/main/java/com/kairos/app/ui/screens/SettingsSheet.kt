package com.kairos.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mood
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairos.app.data.preferences.DarkAccent
import com.kairos.app.data.preferences.KairoMood
import com.kairos.app.data.preferences.LightAccent
import com.kairos.app.data.preferences.ThemeMode
import com.kairos.app.data.preferences.UserPreferences
import com.kairos.app.domain.StudyDayCalculator
import com.kairos.app.ui.bits.GlideSelect
import com.kairos.app.ui.theme.LocalKairosColors
import com.kairos.app.ui.voice.KairoVoiceGuide
import com.kairos.app.ui.voice.KairoVoiceLinesCatalog

/**
 * Clean, iOS inset-grouped Settings sheet using a fixed-viewport overlay + LazyColumn
 * so scrolling down and expanding accordions is completely glitch-free with zero nested-scroll jumps.
 */
@Composable
fun SettingsSheet(
    preferences: UserPreferences,
    onDismiss: () -> Unit,
    onThemeMode: (ThemeMode) -> Unit,
    onDarkAccent: (DarkAccent) -> Unit,
    onLightAccent: (LightAccent) -> Unit,
    onCutoffHour: (Int) -> Unit,
    onFocusCycle: (Int, Int) -> Unit,
    onNormalStopwatch: (Boolean) -> Unit,
    onWaitPromptMinutes: (Int) -> Unit,
    onGoals: (Int, Int) -> Unit,
    onVoiceEnabled: (Boolean) -> Unit,
    onKairoMood: (KairoMood) -> Unit
) {
    val colors = LocalKairosColors.current
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val testGuide = remember(context) { KairoVoiceGuide(context) }
    DisposableEffect(testGuide) {
        onDispose { testGuide.shutdown() }
    }

    var expandCycle by remember { mutableStateOf(false) }
    var expandCutoff by remember { mutableStateOf(false) }
    var expandGoals by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        // Dim scrim tap-to-dismiss
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )

        Surface(
            color = colors.background,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            shadowElevation = 24.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .statusBarsPadding()
                .padding(top = 14.dp)
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .border(
                    width = 0.8.dp,
                    color = colors.border.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Sticky grab handle + centered Settings header (never glitches on scroll)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.background)
                ) {
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .size(width = 38.dp, height = 4.dp)
                            .clip(CircleShape)
                            .background(colors.textSecondary.copy(alpha = 0.35f))
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = "Settings",
                            color = colors.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.Center)
                        )
                        Text(
                            text = "Done",
                            color = colors.accent,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onDismiss)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    HorizontalDivider(color = colors.border.copy(alpha = 0.45f), thickness = 0.6.dp)
                }

                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .navigationBarsPadding()
                ) {
                    // Student & Kairo Profile Header Card
                    item(key = "profile", contentType = "profile") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(colors.surface)
                                .border(0.75.dp, colors.border.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                                .padding(16.dp)
                        ) {
                            val initial = preferences.studentName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "K"
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(colors.accent.copy(alpha = 0.18f))
                                    .border(1.dp, colors.accent.copy(alpha = 0.45f), CircleShape)
                            ) {
                                Text(initial, color = colors.accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = preferences.studentName.ifBlank { "Student Workspace" },
                                    color = colors.textPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Kairo • ${preferences.kairoMood.label}",
                                    color = colors.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    // Group 1: Appearance
                    item(key = "appearance", contentType = "group") {
                        IosSettingsGroup(title = "APPEARANCE") {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(14.dp)
                            ) {
                                GlideSelect(
                                    options = listOf("Dark Mode", "Light Mode"),
                                    selectedIndex = if (preferences.themeMode == ThemeMode.DARK) 0 else 1,
                                    onSelect = { idx ->
                                        onThemeMode(if (idx == 0) ThemeMode.DARK else ThemeMode.LIGHT)
                                    }
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    IosIconBadge(icon = Icons.Rounded.Palette, tint = colors.accent)
                                    Text(
                                        text = if (preferences.themeMode == ThemeMode.DARK) "Dark Palette" else "Board Palette",
                                        color = colors.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (preferences.themeMode == ThemeMode.DARK) {
                                        IosPalettePill(
                                            label = "Blue",
                                            swatch = Color(0xFF4D74C8),
                                            selected = preferences.darkAccent == DarkAccent.BLUE,
                                            onClick = { onDarkAccent(DarkAccent.BLUE) }
                                        )
                                        IosPalettePill(
                                            label = "Purple",
                                            swatch = Color(0xFF8164CF),
                                            selected = preferences.darkAccent == DarkAccent.PURPLE,
                                            onClick = { onDarkAccent(DarkAccent.PURPLE) }
                                        )
                                    } else {
                                        IosPalettePill(
                                            label = "Indigo",
                                            swatch = Color(0xFF3B5BDB),
                                            selected = preferences.lightAccent == LightAccent.INDIGO_INK,
                                            onClick = { onLightAccent(LightAccent.INDIGO_INK) }
                                        )
                                        IosPalettePill(
                                            label = "Sage",
                                            swatch = Color(0xFF1F7A5C),
                                            selected = preferences.lightAccent == LightAccent.FOREST_SAGE,
                                            onClick = { onLightAccent(LightAccent.FOREST_SAGE) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Group 2: Study Engine
                    item(key = "study_engine", contentType = "group") {
                        IosSettingsGroup(title = "STUDY ENGINE") {
                            IosDisclosureRow(
                                icon = Icons.Rounded.Timer,
                                badgeColor = Color(0xFF4D74C8),
                                title = "Focus & Rest",
                                value = "${preferences.defaultFocusMinutes}m / ${preferences.defaultRestMinutes}m",
                                expanded = expandCycle,
                                onClick = { expandCycle = !expandCycle }
                            )
                            AnimatedVisibility(visible = expandCycle, enter = expandVertically(), exit = shrinkVertically()) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 54.dp, end = 14.dp, bottom = 12.dp)
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(40, 45, 50).forEach { m ->
                                            FilterChip(
                                                selected = preferences.defaultFocusMinutes == m,
                                                onClick = { onFocusCycle(m, preferences.defaultRestMinutes) },
                                                label = { Text("${m}m Focus", fontSize = 12.sp) }
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(5, 10, 15).forEach { r ->
                                            FilterChip(
                                                selected = preferences.defaultRestMinutes == r,
                                                onClick = { onFocusCycle(preferences.defaultFocusMinutes, r) },
                                                label = { Text("${r}m Rest", fontSize = 12.sp) }
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(5, 10).forEach { p ->
                                            FilterChip(
                                                selected = preferences.waitPromptMinutes == p,
                                                onClick = { onWaitPromptMinutes(p) },
                                                label = { Text("Check-in ${p}m", fontSize = 12.sp) }
                                            )
                                        }
                                    }
                                }
                            }

                            IosInsetDivider()

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                IosIconBadge(icon = Icons.Rounded.PlayArrow, tint = Color(0xFF8164CF))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Open Stopwatch Default", color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    Text("Start open-ended instead of countdown", color = colors.textSecondary, fontSize = 11.sp)
                                }
                                Switch(
                                    checked = preferences.normalModeStopwatch,
                                    onCheckedChange = onNormalStopwatch
                                )
                            }

                            IosInsetDivider()

                            IosDisclosureRow(
                                icon = Icons.Rounded.Bedtime,
                                badgeColor = Color(0xFF6366F1),
                                title = "Night Boundary",
                                value = "${preferences.studyDayCutoffHour}:00 AM",
                                expanded = expandCutoff,
                                onClick = { expandCutoff = !expandCutoff }
                            )
                            AnimatedVisibility(visible = expandCutoff, enter = expandVertically(), exit = shrinkVertically()) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(start = 54.dp, end = 14.dp, bottom = 12.dp)
                                ) {
                                    listOf(1, 2, 3, 4, 5, 6).forEach { hr ->
                                        FilterChip(
                                            selected = preferences.studyDayCutoffHour == hr,
                                            onClick = { onCutoffHour(hr) },
                                            label = { Text("$hr AM", fontSize = 12.sp) }
                                        )
                                    }
                                }
                            }

                            IosInsetDivider()

                            IosDisclosureRow(
                                icon = Icons.Rounded.Flag,
                                badgeColor = colors.emerald,
                                title = "Daily Study Goal",
                                value = StudyDayCalculator.formatMinutesCompact(preferences.dailyGoalMinutes.toLong()),
                                expanded = expandGoals,
                                onClick = { expandGoals = !expandGoals }
                            )
                            AnimatedVisibility(visible = expandGoals, enter = expandVertically(), exit = shrinkVertically()) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(start = 54.dp, end = 14.dp, bottom = 12.dp)
                                ) {
                                    listOf(2, 3, 4, 6, 8).forEach { hrs ->
                                        val mins = hrs * 60
                                        FilterChip(
                                            selected = preferences.dailyGoalMinutes == mins,
                                            onClick = { onGoals(mins, mins * 6) },
                                            label = { Text("${hrs}h / day", fontSize = 12.sp) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Group 3: Kairo Voice & Personality (Intro is view-once; no replay button)
                    item(key = "companion", contentType = "group") {
                        IosSettingsGroup(title = "KAIRO COMPANION") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                IosIconBadge(icon = Icons.Rounded.GraphicEq, tint = colors.accent)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Kairo Voice", color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    Text("Built-in studio voice feedback", color = colors.textSecondary, fontSize = 11.sp)
                                }
                                Switch(
                                    checked = preferences.voiceEnabled,
                                    onCheckedChange = onVoiceEnabled
                                )
                            }

                            IosInsetDivider()

                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    IosIconBadge(icon = Icons.Rounded.Mood, tint = Color(0xFF9E7BFF))
                                    Column {
                                        Text("Attitude & Humor", color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                        Text(preferences.kairoMood.subtitle, color = colors.textSecondary, fontSize = 11.sp)
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                ) {
                                    KairoMood.entries.forEach { mood ->
                                        FilterChip(
                                            selected = preferences.kairoMood == mood,
                                            onClick = {
                                                onKairoMood(mood)
                                                if (preferences.voiceEnabled) {
                                                    val sample = KairoVoiceLinesCatalog.linesForMood(mood).first()
                                                    testGuide.speakLine(sample)
                                                }
                                            },
                                            label = { Text(mood.label, fontSize = 12.sp) }
                                        )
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

@Composable
private fun IosSettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalKairosColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            color = colors.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(start = 14.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(colors.surface)
                .border(0.75.dp, colors.border.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
            content = content
        )
    }
}

@Composable
private fun IosIconBadge(
    icon: ImageVector,
    tint: Color
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(tint.copy(alpha = 0.22f))
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(17.dp)
        )
    }
}

@Composable
private fun IosInsetDivider() {
    val colors = LocalKairosColors.current
    HorizontalDivider(
        color = colors.border.copy(alpha = 0.5f),
        thickness = 0.6.dp,
        modifier = Modifier.padding(start = 56.dp)
    )
}

@Composable
private fun IosDisclosureRow(
    icon: ImageVector,
    badgeColor: Color,
    title: String,
    value: String,
    expanded: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalKairosColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        IosIconBadge(icon = icon, tint = badgeColor)
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            color = colors.textSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
        Icon(
            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun IosPalettePill(
    label: String,
    swatch: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalKairosColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) swatch.copy(alpha = 0.18f) else colors.surfaceElevated.copy(alpha = 0.6f))
            .border(
                width = if (selected) 1.2.dp else 0.6.dp,
                color = if (selected) swatch else colors.border,
                shape = RoundedCornerShape(999.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(swatch)
        ) {
            if (selected) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(9.dp))
            }
        }
        Text(
            text = label,
            color = if (selected) colors.textPrimary else colors.textSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}
