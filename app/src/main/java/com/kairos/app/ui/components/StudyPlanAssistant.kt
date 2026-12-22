package com.kairos.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kairos.app.domain.AdaptiveStudyPlanning
import com.kairos.app.domain.PlanMove
import com.kairos.app.domain.StudyFocusTarget
import com.kairos.app.domain.StudyOption
import com.kairos.app.domain.StudyPlanPreview
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun StudyPlanAssistant(
    preview: suspend (Int, Int) -> StudyPlanPreview,
    onAdd: (StudyOption, Int, () -> Unit) -> Unit,
    onApply: (List<PlanMove>, Int, (Boolean) -> Unit) -> Unit,
    onUndo: (() -> Unit) -> Unit,
    onOpenFocus: (StudyFocusTarget) -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var available by remember { mutableIntStateOf(30) }
    var capacity by remember { mutableIntStateOf(90) }
    var refresh by remember { mutableIntStateOf(0) }
    var plan by remember { mutableStateOf<StudyPlanPreview?>(null) }
    var replan by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    LaunchedEffect(available, capacity, refresh) {
        plan = null
        error = false
        plan = try {
            preview(available, capacity)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            haptics.performHapticFeedback(HapticFeedbackType.Reject)
            error = true
            null
        }
    }
    val zone = ZoneId.systemDefault()
    val format = remember { DateTimeFormatter.ofPattern("MMM d, h:mm a") }
    val result = plan
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(if (replan) "Review pending tasks" else "Study options") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (replan) {
                    Text("Daily planned minutes")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(45, 90, 120).forEach { cap ->
                            FilterChip(selected = capacity == cap, onClick = { capacity = cap }, label = { Text("$cap") },
                                enabled = !saving)
                        }
                    }
                    Text("Looks for openings between 9 am and 8 pm over the next seven study days.")
                } else {
                    Text("Available minutes")
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        AdaptiveStudyPlanning.timeChoices.forEach { minutes ->
                            FilterChip(selected = available == minutes, onClick = { available = minutes },
                                label = { Text("$minutes") }, enabled = !saving)
                        }
                    }
                }
                when {
                    error -> TextButton(onClick = { refresh++ }) { Text("Retry") }
                    result == null -> Text("Checking study time…")
                    else -> {
                        if (!result.deviceCalendarAvailable) Text("Uses commitments saved in Kairo. Device calendar access is off.")
                        if (replan) {
                            if (result.moves.isEmpty() && result.unresolved.isEmpty()) Text("No pending tasks")
                            result.moves.forEach { move ->
                                Text(move.task.title, fontWeight = FontWeight.SemiBold)
                                Text("${move.task.logicalDateIso} → ${Instant.ofEpochMilli(move.slot.startMs).atZone(zone).format(format)}")
                                Text("${move.task.estimatedMinutes} min · Fits the planning window and daily limit")
                            }
                            if (result.unresolved.isNotEmpty()) {
                                Text("Still pending", fontWeight = FontWeight.SemiBold)
                                result.unresolved.forEach { Text(it.title) }
                            }
                            if (result.canUndo) TextButton(enabled = !saving, onClick = {
                                saving = true
                                onUndo { saving = false; refresh++ }
                            }) { Text("Undo last replan") }
                        } else {
                            if (result.recommendations.isEmpty()) Text("No suitable options in this study day.")
                            result.recommendations.forEach { option ->
                                HorizontalDivider()
                                Text(option.title, fontWeight = FontWeight.SemiBold)
                                Text(option.reason)
                                Text("${option.target.minutes} min · ${Instant.ofEpochMilli(option.slot.startMs).atZone(zone).format(format)}")
                                Row {
                                    TextButton(enabled = !saving, onClick = { onDismiss(); onOpenFocus(option.target) }) {
                                        Text("Open Focus")
                                    }
                                    TextButton(enabled = !saving, onClick = {
                                        saving = true
                                        onAdd(option, available) { saving = false; refresh++ }
                                    }) { Text("Add to plan") }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (replan) TextButton(enabled = !saving && result?.moves?.isNotEmpty() == true, onClick = {
                val moves = result?.moves ?: return@TextButton
                saving = true
                onApply(moves, capacity) { saved ->
                    saving = false
                    if (saved) onDismiss() else {
                        haptics.performHapticFeedback(HapticFeedbackType.Reject)
                        refresh++
                    }
                }
            }) { Text("Apply changes") }
            else TextButton(enabled = !saving, onClick = { replan = true }) { Text("Review pending tasks") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("Close") } }
    )
}
