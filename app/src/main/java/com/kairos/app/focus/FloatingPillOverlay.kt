package com.kairos.app.focus

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairos.app.domain.StudyDayCalculator
import com.kairos.app.ui.kairos2.Kairos2Tokens
import kotlin.math.cos
import kotlin.math.sin

private val IslandGlassClear = Color(0xCC0E131D)
private val IslandRimLight = Color(0x70D0E1FF)
private val IslandRimDim = Color(0x28D0E1FF)
private val IslandAccent = Color(0xFFA4C7FF)
private val IslandAmber = Color(0xFFC4A9FF)
private val IslandEmerald = Color(0xFF39C695)
private val IslandCoral = Color(0xFFE56B84)
private val IslandText = Color(0xFFE8E8E8)
private val IslandMuted = Color(0xFF93A1B5)

/**
 * Clear Apple Liquid Glass Dynamic Island pill hosted in SmoothDragOverlayHost.
 * Starts countdown only after the user selects and plays a lecture (ARMED_WAIT_LECTURE -> FOCUSING),
 * with comfortable 44-48dp touch targets and ~40% translucent glass.
 */
@Composable
fun FloatingDynamicPill(
    state: FocusRuntimeState,
    waitPromptMinutes: Int,
    onRequestInputFocus: (Boolean) -> Unit = {},
    onPause: () -> Unit,
    onResume: () -> Unit,
    onWaitSolving: (Int) -> Unit,
    onAddTimePacket: (Int) -> Unit,
    onSaveNote: (String) -> Unit,
    onFinish: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var writingNote by remember { mutableStateOf(false) }
    var noteDraft by remember { mutableStateOf("") }
    var confirmFinishArmed by remember(expanded) { mutableStateOf(false) }

    LaunchedEffect(writingNote) {
        onRequestInputFocus(writingNote)
    }

    val autoExpand = state.phase == FocusPhase.YOUTUBE_PAUSED_PROMPT ||
        state.phase == FocusPhase.STILL_STUDYING_CHECKIN
    val isExpanded = expanded || autoExpand || writingNote

    val timeLabel = when {
        state.phase == FocusPhase.ARMED_WAIT_LECTURE ->
            StudyDayCalculator.formatDurationHms(state.targetBlockMs)
        state.useStopwatch ->
            StudyDayCalculator.formatDurationHms(state.activeStudyMs)
        else ->
            StudyDayCalculator.formatDurationHms(state.blockRemainingMs)
    }

    val progress = if (state.useStopwatch || state.targetBlockMs <= 0L || state.phase == FocusPhase.ARMED_WAIT_LECTURE) {
        0f
    } else {
        (state.blockElapsedMs.toFloat() / state.targetBlockMs.toFloat()).coerceIn(0f, 1f)
    }

    val statusColor = when (state.phase) {
        FocusPhase.ARMED_WAIT_LECTURE -> IslandAmber
        FocusPhase.FOCUSING -> IslandAccent
        FocusPhase.WAITING_SOLVING -> IslandAmber
        FocusPhase.YOUTUBE_PAUSED_PROMPT, FocusPhase.STILL_STUDYING_CHECKIN, FocusPhase.PAUSED -> IslandMuted
        else -> IslandEmerald
    }

    val shape = RoundedCornerShape(if (isExpanded) 21.dp else 28.dp)
    val rimBrush = remember(isExpanded, statusColor) {
        Brush.linearGradient(
            colors = listOf(
                IslandRimLight,
                statusColor.copy(alpha = 0.42f),
                IslandRimDim
            )
        )
    }

    Surface(
        shape = shape,
        color = IslandGlassClear,
        shadowElevation = 18.dp,
        modifier = Modifier
            .border(1.dp, rimBrush, shape)
            .clickable {
                if (!autoExpand && !writingNote) {
                    expanded = !expanded
                }
            }
    ) {
        AnimatedContent(
            targetState = isExpanded,
            transitionSpec = {
                fadeIn(tween(180)) togetherWith fadeOut(tween(140))
            },
            label = "islandExpand"
        ) { showExpanded ->
            if (!showExpanded) {
                // Spec §6 Collapsed Pill: ~152x43 r28, six-dot grip, breathing sapphire dot, Space Mono timer, chevron
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .height(43.dp)
                        .widthIn(min = 152.dp, max = 184.dp)
                        .padding(horizontal = 12.dp)
                ) {
                    SixDotGrip(tint = IslandMuted.copy(alpha = 0.65f))
                    PulsingStatusOrb(
                        color = statusColor,
                        active = state.phase == FocusPhase.FOCUSING || state.phase == FocusPhase.ARMED_WAIT_LECTURE
                    )
                    Text(
                        text = if (state.phase == FocusPhase.ARMED_WAIT_LECTURE) "ARMED" else timeLabel,
                        color = IslandText,
                        maxLines = 1,
                        style = TextStyle(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = Kairos2Tokens.SpaceMonoFamily,
                            fontFeatureSettings = "tnum"
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Expand pill",
                        tint = IslandMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            } else {
                // Spec §6 Expanded Pill: ~264 r21 with Pause, Solve 60s, Save note ("Why revisit this?"), Finish confirm
                Column(
                    modifier = Modifier
                        .width(264.dp)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            PulsingStatusOrb(
                                color = statusColor,
                                active = state.phase == FocusPhase.FOCUSING || state.phase == FocusPhase.ARMED_WAIT_LECTURE
                            )
                            Column {
                                Text(
                                    text = when {
                                        state.phase == FocusPhase.ARMED_WAIT_LECTURE -> "Pick a lecture"
                                        state.currentLecture != null -> state.currentLecture.title
                                        else -> state.subjectName
                                    },
                                    color = IslandText,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        state.phase == FocusPhase.ARMED_WAIT_LECTURE -> "Armed for YouTube"
                                        state.currentLecture != null -> state.currentLecture.channelName
                                        else -> state.subjectName
                                    },
                                    color = IslandMuted,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = timeLabel,
                            color = statusColor,
                            style = TextStyle(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = Kairos2Tokens.SpaceMonoFamily,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }

                    when (state.phase) {
                        FocusPhase.YOUTUBE_PAUSED_PROMPT -> {
                            Text(
                                text = "Lecture paused — solving a problem or saving a stamp?",
                                color = IslandAmber,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = { writingNote = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = IslandAccent),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                ) {
                                    Text("Add Stamp", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                                OutlinedButton(
                                    onClick = { onWaitSolving(waitPromptMinutes) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                ) {
                                    Text("Wait ${waitPromptMinutes}m", color = IslandText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                TextButton(onClick = onPause, modifier = Modifier.height(44.dp)) {
                                    Text("Pause Timer", color = IslandMuted, fontSize = 13.sp)
                                }
                                TextButton(onClick = onResume, modifier = Modifier.height(44.dp)) {
                                    Text("Resume", color = IslandEmerald, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        FocusPhase.STILL_STUDYING_CHECKIN -> {
                            Text(
                                text = "Still solving? Auto-pausing in ${state.checkInAutoPauseInSec}s",
                                color = IslandAmber,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = { onWaitSolving(waitPromptMinutes) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = IslandAmber,
                                        contentColor = Color(0xFF140D02)
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                ) {
                                    Text("Still Here +${waitPromptMinutes}m", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                                OutlinedButton(
                                    onClick = onResume,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                ) {
                                    Text("Play Lecture", color = IslandText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        else -> Unit
                    }

                    AnimatedVisibility(visible = writingNote, enter = fadeIn(), exit = fadeOut()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = noteDraft,
                                onValueChange = { noteDraft = it },
                                placeholder = { Text("Why revisit this?", color = IslandMuted, fontSize = 12.sp) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = IslandText,
                                    unfocusedTextColor = IslandText,
                                    focusedBorderColor = IslandAccent,
                                    unfocusedBorderColor = IslandRimLight
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                horizontalArrangement = Arrangement.End,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                TextButton(
                                    onClick = { writingNote = false; noteDraft = "" },
                                    modifier = Modifier.height(40.dp)
                                ) {
                                    Text("Cancel", color = IslandMuted, fontSize = 12.sp)
                                }
                                Spacer(Modifier.width(6.dp))
                                Button(
                                    onClick = {
                                        if (noteDraft.isNotBlank()) {
                                            onSaveNote(noteDraft)
                                            noteDraft = ""
                                            writingNote = false
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = IslandAccent,
                                        contentColor = Color(0xFF101114)
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.height(40.dp)
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Save", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    if (!writingNote) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (state.phase != FocusPhase.ARMED_WAIT_LECTURE) {
                                val paused = state.phase == FocusPhase.PAUSED
                                OutlinedButton(
                                    onClick = {
                                        confirmFinishArmed = false
                                        if (paused) onResume() else onPause()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                ) {
                                    Text(if (paused) "Resume" else "Pause", color = IslandText, fontSize = 11.sp)
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    confirmFinishArmed = false
                                    onWaitSolving(1)
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                            ) {
                                Text("Solve 60s", color = IslandAccent, fontSize = 11.sp)
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = {
                                    confirmFinishArmed = false
                                    writingNote = true
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = IslandAccent.copy(alpha = 0.22f),
                                    contentColor = IslandText
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                            ) {
                                Text("Save note", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = {
                                    if (confirmFinishArmed) {
                                        confirmFinishArmed = false
                                        onFinish()
                                    } else {
                                        confirmFinishArmed = true
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (confirmFinishArmed) IslandCoral else Color(0x2EE56B84),
                                    contentColor = if (confirmFinishArmed) Color(0xFF101114) else Color(0xFFFFB4C2)
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                            ) {
                                Text(
                                    text = if (confirmFinishArmed) "Confirm?" else "Finish",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        if (state.canAddTimePacket && state.phase != FocusPhase.ARMED_WAIT_LECTURE) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                GlassPacketChip("+1m") { onAddTimePacket(1) }
                                if (state.remainingPacketAllowanceMin >= 5) {
                                    GlassPacketChip("+5m") { onAddTimePacket(5) }
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val totalLec = state.lectureJourney.size + if (state.currentLecture != null) 1 else 0
                            Text(
                                text = "$totalLec lec • ${state.capturedNotesCount} note(s)",
                                color = IslandMuted,
                                fontFamily = Kairos2Tokens.SpaceMonoFamily,
                                fontSize = 10.sp
                            )
                            IconButton(
                                onClick = {
                                    confirmFinishArmed = false
                                    expanded = false
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = "Collapse",
                                    tint = IslandMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SixDotGrip(tint: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(3) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(modifier = Modifier.size(3.dp).clip(CircleShape).background(tint))
                Box(modifier = Modifier.size(3.dp).clip(CircleShape).background(tint))
            }
        }
    }
}

@Composable
private fun GlassIconButton(
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    contentDescription: String
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, IslandRimDim, CircleShape)
            .clickable(onClick = onClick)
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun PulsingStatusOrb(color: Color, active: Boolean) {
    val inf = rememberInfiniteTransition(label = "orbPulse")
    val pulse by inf.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(14.dp)) {
        if (active) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .graphicsLayer {
                        scaleX = pulse
                        scaleY = pulse
                        alpha = 0.38f
                    }
                    .clip(CircleShape)
                    .background(color)
            )
        }
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
    }
}

@Composable
private fun GlassPacketChip(label: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(IslandAccent.copy(alpha = 0.22f))
            .border(1.dp, IslandAccent.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp)
    ) {
        Text(
            text = label,
            color = IslandText,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/**
 * Full-screen Clear Liquid Glass Rest & Rest-Over overlay with Siri-like twisting StrandsOrb.
 */
@Composable
fun FullScreenRestOverlay(
    state: FocusRuntimeState,
    onAddPacket: (Int) -> Unit,
    onAddExtraRest: (Int) -> Unit,
    onContinueLecture: () -> Unit,
    onFinishSession: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "restStrands")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "strandPhase"
    )
    val breathScale by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathScale"
    )

    val isRestOver = state.phase == FocusPhase.REST_OVER
    val accent = if (isRestOver) IslandEmerald else IslandAccent

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xB805070C), Color(0xCC0A101B), Color(0xBA05070C))
                )
            )
            .padding(24.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier
                .widthIn(max = 370.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(Color(0x660E1420))
                .border(
                    1.2.dp,
                    Brush.linearGradient(listOf(IslandRimLight, accent.copy(alpha = 0.45f), IslandRimDim)),
                    RoundedCornerShape(32.dp)
                )
                .padding(24.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(176.dp)
                    .graphicsLayer {
                        scaleX = breathScale
                        scaleY = breathScale
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val baseR = size.minDimension * 0.38f

                    val strandColors = listOf(
                        accent,
                        if (isRestOver) Color(0xFF38BDF8) else IslandAmber,
                        Color(0xFFA78BFA)
                    )
                    strandColors.forEachIndexed { idx, col ->
                        val p = Path()
                        val steps = 64
                        val freq = 3 + idx
                        val offset = phase + idx * 2.1f
                        for (i in 0..steps) {
                            val t = (i / steps.toFloat()) * (Math.PI * 2.0).toFloat()
                            val amp = sin((t * freq + offset).toDouble()).toFloat() * (baseR * 0.14f)
                            val r = baseR + amp
                            val px = cx + r * cos(t.toDouble()).toFloat()
                            val py = cy + r * sin(t.toDouble()).toFloat()
                            if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
                        }
                        p.close()
                        drawPath(
                            path = p,
                            color = col.copy(alpha = 0.55f),
                            style = Stroke(width = 3.dp.toPx()),
                            blendMode = BlendMode.Screen
                        )
                    }
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(accent.copy(alpha = 0.22f), Color.Transparent),
                            center = Offset(cx, cy),
                            radius = baseR * 1.25f
                        ),
                        radius = baseR * 1.25f,
                        center = Offset(cx, cy)
                    )
                }

                if (isRestOver) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = IslandEmerald,
                        modifier = Modifier.size(54.dp)
                    )
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.HourglassBottom,
                            contentDescription = null,
                            tint = IslandAccent,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = StudyDayCalculator.formatDurationHms(state.restRemainingMs),
                            color = IslandText,
                            style = TextStyle(
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                }
            }

            Text(
                text = if (isRestOver) "Rest complete" else "Step back for ${StudyDayCalculator.formatMinutesCompact(state.restRemainingMs / 60_000L).ifBlank { "1m" }}",
                color = IslandText,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Text(
                text = if (isRestOver) {
                    "Your focus reset is complete. Continue your lecture when ready."
                } else {
                    "Lecture paused cleanly. Hydrate, rest your eyes, and let the concepts stick."
                },
                color = IslandMuted,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )

            if (isRestOver) {
                Button(
                    onClick = onContinueLecture,
                    colors = ButtonDefaults.buttonColors(containerColor = IslandEmerald, contentColor = Color(0xFF04140E)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Text("Continue Lecture", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (state.canAddTimePacket) {
                        OutlinedButton(
                            onClick = { onAddPacket(if (state.remainingPacketAllowanceMin >= 5) 5 else 1) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text(
                                text = if (state.remainingPacketAllowanceMin >= 5) "+5m Finish Topic" else "+1m Finish",
                                color = IslandText,
                                fontSize = 13.sp
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { onAddExtraRest(5) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("+5m Rest", color = IslandMuted, fontSize = 13.sp)
                    }
                }

                TextButton(onClick = onContinueLecture, modifier = Modifier.height(44.dp)) {
                    Text("Skip rest & continue", color = IslandMuted, fontSize = 14.sp)
                }
            }

            TextButton(onClick = onFinishSession, modifier = Modifier.height(44.dp)) {
                Text("Finish study session", color = IslandCoral, fontSize = 14.sp)
            }
        }
    }
}
