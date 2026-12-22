package com.kairos.app.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairos.app.data.local.ConfidenceRating
import com.kairos.app.data.local.FocusMode
import com.kairos.app.data.local.LocalResourceEntity
import com.kairos.app.data.local.TopicStatus
import com.kairos.app.domain.StudyContinuity
import com.kairos.app.domain.StudyDayCalculator
import com.kairos.app.domain.StudyFocusTarget
import com.kairos.app.focus.LectureThumbnailStore
import com.kairos.app.ui.KairosUiState
import com.kairos.app.ui.kairos2.Kairos2Tokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun StudyContinuityPanel(
    state: KairosUiState,
    onResume: (StudyFocusTarget) -> Unit,
    onNotify: (String) -> Unit,
    paperId: String? = null,
    topicId: String? = null,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activeSessionId = state.focusState.sessionId
    val latest = remember(state.sessions, activeSessionId, paperId, topicId) {
        StudyContinuity.lastSession(state.sessions, activeSessionId, paperId, topicId)
    }
    val linkedPaper = state.subjectPapers.firstOrNull { it.paper.id == (paperId ?: latest?.subjectPaperId) }
    val linkedTopic = linkedPaper?.paper?.id?.let(state.topicsByPaper::get).orEmpty().firstOrNull {
        it.id == (topicId ?: latest?.topicId)
    }
    val lecture = remember(state.lectureSegments, latest?.id) {
        state.lectureSegments.filter { it.focusSessionId == latest?.id }.maxByOrNull { it.endedAtMs }
    }
    val bookmark = remember(state.localResources, linkedTopic?.id) {
        state.localResources.firstOrNull { it.topicId == linkedTopic?.id && it.webUrl != null }
    }
    val position = lecture?.let { item ->
        item.lastPositionMs.takeIf { it > 0 || it == 0L && item.startPositionMs != null }
    }
    val resolvedLecture by produceState<Pair<String, String>?>(null, lecture) {
        value = withContext(Dispatchers.IO) {
            lecture?.manualResourceUrl?.let(StudyContinuity::resourceUrl) ?: lecture?.let {
                val (url, verified) = LectureThumbnailStore.buildOpenUrl(
                    context, it.lectureKey, it.title, it.channelName, position ?: 0L
                )
                url.takeIf { verified }
            }
        }?.let { url -> lecture?.id?.let { it to url } }
    }
    val knownLectureUrl = resolvedLecture?.takeIf { it.first == lecture?.id }?.second
    val resource = knownLectureUrl ?: bookmark?.webUrl?.let(StudyContinuity::resourceUrl)
    val dateFormat = remember { DateTimeFormatter.ofPattern("MMM d, yyyy") }
    val zone = ZoneId.systemDefault()
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Kairos2Tokens.GraphitePanel, RoundedCornerShape(20.dp))
            .border(1.dp, Kairos2Tokens.Hairline, RoundedCornerShape(20.dp))
            .padding(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Continue studying",
                color = Kairos2Tokens.OffWhite,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            if (onDismiss != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Kairos2Tokens.GraphiteElevated)
                        .clickable(onClick = onDismiss)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Hide Continue studying",
                        tint = Kairos2Tokens.MutedGray,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        if (latest == null) {
            Text("No study sessions yet", color = Kairos2Tokens.MutedGray, fontSize = 13.sp)
        } else {
            val lastDate = Instant.ofEpochMilli(latest.endedAtMs).atZone(zone).format(dateFormat)
            Text(linkedTopic?.title ?: linkedPaper?.paper?.name ?: "General study", color = Kairos2Tokens.OffWhite)
            Text(
                "$lastDate · ${StudyDayCalculator.formatDurationHms(latest.activeStudyMs)} last session",
                color = Kairos2Tokens.MutedGray,
                fontSize = 12.sp
            )
        }
        if (linkedTopic != null) {
            val chapterSessions = remember(state.sessions, linkedTopic.id, activeSessionId) {
                state.sessions.filter { it.topicId == linkedTopic.id && it.id != activeSessionId }
            }
            val invested = chapterSessions.sumOf { it.activeStudyMs }
            val lastRevision = state.revisionBlocks.filter { it.topicId == linkedTopic.id && it.isCompleted }
                .maxOfOrNull { it.completedAtMs ?: it.updatedAtMs }
            val confidence = chapterSessions.filter { it.reflectionConfidence != null }.maxByOrNull { it.endedAtMs }
                ?.reflectionConfidence ?: linkedTopic.confidence
            val chapterStatus = when (linkedTopic.status) {
                TopicStatus.CONFIDENT, TopicStatus.REVISED -> "Completed"
                TopicStatus.LEARNING -> "In progress"
                else -> "Not started"
            }
            Text(
                "$chapterStatus · ${StudyDayCalculator.formatDurationHms(invested)} invested",
                color = Kairos2Tokens.MutedGray, fontSize = 12.sp
            )
            Text(
                "Last revision ${lastRevision?.let { Instant.ofEpochMilli(it).atZone(zone).format(dateFormat) } ?: "unrecorded"} · " +
                    when (confidence) {
                        ConfidenceRating.ROUGH -> "Need more practice"
                        ConfidenceRating.OKAY -> "Understood most"
                        ConfidenceRating.SOLID -> "Confident"
                        null -> "Confidence unanswered"
                    },
                color = Kairos2Tokens.MutedGray, fontSize = 12.sp
            )
        }
        if (lecture != null) {
            Text(
                "${lecture.title} · ${position?.let(StudyDayCalculator::formatDurationHms) ?: "Position unknown"}",
                color = Kairos2Tokens.MutedGray, fontSize = 12.sp
            )
        } else if (bookmark != null) {
            Text(bookmark.title, color = Kairos2Tokens.MutedGray, fontSize = 12.sp)
        }
        if (latest != null || linkedTopic != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    onResume(StudyFocusTarget(latest?.mode ?: FocusMode.NORMAL, linkedPaper?.paper?.id, linkedTopic?.id))
                }) { Text(if (latest == null) "Study this chapter" else "Resume") }
                if (resource != null) {
                    TextButton(onClick = {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(resource))) }
                            .onFailure { onNotify("No installed app can open this resource") }
                    }) { Text(if (knownLectureUrl == null) "Open bookmark" else "Open resource") }
                } else if (lecture != null) {
                    Text("Resource unavailable", color = Kairos2Tokens.MutedGray, fontSize = 12.sp,
                        modifier = Modifier.align(Alignment.CenterVertically))
                }
            }
        }
    }
}

@Composable
fun ResourceBookmarkDialog(
    state: KairosUiState,
    onDismiss: () -> Unit,
    onSave: (String?, String, String, String, String, Int?) -> Unit,
    existing: LocalResourceEntity? = null,
    initialUrl: String = "",
    initialTitle: String = "",
    initialPaperId: String? = null,
    initialTopicId: String? = null
) {
    var title by rememberSaveable { mutableStateOf(existing?.title ?: initialTitle) }
    var url by rememberSaveable { mutableStateOf(existing?.webUrl ?: initialUrl) }
    var paperId by rememberSaveable { mutableStateOf(existing?.subjectPaperId ?: initialPaperId) }
    var topicId by rememberSaveable { mutableStateOf(existing?.topicId ?: initialTopicId) }
    var paperMenu by remember { mutableStateOf(false) }
    var topicMenu by remember { mutableStateOf(false) }
    var addToPlan by rememberSaveable { mutableStateOf(false) }
    var minutes by rememberSaveable { mutableStateOf("15") }
    val papers = state.subjectPapers.filter { state.topicsByPaper[it.paper.id].orEmpty().isNotEmpty() }
    val paper = papers.firstOrNull { it.paper.id == paperId }
    val topics = paperId?.let(state.topicsByPaper::get).orEmpty()
    val topic = topics.firstOrNull { it.id == topicId }
    val validUrl = StudyContinuity.resourceUrl(url)
    val planMinutes = minutes.toIntOrNull()?.takeIf { it in 5..180 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Save chapter bookmark" else "Edit chapter bookmark") },
        text = {
            Column(
                Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(title, { title = it.take(240) }, label = { Text("Title") }, singleLine = true)
                OutlinedTextField(url, { url = it.take(4096) }, label = { Text("HTTP or HTTPS link") },
                    singleLine = true, isError = url.isNotBlank() && validUrl == null)
                if (papers.isEmpty()) Text("Add a chapter in Exams before saving a bookmark.")
                else {
                    TextButton(onClick = { paperMenu = true }) { Text(paper?.paper?.name ?: "Choose subject") }
                    DropdownMenu(expanded = paperMenu, onDismissRequest = { paperMenu = false }) {
                        papers.forEach { item ->
                            DropdownMenuItem(text = { Text("${item.examGroupTitle} · ${item.paper.name}") }, onClick = {
                                paperId = item.paper.id
                                topicId = null
                                paperMenu = false
                            })
                        }
                    }
                    TextButton(enabled = paper != null, onClick = { topicMenu = true }) { Text(topic?.title ?: "Choose chapter") }
                    DropdownMenu(expanded = topicMenu, onDismissRequest = { topicMenu = false }) {
                        topics.forEach { item ->
                            DropdownMenuItem(text = { Text(item.title) }, onClick = {
                                topicId = item.id
                                topicMenu = false
                            })
                        }
                    }
                }
                if (existing == null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = addToPlan, onCheckedChange = { addToPlan = it })
                        Text("Add to today’s study plan")
                    }
                    if (addToPlan) {
                        OutlinedTextField(minutes, { minutes = it.filter(Char::isDigit).take(3) },
                            label = { Text("Estimated minutes (5–180)") }, singleLine = true, isError = planMinutes == null)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank() && validUrl != null && topic != null && paper != null &&
                    (!addToPlan || planMinutes != null),
                onClick = {
                    if (validUrl != null && paper != null && topic != null) {
                        onSave(existing?.id, paper.paper.id, topic.id, title.trim(), validUrl, planMinutes.takeIf { addToPlan })
                        onDismiss()
                    }
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
