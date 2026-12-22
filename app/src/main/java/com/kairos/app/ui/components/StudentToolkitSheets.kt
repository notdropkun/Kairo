package com.kairos.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairos.app.data.preferences.StudyVaultItem
import com.kairos.app.domain.EXAM_COLOR_PALETTE
import com.kairos.app.domain.StudyDayCalculator
import com.kairos.app.ui.SubjectPaperSummary
import com.kairos.app.ui.bits.kairosGlassCard
import com.kairos.app.ui.theme.LocalKairosColors
import kotlinx.coroutines.delay

/**
 * Guided 4-4-4-4 Box Breathing bottom sheet to help students calm exam-day nerves in 60 seconds.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamCalmBreathingSheet(
    onDismiss: () -> Unit
) {
    val colors = LocalKairosColors.current
    var running by remember { mutableStateOf(true) }
    var cycleCount by remember { mutableIntStateOf(0) }
    var phaseIdx by remember { mutableIntStateOf(0) } // 0 Inhale, 1 Hold, 2 Exhale, 3 Hold
    var secLeft by remember { mutableIntStateOf(4) }

    val phaseLabel = when (phaseIdx) {
        0 -> "Breathe In"
        1 -> "Hold"
        2 -> "Breathe Out"
        else -> "Hold Quietly"
    }
    val phaseColor by animateColorAsState(
        targetValue = when (phaseIdx) {
            0 -> colors.accent
            1 -> colors.gold
            2 -> colors.emerald
            else -> colors.textSecondary
        },
        animationSpec = tween(420),
        label = "breathColor"
    )
    val orbScale by animateFloatAsState(
        targetValue = when (phaseIdx) {
            0 -> 1f
            1 -> 1f
            2 -> 0.56f
            else -> 0.56f
        },
        animationSpec = tween(durationMillis = if (phaseIdx == 0 || phaseIdx == 2) 3900 else 300, easing = FastOutSlowInEasing),
        label = "breathOrb"
    )

    LaunchedEffect(running) {
        while (running) {
            delay(1000L)
            if (secLeft > 1) {
                secLeft -= 1
            } else {
                secLeft = 4
                phaseIdx = (phaseIdx + 1) % 4
                if (phaseIdx == 0) cycleCount += 1
            }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Air, contentDescription = null, tint = phaseColor)
                Text("Exam Calm • Box Breathing", color = colors.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                text = "4s in · 4s hold · 4s out · 4s hold resets nervous focus before papers.",
                color = colors.textSecondary,
                fontSize = 13.sp
            )

            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(190.dp)) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val r = (size.minDimension * 0.45f) * orbScale
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(phaseColor.copy(alpha = 0.38f), phaseColor.copy(alpha = 0.08f), Color.Transparent),
                            center = Offset(size.width / 2f, size.height / 2f),
                            radius = r * 1.15f
                        ),
                        radius = r * 1.15f,
                        center = Offset(size.width / 2f, size.height / 2f)
                    )
                    drawCircle(
                        color = phaseColor.copy(alpha = 0.65f),
                        radius = r * 0.72f,
                        center = Offset(size.width / 2f, size.height / 2f)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(phaseLabel, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("${secLeft}s", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                }
            }

            Text("Completed cycles: $cycleCount", color = colors.textSecondary, fontSize = 12.sp)

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { running = !running },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text(if (running) "Pause" else "Resume")
                }
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("Done")
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

/**
 * Offline Formula, Concept & Silly-Mistake Vault for high-yield pre-exam recall.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FormulaMistakeVaultSheet(
    items: List<StudyVaultItem>,
    onAdd: (title: String, detail: String, tag: String, colorHex: Long) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalKairosColors.current
    var title by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf("") }
    var tag by remember { mutableStateOf("Formula") }
    var colorHex by remember { mutableLongStateOf(EXAM_COLOR_PALETTE.first().hex) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetGesturesEnabled = false) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Text("Formula & Mistake Vault", color = colors.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(
                text = "Save high-yield formulas, sign conventions, or mock test traps for quick pre-exam review.",
                color = colors.textSecondary,
                fontSize = 12.sp
            )

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Formula", "Trap / Mistake", "Shortcut", "Concept").forEach { t ->
                    FilterChip(selected = tag == t, onClick = { tag = t }, label = { Text(t, fontSize = 12.sp) })
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title (e.g. Lenz Law Sign Trap)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = detail,
                onValueChange = { detail = it },
                label = { Text("Formula / Key reminder") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EXAM_COLOR_PALETTE.forEach { swatch ->
                        val selected = swatch.hex == colorHex
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(swatch.hex))
                                .border(
                                    width = if (selected) 2.5.dp else 0.dp,
                                    color = if (selected) colors.textPrimary else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { colorHex = swatch.hex }
                        )
                    }
                }

                Button(
                    enabled = title.isNotBlank(),
                    onClick = {
                        onAdd(title, detail, tag, colorHex)
                        title = ""
                        detail = ""
                    }
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save")
                }
            }

            if (items.isEmpty()) {
                Text(
                    text = "No notes saved yet. Add one formula or trap you never want to forget.",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items.forEach { item ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .kairosGlassCard(cornerRadius = 14.dp, tintColor = Color(item.colorHex))
                                .padding(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(item.colorHex))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${item.tag} • ${item.title}", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                if (item.detail.isNotBlank()) {
                                    Text(item.detail, color = colors.textSecondary, fontSize = 12.sp)
                                }
                            }
                            IconButton(onClick = { onDelete(item.id) }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete note", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

/**
 * Exam Daily Quota & Required Study Pace Calculator across all active exams.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamQuotaCalculatorSheet(
    papers: List<SubjectPaperSummary>,
    dailyGoalMinutes: Int,
    onOpenExams: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalKairosColors.current
    val active = papers.filter { it.daysRemaining >= 0L }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetGesturesEnabled = false) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Text("Daily Study Quota Pace", color = colors.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(
                text = "Recommended hours per day based on your target exam hours and countdowns.",
                color = colors.textSecondary,
                fontSize = 12.sp
            )

            if (active.isEmpty()) {
                Text("Add an exam or pick a NEET / JEE / CBSE template to calculate your required pace.", color = colors.textSecondary, fontSize = 13.sp)
                Button(
                    onClick = { onDismiss(); onOpenExams() },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("Open Exam Templates") }
            } else {
                var totalDailyNeedMin = 0L
                active.forEach { summary ->
                    val targetMin = (summary.paper.targetHours * 60f).toLong().coerceAtLeast(60L)
                    val remMin = (targetMin - summary.studiedMinutes).coerceAtLeast(0L)
                    val days = summary.daysRemaining.coerceAtLeast(1L)
                    val dailyPaceMin = remMin / days
                    totalDailyNeedMin += dailyPaceMin
                    val examCol = Color(summary.examColorHex)

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .kairosGlassCard(cornerRadius = 14.dp, tintColor = examCol)
                            .padding(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(36.dp)
                                .clip(CircleShape)
                                .background(examCol)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(summary.paper.name, color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "${summary.daysRemaining}d left • ${StudyDayCalculator.formatMinutesCompact(remMin)} remaining",
                                color = colors.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                        Text(
                            text = "${StudyDayCalculator.formatMinutesCompact(dailyPaceMin)}/day",
                            color = examCol,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .kairosGlassCard(cornerRadius = 16.dp, tintColor = colors.accent)
                        .padding(14.dp)
                ) {
                    Text("Combined Recommended Pace", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "${StudyDayCalculator.formatMinutesCompact(totalDailyNeedMin)}/day",
                        color = if (totalDailyNeedMin > dailyGoalMinutes) colors.gold else colors.emerald,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}
