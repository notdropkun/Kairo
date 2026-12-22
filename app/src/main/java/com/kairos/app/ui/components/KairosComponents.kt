package com.kairos.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairos.app.domain.StarTier
import com.kairos.app.domain.StudyDayCalculator
import com.kairos.app.ui.SubjectPaperSummary
import com.kairos.app.ui.bits.kairosGlassCard
import com.kairos.app.ui.theme.LocalKairosColors

@Composable
fun StudyStarBadge(
    tier: StarTier,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp
) {
    val colors = LocalKairosColors.current
    if (tier == StarTier.NONE) return

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val cx = w / 2f
        val cy = this.size.height / 2f

        when (tier) {
            StarTier.SPARK -> {
                drawCircle(color = colors.accent.copy(alpha = 0.78f), radius = w * 0.18f, center = Offset(cx, cy))
            }
            StarTier.ONE_STAR -> {
                drawFourPointStar(cx, cy, w * 0.36f, colors.accent)
            }
            StarTier.TWO_STARS -> {
                drawFourPointStar(cx, cy, w * 0.42f, colors.gold.copy(alpha = 0.9f))
            }
            StarTier.GOLD_GLOW -> {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(colors.gold.copy(alpha = 0.45f), Color.Transparent),
                        center = Offset(cx, cy),
                        radius = w * 0.56f
                    ),
                    radius = w * 0.56f,
                    center = Offset(cx, cy)
                )
                drawFourPointStar(cx, cy, w * 0.46f, colors.gold)
            }
            StarTier.NONE -> Unit
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFourPointStar(
    cx: Float,
    cy: Float,
    radius: Float,
    color: Color
) {
    val inner = radius * 0.34f
    val path = Path().apply {
        moveTo(cx, cy - radius)
        lineTo(cx + inner, cy - inner)
        lineTo(cx + radius, cy)
        lineTo(cx + inner, cy + inner)
        lineTo(cx, cy + radius)
        lineTo(cx - inner, cy + inner)
        lineTo(cx - radius, cy)
        lineTo(cx - inner, cy - inner)
        close()
    }
    drawPath(path = path, color = color)
}

@Composable
fun ExamCountdownCard(
    summary: SubjectPaperSummary,
    modifier: Modifier = Modifier
) {
    val colors = LocalKairosColors.current
    val days = summary.daysRemaining
    val countdownLabel = when {
        days < 0L -> "Passed"
        days == 0L -> "Today"
        days == 1L -> "1d left"
        else -> "${days}d left"
    }
    val examColor = Color(summary.examColorHex)
    val urgencyColor = when {
        days in 0..3 -> colors.danger
        else -> examColor
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .kairosGlassCard(cornerRadius = 18.dp, tintColor = examColor)
            .padding(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = summary.paper.name,
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${summary.examGroupTitle} • ${StudyDayCalculator.formatMinutesCompact(summary.studiedMinutes)} studied",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(urgencyColor.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = countdownLabel,
                    color = urgencyColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (summary.totalTopics > 0) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                LinearProgressIndicator(
                    progress = { summary.syllabusProgress },
                    modifier = Modifier
                        .weight(1f)
                        .height(5.dp)
                        .clip(CircleShape),
                    color = urgencyColor,
                    trackColor = colors.surfaceElevated
                )
                Text(
                    text = "${summary.completedTopics}/${summary.totalTopics}",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
