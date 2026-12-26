package com.kairos.app.ui.screens

import android.content.Intent
import android.net.Uri
import com.kairos.app.domain.StudyBreak
import com.kairos.app.domain.StudyContinuity
import com.kairos.app.domain.knownPosition
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairos.app.audio.KairosSfxEvent
import com.kairos.app.data.local.FocusMode
import com.kairos.app.domain.HistoryLectureItem
import com.kairos.app.domain.HistorySessionNode
import com.kairos.app.domain.HistoryStampItem
import com.kairos.app.domain.StudyDayCalculator
import com.kairos.app.focus.LectureThumbnailStore
import com.kairos.app.focus.rememberLectureThumbnail
import com.kairos.app.ui.KairosUiState
import com.kairos.app.ui.kairos2.Kairos2Tokens
import com.kairos.app.ui.kairos2.rememberReducedMotion
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object ChronographNaming {
    /**
     * Spec §7: Subject-only session row titles ("Physics Session 01", or "Mixed Session NN" if mixed).
     */
    fun formatSessionTitle(
        subjectName: String,
        lectures: List<HistoryLectureItem>,
        indexInSubject: Int
    ): String {
        val distinctSubjects = lectures.map { it.subjectName.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        val base = when {
            distinctSubjects.size > 1 -> "Mixed"
            subjectName.isBlank() || subjectName.equals("General Study", ignoreCase = true) -> "Study"
            else -> subjectName.trim()
        }
        return "%s Session %02d".format(Locale.US, base, indexInSubject.coerceAtLeast(1))
    }
}

private data class ChronographRowModel(
    val node: HistorySessionNode,
    val displayTitle: String
)

/**
 * Spec §7 & §14: Lecture Journey / Chronograph V3.
 * - Launched from Focus tab only (not from global header)
 * - Day prev/next switcher + daily total time
 * - Subject-only expandable rows + accordion animation + continuous vertical connecting line
 * - 104x62 r5 thumbnail left + watched start -> end
 * - Detail modal with verified Revisit link ONLY when a verified URL/videoId exists
 * - NO Card Stack
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    state: KairosUiState,
    contentPadding: PaddingValues,
    onPlaySfx: (KairosSfxEvent) -> Unit,
    onBack: () -> Unit,
    onDeleteNote: (String) -> Unit,
    onCorrectLecture: (String, String, String) -> Unit,
    onAttachLecture: (String, String, String) -> Unit,
    onExportHistory: () -> Unit,
    onRemoveLecture: (String) -> Unit,
    onRemoveSession: (String) -> Unit
) {
    val zone = ZoneId.systemDefault()
    val cutoffHour = state.preferences.studyDayCutoffHour
    val cutoffMinute = state.preferences.studyDayCutoffMinute
    var selectedLogicalDate by remember { mutableStateOf(state.todayLogicalDate) }
    var expandedSessionIds by remember { mutableStateOf(emptySet<String>()) }
    var editingLecture by remember { mutableStateOf<HistoryLectureItem?>(null) }
    var attachingToSession by remember { mutableStateOf<String?>(null) }
    var deletingLecture by remember { mutableStateOf<HistoryLectureItem?>(null) }
    var removingSession by remember { mutableStateOf<ChronographRowModel?>(null) }
    var inspectedLecture by remember { mutableStateOf<HistoryLectureItem?>(null) }
    val reducedMotion = rememberReducedMotion()
    val weekEnd = state.todayLogicalDate
    val activeSessionId = state.focusState.sessionId
    val recap = remember(state.sessions, state.revisionBlocks, weekEnd, activeSessionId, zone, cutoffHour, cutoffMinute) {
        StudyContinuity.weeklyRecap(state.sessions, state.revisionBlocks, weekEnd, zone, cutoffHour, cutoffMinute, activeSessionId)
    }

    val daySessions = remember(state.historyBundle.timeline, selectedLogicalDate, cutoffHour, cutoffMinute) {
        val matching = state.historyBundle.timeline.filter { node ->
            (node.logicalDate ?: StudyDayCalculator.logicalDateFor(node.startedAtMs, cutoffHour, zone, cutoffMinute)) == selectedLogicalDate
        }.sortedBy { it.startedAtMs }

        val counters = mutableMapOf<String, Int>()
        matching.map { node ->
            val key = if (node.lectures.map { it.subjectName }.distinct().size > 1) {
                "Mixed"
            } else {
                node.subjectName.ifBlank { "Study" }
            }
            val next = (counters[key] ?: 0) + 1
            counters[key] = next
            ChronographRowModel(
                node = node,
                displayTitle = ChronographNaming.formatSessionTitle(node.subjectName, node.lectures, next)
            )
        }.reversed()
    }

    val dayTotalMs = remember(daySessions) {
        daySessions.sumOf { it.node.activeStudyMs }
    }
    val dateHeaderFmt = remember { DateTimeFormatter.ofPattern("EEE, MMM d") }
    val dayTitle = when (selectedLogicalDate) {
        state.todayLogicalDate -> "Today"
        state.todayLogicalDate.minusDays(1) -> "Yesterday"
        else -> selectedLogicalDate.format(dateHeaderFmt)
    }

    LazyColumn(
        contentPadding = PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = contentPadding.calculateTopPadding() + 10.dp,
            bottom = contentPadding.calculateBottomPadding() + 28.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .consumeWindowInsets(contentPadding)
    ) {
        item(key = "chrono_header") {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Kairos2Tokens.GraphitePanel)
                    .border(1.dp, Kairos2Tokens.FolderOutline, RoundedCornerShape(20.dp))
                    .padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Kairos2Tokens.GraphiteElevated)
                            .clickable {
                                onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                                onBack()
                            }
                            .padding(horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to Focus",
                            tint = Kairos2Tokens.OffWhite,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Focus",
                            color = Kairos2Tokens.OffWhite,
                            fontFamily = Kairos2Tokens.SpaceMonoFamily,
                            fontSize = 12.sp
                        )
                    }

                    Text(
                        text = StudyDayCalculator.formatDurationHms(dayTotalMs),
                        color = Kairos2Tokens.Sapphire,
                        fontFamily = Kairos2Tokens.SpaceMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }
                Text("Study Day Replay", color = Kairos2Tokens.OffWhite, fontWeight = FontWeight.SemiBold)

                // Day prev / next stepper
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(
                        onClick = {
                            onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                            selectedLogicalDate = selectedLogicalDate.minusDays(1)
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Previous day",
                            tint = Kairos2Tokens.OffWhite
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = dayTitle,
                            color = Kairos2Tokens.OffWhite,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${daySessions.size} session(s)",
                            color = Kairos2Tokens.MutedGray,
                            fontFamily = Kairos2Tokens.SpaceMonoFamily,
                            fontSize = 11.sp
                        )
                    }
                    IconButton(
                        enabled = selectedLogicalDate.isBefore(state.todayLogicalDate),
                        onClick = {
                            onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                            if (selectedLogicalDate.isBefore(state.todayLogicalDate)) {
                                selectedLogicalDate = selectedLogicalDate.plusDays(1)
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Next day",
                            tint = if (selectedLogicalDate.isBefore(state.todayLogicalDate)) {
                                Kairos2Tokens.OffWhite
                            } else {
                                Kairos2Tokens.MutedGray.copy(alpha = 0.35f)
                            }
                        )
                    }
                }
            }
        }

        item(key = "weekly_recap") {
            Column(Modifier.fillMaxWidth().background(Kairos2Tokens.GraphitePanel, RoundedCornerShape(16.dp)).padding(14.dp)) {
                Text("Weekly recap", color = Kairos2Tokens.OffWhite, fontWeight = FontWeight.SemiBold)
                Text("${weekEnd.minusDays(6).format(dateHeaderFmt)} to ${weekEnd.format(dateHeaderFmt)}",
                    color = Kairos2Tokens.MutedGray, fontSize = 12.sp)
                Text("${StudyDayCalculator.formatDurationHms(recap.studyMs)} study · ${recap.sessions} sessions",
                    color = Kairos2Tokens.OffWhite, fontSize = 13.sp)
                Text("${recap.chapters} chapters studied · ${recap.reviews} revisions completed",
                    color = Kairos2Tokens.MutedGray, fontSize = 12.sp)
                TextButton(onClick = onExportHistory) { Text("Export study history") }
            }
        }

        if (daySessions.isEmpty()) {
            item(key = "chrono_empty") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Kairos2Tokens.GraphitePanel)
                        .border(1.dp, Kairos2Tokens.FolderOutline, RoundedCornerShape(18.dp))
                        .padding(18.dp)
                ) {
                    Text(
                        text = "No study blocks on $dayTitle",
                        color = Kairos2Tokens.OffWhite,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Completed focus blocks and YouTube lecture sessions appear here chronologically with linked timestamps.",
                        color = Kairos2Tokens.MutedGray,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        } else {
            itemsIndexed(
                items = daySessions,
                key = { _, row -> row.node.id },
                contentType = { _, _ -> "session_row" }
            ) { _, row ->
                val isExpanded = row.node.id in expandedSessionIds
                ChronographSessionAccordionRow(
                    model = row,
                    expanded = isExpanded,
                    reducedMotion = reducedMotion,
                    onToggle = {
                        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                        expandedSessionIds = if (isExpanded) {
                            expandedSessionIds - row.node.id
                        } else {
                            expandedSessionIds + row.node.id
                        }
                    },
                    onInspectLecture = { lec ->
                        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                        inspectedLecture = lec
                    },
                    onDeleteNote = onDeleteNote,
                    onAttachLecture = { attachingToSession = row.node.id },
                    onRequestRemove = if (!row.node.isSyntheticNoteGroup && row.node.id != activeSessionId) {
                        { removingSession = row }
                    } else null
                )
            }
        }
    }

    removingSession?.let { session ->
        AlertDialog(
            onDismissRequest = { removingSession = null },
            title = { Text("Remove ${session.displayTitle}?") },
            text = { Text("This removes the session's study time and lecture entries from your history. Saved notes and scheduled revisions are kept.") },
            confirmButton = { TextButton(onClick = {
                onRemoveSession(session.node.id)
                expandedSessionIds = expandedSessionIds - session.node.id
                removingSession = null
            }) { Text("Remove session") } },
            dismissButton = { TextButton(onClick = { removingSession = null }) { Text("Cancel") } }
        )
    }

    val lectureToEdit = editingLecture
    val sessionToAttach = attachingToSession
    if (lectureToEdit != null || sessionToAttach != null) {
        var title by remember(lectureToEdit?.id, sessionToAttach) { mutableStateOf(lectureToEdit?.title.orEmpty()) }
        var url by remember(lectureToEdit?.id, sessionToAttach) { mutableStateOf(lectureToEdit?.manualResourceUrl.orEmpty()) }
        val invalid = url.isNotBlank() && StudyContinuity.resourceUrl(url) == null
        AlertDialog(
            onDismissRequest = {
                editingLecture = null
                attachingToSession = null
            },
            title = { Text(if (lectureToEdit != null) "Correct lecture" else "Add lecture details") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it.take(240) }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(url, { url = it.take(4096) }, label = { Text("Resource link (optional)") },
                        singleLine = true, isError = invalid, supportingText = if (invalid) {
                            { Text("Use a valid HTTP or HTTPS link") }
                        } else null)
                }
            },
            confirmButton = {
                TextButton(enabled = title.isNotBlank() && !invalid, onClick = {
                    if (lectureToEdit != null) onCorrectLecture(lectureToEdit.id, title, url)
                    else if (sessionToAttach != null) onAttachLecture(sessionToAttach, title, url)
                    editingLecture = null
                    attachingToSession = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = {
                    editingLecture = null
                    attachingToSession = null
                }) { Text("Cancel") }
            }
        )
    }
    deletingLecture?.let { lecture ->
        AlertDialog(
            onDismissRequest = { deletingLecture = null },
            title = { Text("Remove this lecture?") },
            text = { Text("The study time and saved notes stay in your history.") },
            confirmButton = { TextButton(onClick = {
                onRemoveLecture(lecture.id)
                deletingLecture = null
            }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { deletingLecture = null }) { Text("Cancel") } }
        )
    }

    inspectedLecture?.let { lecture ->
        val context = LocalContext.current
        val (_, hasVerifiedUrl) = remember(lecture.lectureKey, lecture.title, lecture.channelName, lecture.lastPositionMs) {
            LectureThumbnailStore.buildOpenUrl(
                context = context,
                lectureKey = lecture.lectureKey,
                title = lecture.title,
                channelName = lecture.channelName,
                timestampMs = lecture.lastPositionMs
            )
        }
        val savedResource = lecture.manualResourceUrl?.let(StudyContinuity::resourceUrl)
        val position = lecture.knownPosition()
        val thumbBitmap = rememberLectureThumbnail(lecture.thumbnailPath)
        val clockFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }
        val startClock = Instant.ofEpochMilli(lecture.startedAtMs).atZone(zone).format(clockFmt)
        val endClock = Instant.ofEpochMilli(lecture.endedAtMs).atZone(zone).format(clockFmt)

        ModalBottomSheet(
            containerColor = Kairos2Tokens.GraphiteElevated,
            onDismissRequest = { inspectedLecture = null }
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LectureMiniThumb(thumbBitmap = thumbBitmap, title = lecture.title)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = lecture.title,
                            color = Kairos2Tokens.OffWhite,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (lecture.lectureKey.startsWith("manual:")) "Manually attached" else
                                "${lecture.channelName.ifBlank { "Unknown channel" }} • $startClock to $endClock",
                            color = Kairos2Tokens.MutedGray,
                            fontFamily = Kairos2Tokens.SpaceMonoFamily,
                            fontSize = 11.sp
                        )
                    }
                }

                if (lecture.stamps.isNotEmpty()) {
                    Text(
                        text = "Saved Notes (${lecture.stamps.size})",
                        color = Kairos2Tokens.Sapphire,
                        fontFamily = Kairos2Tokens.SpaceMonoFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    lecture.stamps.forEach { stamp ->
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
                                Text(
                                    text = stamp.timestampLabel,
                                    color = Kairos2Tokens.Sapphire,
                                    fontFamily = Kairos2Tokens.SpaceMonoFamily,
                                    fontSize = 10.sp
                                )
                                Text(
                                    text = stamp.noteText,
                                    color = Kairos2Tokens.OffWhite,
                                    fontSize = 12.sp
                                )
                            }
                            IconButton(
                                onClick = {
                                    onDeleteNote(stamp.id)
                                    inspectedLecture = lecture.copy(
                                        stamps = lecture.stamps.filterNot { it.id == stamp.id }
                                    )
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete note",
                                    tint = Kairos2Tokens.MutedGray,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Spec §7: Revisit link shown ONLY when a verified URL / exact video reference exists
                Text(position?.let { "Last position ${StudyDayCalculator.formatDurationHms(it)}" }
                    ?: "Playback position unavailable", color = Kairos2Tokens.MutedGray, fontSize = 12.sp)
                if (savedResource != null || hasVerifiedUrl) {
                    Button(
                        onClick = {
                            onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                            if (savedResource != null) {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(savedResource))) }
                            } else LectureThumbnailStore.openLectureInYoutube(
                                context = context,
                                lectureKey = lecture.lectureKey,
                                title = lecture.title,
                                channelName = lecture.channelName,
                                timestampMs = lecture.lastPositionMs
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Kairos2Tokens.Sapphire,
                            contentColor = Kairos2Tokens.Graphite
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (savedResource != null || position == null) "Open resource" else
                                "Revisit at ${StudyDayCalculator.formatDurationHms(position)}",
                            fontFamily = Kairos2Tokens.SpaceMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
                if (state.lectureSegments.any { it.id == lecture.id }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            inspectedLecture = null
                            editingLecture = lecture
                        }) { Text("Edit lecture") }
                        TextButton(onClick = {
                            inspectedLecture = null
                            deletingLecture = lecture
                        }) { Text("Remove") }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun ChronographSessionAccordionRow(
    model: ChronographRowModel,
    expanded: Boolean,
    reducedMotion: Boolean,
    onToggle: () -> Unit,
    onInspectLecture: (HistoryLectureItem) -> Unit,
    onDeleteNote: (String) -> Unit,
    onAttachLecture: () -> Unit,
    onRequestRemove: (() -> Unit)?
) {
    val node = model.node
    val zone = ZoneId.systemDefault()
    val clockFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val timeRange = "${Instant.ofEpochMilli(node.startedAtMs).atZone(zone).format(clockFmt)} -> " +
        Instant.ofEpochMilli(node.endedAtMs).atZone(zone).format(clockFmt)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Kairos2Tokens.GraphitePanel)
            .border(1.dp, Kairos2Tokens.FolderOutline, RoundedCornerShape(18.dp))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(14.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = model.displayTitle,
                    color = Kairos2Tokens.OffWhite,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$timeRange • ${node.lectures.size} lec • ${node.standaloneStamps.size + node.lectures.sumOf { it.stamps.size }} note(s)",
                    color = Kairos2Tokens.MutedGray,
                    fontFamily = Kairos2Tokens.SpaceMonoFamily,
                    fontSize = 11.sp
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = StudyDayCalculator.formatDurationHms(node.activeStudyMs),
                color = Kairos2Tokens.Sapphire,
                fontFamily = Kairos2Tokens.SpaceMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            Spacer(Modifier.width(4.dp))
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
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
            ) {
                if (node.reflectionNote.isNotBlank()) {
                    Text(
                        text = "Takeaway: ${node.reflectionNote}",
                        color = Kairos2Tokens.Amethyst,
                        fontSize = 12.sp
                    )
                }

                if (node.chapterTitle != null) Text(node.chapterTitle, color = Kairos2Tokens.OffWhite, fontSize = 13.sp)
                if (node.mode == FocusMode.YOUTUBE && node.lectures.isEmpty() && !node.isSyntheticNoteGroup) {
                    TextButton(onClick = onAttachLecture) { Text("Add lecture details") }
                }
                if (node.breaks.isEmpty() && node.restMs > 0) {
                    Text("Recorded breaks: ${StudyDayCalculator.formatDurationHms(node.restMs)}",
                        color = Kairos2Tokens.MutedGray, fontSize = 12.sp)
                }
                val entries = (node.lectures.map { it.startedAtMs to it } + node.breaks.map { it.startedAtMs to it })
                    .sortedBy { it.first }
                entries.forEachIndexed { index, (_, entry) ->
                    when (entry) {
                        is HistoryLectureItem -> ConnectedLectureNodeRow(
                            lecture = entry, isFirst = index == 0, isLast = index == entries.lastIndex,
                            startClock = Instant.ofEpochMilli(entry.startedAtMs).atZone(zone).format(clockFmt),
                            endClock = Instant.ofEpochMilli(entry.endedAtMs).atZone(zone).format(clockFmt),
                            onClick = { onInspectLecture(entry) }
                        )
                        is StudyBreak -> {
                            val start = Instant.ofEpochMilli(entry.startedAtMs).atZone(zone).format(clockFmt)
                            Text("Break at $start: ${StudyDayCalculator.formatDurationHms(entry.endedAtMs - entry.startedAtMs)}",
                                color = Kairos2Tokens.MutedGray, fontSize = 12.sp)
                        }
                    }
                }

                node.standaloneStamps.forEachIndexed { idx, stamp ->
                    ConnectedStampRow(
                        stamp = stamp,
                        isFirst = node.lectures.isEmpty() && idx == 0,
                        isLast = idx == node.standaloneStamps.lastIndex,
                        onDelete = { onDeleteNote(stamp.id) }
                    )
                }
                if (onRequestRemove != null) {
                    TextButton(onClick = onRequestRemove) { Text("Remove session") }
                }
            }
        }
    }
}

@Composable
private fun ConnectedLectureNodeRow(
    lecture: HistoryLectureItem,
    isFirst: Boolean,
    isLast: Boolean,
    startClock: String,
    endClock: String,
    onClick: () -> Unit
) {
    val thumbBitmap = rememberLectureThumbnail(lecture.thumbnailPath)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clickable(onClick = onClick)
    ) {
        VerticalConnectingLine(isFirst = isFirst, isLast = isLast, dotColor = Kairos2Tokens.Sapphire)
        Spacer(Modifier.width(10.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(Kairos2Tokens.GraphiteElevated)
                .padding(8.dp)
        ) {
            LectureMiniThumb(thumbBitmap = thumbBitmap, title = lecture.title)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = lecture.title,
                    color = Kairos2Tokens.OffWhite,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                if (!lecture.lectureKey.startsWith("manual:")) {
                    Text(
                        text = "$startClock to $endClock",
                        color = Kairos2Tokens.Sapphire,
                        fontFamily = Kairos2Tokens.SpaceMonoFamily,
                        fontSize = 10.sp
                    )
                }
                val startPosition = lecture.startPositionMs
                val endPosition = lecture.knownPosition()
                if (startPosition != null && endPosition != null) {
                    Text(
                        "${StudyDayCalculator.formatDurationHms(startPosition)} to ${StudyDayCalculator.formatDurationHms(endPosition)} in video",
                        color = Kairos2Tokens.OffWhite, fontSize = 10.sp
                    )
                }
                Text(
                    text = if (lecture.lectureKey.startsWith("manual:")) "Manually attached" else
                        "${lecture.channelName.ifBlank { "Unknown channel" }} • ${StudyDayCalculator.formatDurationHms(lecture.watchedMs)}",
                    color = Kairos2Tokens.MutedGray,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ConnectedStampRow(
    stamp: HistoryStampItem,
    isFirst: Boolean,
    isLast: Boolean,
    onDelete: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        VerticalConnectingLine(isFirst = isFirst, isLast = isLast, dotColor = Kairos2Tokens.Amethyst)
        Spacer(Modifier.width(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(Kairos2Tokens.GraphiteElevated)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = Kairos2Tokens.Amethyst, modifier = Modifier.size(14.dp))
                Column {
                    Text(
                        text = stamp.timestampLabel,
                        color = Kairos2Tokens.Amethyst,
                        fontFamily = Kairos2Tokens.SpaceMonoFamily,
                        fontSize = 10.sp
                    )
                    Text(text = stamp.noteText, color = Kairos2Tokens.OffWhite, fontSize = 12.sp)
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Kairos2Tokens.MutedGray, modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
private fun VerticalConnectingLine(
    isFirst: Boolean,
    isLast: Boolean,
    dotColor: Color
) {
    Canvas(
        modifier = Modifier
            .width(14.dp)
            .fillMaxHeight()
    ) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val topY = if (isFirst) cy else 0f
        val botY = if (isLast) cy else size.height
        if (botY > topY) {
            drawLine(
                color = Kairos2Tokens.Sapphire.copy(alpha = 0.45f),
                start = Offset(cx, topY),
                end = Offset(cx, botY),
                strokeWidth = 1.5.dp.toPx()
            )
        }
        drawCircle(color = dotColor, radius = 3.5.dp.toPx(), center = Offset(cx, cy))
    }
}

@Composable
private fun LectureMiniThumb(
    thumbBitmap: androidx.compose.ui.graphics.ImageBitmap?,
    title: String
) {
    // Spec §7: 104x62 r5 thumbnail left
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(width = 104.dp, height = 62.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF1A2232), Color(0xFF10131A))
                )
            )
            .border(1.dp, Kairos2Tokens.FolderOutline, RoundedCornerShape(5.dp))
    ) {
        if (thumbBitmap != null) {
            Image(
                bitmap = thumbBitmap,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Kairos2Tokens.Sapphire.copy(alpha = 0.7f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
