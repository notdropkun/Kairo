package com.kairos.app.ui.bits

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairos.app.ui.theme.LocalKairosColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 1. SpringCheck: Animated spring-overshoot checkbox with stroke path tick.
 */
@Composable
fun SpringCheck(
    checked: Boolean,
    onToggle: () -> Unit,
    accentColor: Color? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalKairosColors.current
    val haptic = LocalHapticFeedback.current
    val resolvedAccent = accentColor ?: colors.accent

    val popScale by animateFloatAsState(
        targetValue = if (checked) 1f else 0.92f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 520f),
        label = "checkScale"
    )
    val checkProgress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "checkStroke"
    )
    val fillCol by animateColorAsState(
        targetValue = if (checked) resolvedAccent else Color.Transparent,
        animationSpec = tween(180),
        label = "checkFill"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(26.dp)
            .graphicsLayer {
                scaleX = popScale
                scaleY = popScale
            }
            .clip(RoundedCornerShape(8.dp))
            .background(fillCol)
            .border(
                width = 1.6.dp,
                color = if (checked) resolvedAccent else colors.border,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggle()
            }
    ) {
        if (checkProgress > 0.01f) {
            Canvas(modifier = Modifier.size(14.dp)) {
                val full = Path().apply {
                    moveTo(size.width * 0.16f, size.height * 0.54f)
                    lineTo(size.width * 0.42f, size.height * 0.78f)
                    lineTo(size.width * 0.86f, size.height * 0.24f)
                }
                val pm = PathMeasure()
                pm.setPath(full, false)
                val seg = Path()
                pm.getSegment(0f, pm.length * checkProgress, seg, true)
                drawPath(
                    path = seg,
                    color = colors.onAccent,
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
    }
}

/**
 * 2. GlideSelect / RubberSegment: Sliding capsule selector with rubbery spring stretch.
 */
@Composable
fun GlideSelect(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val colors = LocalKairosColors.current
    val haptic = LocalHapticFeedback.current
    val safeIdx = selectedIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0))

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(999.dp))
            .padding(4.dp)
    ) {
        val segWidth = maxWidth / options.size.coerceAtLeast(1)
        val xOffset by animateDpAsState(
            targetValue = segWidth * safeIdx,
            animationSpec = spring(dampingRatio = 0.66f, stiffness = 420f),
            label = "glideX"
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(xOffset.roundToPx(), 0) }
                .width(segWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(999.dp))
                .background(colors.accentSoft)
                .border(1.dp, colors.accent.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
        )

        Row(modifier = Modifier.fillMaxSize()) {
            options.forEachIndexed { idx, label ->
                val isSel = idx == safeIdx
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(enabled = enabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(idx)
                        }
                ) {
                    Text(
                        text = label,
                        color = if (isSel) colors.accent else colors.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * 3. JellyRadio: Bouncy squash-and-stretch radio options for Confidence & Accents.
 */
@Composable
fun JellyRadioRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKairosColors.current
    val haptic = LocalHapticFeedback.current

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            val jellyScale by animateFloatAsState(
                targetValue = if (selected) 1.04f else 0.96f,
                animationSpec = spring(dampingRatio = 0.38f, stiffness = 460f),
                label = "jelly_$idx"
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .graphicsLayer {
                        scaleX = jellyScale
                        scaleY = if (selected) 0.97f else 1f
                    }
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (selected) colors.accentSoft else colors.surfaceElevated)
                    .border(
                        width = 1.2.dp,
                        color = if (selected) colors.accent else colors.border,
                        shape = RoundedCornerShape(14.dp)
                    )
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(idx)
                    }
            ) {
                Text(
                    text = label,
                    color = if (selected) colors.accent else colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                )
            }
        }
    }
}

/**
 * 4. CometDial: Rotary tick-ring dial with a glowing comet head and trail.
 */
@Composable
fun CometDial(
    value: Int,
    range: IntRange,
    unitSuffix: String,
    label: String,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKairosColors.current
    val haptic = LocalHapticFeedback.current
    val span = (range.last - range.first).coerceAtLeast(1)
    val fraction = ((value - range.first).toFloat() / span.toFloat()).coerceIn(0f, 1f)
    val animFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 320f),
        label = "cometFrac"
    )
    var lastHapticVal by remember { mutableIntStateOf(value) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(164.dp)
                .pointerInput(range) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val dx = change.position.x - cx
                        val dy = change.position.y - cy
                        var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                        if (deg < 0f) deg += 360f
                        val mapped = ((deg / 360f) * span + range.first).roundToInt().coerceIn(range)
                        if (mapped != lastHapticVal) {
                            lastHapticVal = mapped
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onValueChange(mapped)
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val r = size.minDimension * 0.42f

                // Tick ring
                val ticks = 36
                for (i in 0 until ticks) {
                    val tFrac = i / ticks.toFloat()
                    val rad = (tFrac * 2f * PI - PI / 2f)
                    val inner = if (i % 3 == 0) r - 8.dp.toPx() else r - 4.dp.toPx()
                    val sx = cx + inner * cos(rad).toFloat()
                    val sy = cy + inner * sin(rad).toFloat()
                    val ex = cx + r * cos(rad).toFloat()
                    val ey = cy + r * sin(rad).toFloat()
                    val lit = tFrac <= animFraction
                    drawLine(
                        color = if (lit) colors.accent else colors.border.copy(alpha = 0.5f),
                        start = Offset(sx, sy),
                        end = Offset(ex, ey),
                        strokeWidth = if (i % 3 == 0) 2.2.dp.toPx() else 1.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Comet trail arc
                val sweep = 360f * animFraction
                drawArc(
                    brush = Brush.sweepGradient(
                        0.0f to colors.accent.copy(alpha = 0.08f),
                        (animFraction * 0.85f).coerceIn(0.05f, 0.99f) to colors.accent,
                        1.0f to colors.gold
                    ),
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(cx - r, cy - r),
                    size = androidx.compose.ui.geometry.Size(r * 2f, r * 2f),
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                )

                // Glowing comet head
                val headRad = (animFraction * 2f * PI - PI / 2f)
                val hx = cx + r * cos(headRad).toFloat()
                val hy = cy + r * sin(headRad).toFloat()
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(colors.gold, colors.accent.copy(alpha = 0.4f), Color.Transparent),
                        center = Offset(hx, hy),
                        radius = 14.dp.toPx()
                    ),
                    radius = 14.dp.toPx(),
                    center = Offset(hx, hy)
                )
                drawCircle(color = Color.White, radius = 4.5.dp.toPx(), center = Offset(hx, hy))
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "$value$unitSuffix",
                    color = colors.textPrimary,
                    style = TextStyle(
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        fontFeatureSettings = "tnum"
                    )
                )
                Text(text = label, color = colors.textSecondary, fontSize = 11.sp)
            }
        }
    }
}

/**
 * 5. PeakRating: Wave-lift 5-star rating for Subject & Chapter mastery.
 */
@Composable
fun PeakRating(
    rating: Int,
    onRate: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKairosColors.current
    val haptic = LocalHapticFeedback.current
    var hoveredIdx by remember { mutableIntStateOf(-1) }

    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.pointerInput(Unit) {
            detectDragGestures(
                onDragEnd = {
                    if (hoveredIdx in 1..5) onRate(hoveredIdx)
                    hoveredIdx = -1
                },
                onDragCancel = { hoveredIdx = -1 }
            ) { change, _ ->
                val starIdx = ((change.position.x / size.width.coerceAtLeast(1)) * 5f).toInt().coerceIn(0, 4) + 1
                if (starIdx != hoveredIdx) {
                    hoveredIdx = starIdx
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
        }
    ) {
        val activeDisplay = if (hoveredIdx > 0) hoveredIdx else rating
        for (star in 1..5) {
            val isLit = star <= activeDisplay
            val lift by animateFloatAsState(
                targetValue = when {
                    hoveredIdx == star -> -6f
                    hoveredIdx > 0 && kotlin.math.abs(hoveredIdx - star) == 1 -> -3f
                    else -> 0f
                },
                animationSpec = spring(dampingRatio = 0.5f, stiffness = 480f),
                label = "peak_$star"
            )
            val scale by animateFloatAsState(
                targetValue = if (hoveredIdx == star) 1.22f else 1f,
                animationSpec = spring(dampingRatio = 0.5f, stiffness = 480f),
                label = "peakScale_$star"
            )
            Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = "Mastery $star",
                tint = if (isLit) colors.gold else colors.border,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer {
                        translationY = lift
                        scaleX = scale
                        scaleY = scale
                    }
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onRate(star)
                    }
            )
        }
    }
}

/**
 * 6. FuseButton: Press-and-hold tactile button with animated burning fuse progress fill.
 */
@Composable
fun FuseButton(
    label: String,
    holdingLabel: String = "Keep holding…",
    holdDurationMs: Int = 900,
    tint: Color? = null,
    onTriggered: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKairosColors.current
    val haptic = LocalHapticFeedback.current
    val resolvedTint = tint ?: colors.danger
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var isHolding by remember { mutableStateOf(false) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(resolvedTint.copy(alpha = 0.12f))
            .border(1.dp, resolvedTint.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .pointerInput(holdDurationMs) {
                detectTapGestures(
                    onPress = {
                        isHolding = true
                        val job = scope.launch {
                            progress.animateTo(1f, tween(holdDurationMs, easing = LinearEasing))
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onTriggered()
                            progress.snapTo(0f)
                            isHolding = false
                        }
                        tryAwaitRelease()
                        if (job.isActive) {
                            job.cancel()
                            isHolding = false
                            scope.launch { progress.animateTo(0f, tween(180)) }
                        }
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val fillW = size.width * progress.value
            if (fillW > 0f) {
                drawRect(
                    color = resolvedTint.copy(alpha = 0.34f),
                    size = androidx.compose.ui.geometry.Size(fillW, size.height)
                )
                // Burning fuse spark at leading edge
                drawCircle(
                    color = colors.gold,
                    radius = 5.dp.toPx(),
                    center = Offset(fillW, size.height / 2f)
                )
            }
        }
        Text(
            text = if (isHolding) holdingLabel else label,
            color = resolvedTint,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/**
 * 7. BellToggle: Animated ringing bell capsule toggle.
 */
@Composable
fun BellToggle(
    enabled: Boolean,
    labelOn: String = "Alerts On",
    labelOff: String = "Muted",
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKairosColors.current
    val haptic = LocalHapticFeedback.current
    val bellRot = remember { Animatable(0f) }

    LaunchedEffect(enabled) {
        if (enabled) {
            listOf(18f, -15f, 10f, -6f, 0f).forEach { deg ->
                bellRot.animateTo(deg, tween(70))
            }
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (enabled) colors.accentSoft else colors.surfaceElevated)
            .border(
                1.dp,
                if (enabled) colors.accent.copy(alpha = 0.45f) else colors.border,
                RoundedCornerShape(999.dp)
            )
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggle()
            }
            .padding(horizontal = 14.dp, vertical = 9.dp)
    ) {
        Icon(
            imageVector = if (enabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
            contentDescription = null,
            tint = if (enabled) colors.accent else colors.textSecondary,
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer { rotationZ = bellRot.value }
        )
        AnimatedContent(
            targetState = enabled,
            transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
            label = "bellText"
        ) { on ->
            Text(
                text = if (on) labelOn else labelOff,
                color = if (on) colors.accent else colors.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

/**
 * 8. StatusMark: Animated status pulse chip.
 */
@Composable
fun StatusMark(
    label: String,
    color: Color,
    pulsing: Boolean = true,
    modifier: Modifier = Modifier
) {
    val colors = LocalKairosColors.current
    val inf = rememberInfiniteTransition(label = "statusMark")
    val pulse by inf.animateFloat(
        initialValue = 0.6f,
        targetValue = 1.4f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "pulse"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(10.dp)) {
            if (pulsing) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .graphicsLayer {
                            scaleX = pulse
                            scaleY = pulse
                            alpha = 0.35f
                        }
                        .clip(CircleShape)
                        .background(color)
                )
            }
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
        Text(text = label, color = colors.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * 9. ThoughtLine: Collapsible live-capture reasoning/status trace bar.
 */
@Composable
fun ThoughtLine(
    title: String,
    detail: String?,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalKairosColors.current
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
            .clickable(enabled = !detail.isNullOrBlank()) { expanded = !expanded }
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatusMark(
                label = if (active) "Live" else "Ready",
                color = if (active) colors.emerald else colors.accent,
                pulsing = active
            )
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        AnimatedVisibility(visible = expanded && !detail.isNullOrBlank()) {
            Text(
                text = detail.orEmpty(),
                color = colors.textSecondary,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

/**
 * 10. SwipeToast: Liquid Glass swipe-to-dismiss top feedback toast.
 */
@Composable
fun SwipeToast(
    message: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKairosColors.current
    var dragY by remember(message) { mutableFloatStateOf(0f) }

    LaunchedEffect(message) {
        if (message != null) {
            delay(2800L)
            onDismiss()
        }
    }

    AnimatedVisibility(
        visible = message != null,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .offset { IntOffset(0, dragY.roundToInt().coerceAtMost(0)) }
                .liquidGlassSurface(shape = RoundedCornerShape(999.dp), variant = GlassVariant.REGULAR)
                .pointerInput(message) {
                    detectDragGestures(
                        onDragEnd = {
                            if (dragY < -40f) onDismiss() else dragY = 0f
                        }
                    ) { _, dragAmount ->
                        dragY += dragAmount.y
                    }
                }
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(colors.emerald)
            )
            Text(
                text = message.orEmpty(),
                color = colors.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

/**
 * 11. ScrubField: Horizontal drag-to-scrub numeric slider for goals & targets.
 */
@Composable
fun ScrubField(
    label: String,
    value: Int,
    range: IntRange,
    step: Int = 30,
    displayFormatter: (Int) -> String,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKairosColors.current
    val haptic = LocalHapticFeedback.current
    val frac = ((value - range.first).toFloat() / (range.last - range.first).coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    var lastTick by remember { mutableIntStateOf(value) }

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(label, color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(
                text = displayFormatter(value),
                color = colors.accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surfaceElevated)
                .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                .pointerInput(range, step) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val nx = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val raw = (range.first + nx * (range.last - range.first)).roundToInt()
                        val snapped = ((raw / step) * step).coerceIn(range)
                        if (snapped != lastTick) {
                            lastTick = snapped
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onValueChange(snapped)
                        }
                    }
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(frac)
                    .fillMaxHeight()
                    .background(colors.accentSoft)
            )
            Text(
                text = "← Drag to scrub →",
                color = colors.textSecondary,
                fontSize = 11.sp,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

/**
 * 12. VoicePill: Animated equalizer waveform pill for notes / audio focus feedback.
 */
@Composable
fun VoicePill(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKairosColors.current
    val inf = rememberInfiniteTransition(label = "voiceEq")
    val wave by inf.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "eqPhase"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) colors.accentSoft else colors.surfaceElevated)
            .border(1.dp, if (active) colors.accent else colors.border, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.5.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.height(14.dp)
        ) {
            for (i in 0 until 4) {
                val hFrac = if (active) (0.35f + 0.65f * kotlin.math.abs(sin(wave + i * 1.1f))) else 0.35f
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .fillMaxHeight(hFrac)
                        .clip(CircleShape)
                        .background(if (active) colors.accent else colors.textSecondary)
                )
            }
        }
        Text(
            text = label,
            color = if (active) colors.accent else colors.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * 13. CodeSlots: Segmented spring PIN / OTP slot input (Focus Strict Lock / Sync Code).
 */
@Composable
fun CodeSlots(
    code: String,
    length: Int = 4,
    onCodeChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKairosColors.current
    BasicTextField(
        value = code,
        onValueChange = { incoming ->
            val clean = incoming.filter { it.isDigit() }.take(length)
            onCodeChange(clean)
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        decorationBox = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = modifier
            ) {
                for (i in 0 until length) {
                    val ch = code.getOrNull(i)
                    val isFocused = i == code.length.coerceAtMost(length - 1)
                    val popScale by animateFloatAsState(
                        targetValue = if (ch != null) 1.04f else 1f,
                        animationSpec = spring(dampingRatio = 0.45f, stiffness = 500f),
                        label = "slot_$i"
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(width = 48.dp, height = 54.dp)
                            .graphicsLayer {
                                scaleX = popScale
                                scaleY = popScale
                            }
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (ch != null) colors.accentSoft else colors.surfaceElevated)
                            .border(
                                width = if (isFocused || ch != null) 1.5.dp else 1.dp,
                                color = if (isFocused || ch != null) colors.accent else colors.border,
                                shape = RoundedCornerShape(14.dp)
                            )
                    ) {
                        Text(
                            text = ch?.toString() ?: "",
                            color = colors.textPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    )
}
