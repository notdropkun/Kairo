package com.kairos.app.ui.screens

import android.app.TimePickerDialog
import android.content.DialogInterface
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairos.app.focus.StudyMethod
import com.kairos.app.ui.kairos2.Kairos2Tokens
import com.kairos.app.ui.theme.LocalKairosColors
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
internal fun StudyPresetsScreen(
    contentPadding: PaddingValues,
    reminderTime: LocalTime?,
    onBack: () -> Unit,
    onReminderTimeChanged: (LocalTime?) -> Unit,
    onStart: (StudyMethod) -> Unit
) {
    val colors = LocalKairosColors.current
    var selected by rememberSaveable { mutableStateOf(StudyMethod.FIVE_MINUTE_START) }

    Box(
        modifier = Modifier.fillMaxSize().consumeWindowInsets(contentPadding),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(contentPadding)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to focus", tint = colors.textPrimary)
                }
                Text("Presets", style = MaterialTheme.typography.headlineSmall, color = colors.textPrimary)
            }
            Column(
                Modifier.selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudyPresetRow("5 min start", "Pick one small task.", selected == StudyMethod.FIVE_MINUTE_START) {
                    selected = StudyMethod.FIVE_MINUTE_START
                }
                StudyPresetRow("53/17", "53 min focus, 17 min break.", selected == StudyMethod.FOCUS_53_17) {
                    selected = StudyMethod.FOCUS_53_17
                }
            }
            StudyMethodButton("Start") { onStart(selected) }
            StudyReminderButton(reminderTime, onReminderTimeChanged)
        }
    }
}

@Composable
private fun StudyPresetRow(title: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalKairosColors.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(shape)
            .background(if (selected) colors.accentSoft else colors.surface)
            .border(1.dp, if (selected) colors.accent else colors.border, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
        }
    }
}

@Composable
private fun StudyReminderButton(
    reminderTime: LocalTime?,
    onReminderTimeChanged: (LocalTime?) -> Unit
) {
    val context = LocalContext.current
    val colors = LocalKairosColors.current
    val use24HourTime = DateFormat.is24HourFormat(context)
    val locale = LocalConfiguration.current.locales[0]
    val pattern = DateFormat.getBestDateTimePattern(locale, if (use24HourTime) "Hm" else "hm")
    val format = DateTimeFormatter.ofPattern(pattern, locale)

    TextButton(
        modifier = Modifier.heightIn(min = 48.dp),
        onClick = {
            val initialTime = reminderTime ?: LocalTime.now()
            val dialog = TimePickerDialog(context, { _, hour, minute ->
                onReminderTimeChanged(LocalTime.of(hour, minute))
            }, initialTime.hour, initialTime.minute, use24HourTime)
            dialog.setTitle("Daily study reminder")
            if (reminderTime != null) {
                dialog.setButton(DialogInterface.BUTTON_NEUTRAL, "Turn off") { _, _ -> onReminderTimeChanged(null) }
            }
            dialog.show()
        }
    ) {
        Text(reminderTime?.let { "Daily reminder around ${it.format(format)}" } ?: "Set a daily reminder",
            color = colors.accent)
    }
}

@Composable
internal fun StudyMethodChoice(
    title: String,
    description: String,
    continueLabel: String,
    onContinue: () -> Unit,
    onFinish: () -> Unit
) {
    StudyMethodPanel {
        StudyMethodHeading(title)
        StudyMethodDescription(description)
        StudyMethodButton(continueLabel, onContinue)
        OutlinedButton(onClick = onFinish, modifier = Modifier.fillMaxWidth()) {
            Text("Finish for now", color = Kairos2Tokens.OffWhite)
        }
    }
}

@Composable
private fun StudyMethodPanel(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
            .background(Kairos2Tokens.GraphitePanel, shape)
            .border(1.dp, Kairos2Tokens.FolderOutline, shape)
            .padding(16.dp),
        content = content
    )
}

@Composable
private fun StudyMethodHeading(text: String) {
    Text(text, color = Kairos2Tokens.OffWhite, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun StudyMethodDescription(text: String) {
    Text(text, color = Kairos2Tokens.MutedGray, fontSize = 14.sp)
}

@Composable
private fun StudyMethodButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Kairos2Tokens.Sapphire, contentColor = Kairos2Tokens.Graphite)
    ) {
        Text(text)
    }
}
