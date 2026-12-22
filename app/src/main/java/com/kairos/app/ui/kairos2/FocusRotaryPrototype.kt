package com.kairos.app.ui.kairos2

import com.kairos.app.ui.voice.KaiTourStop
import com.kairos.app.ui.voice.kaiTourAnchor
import com.kairos.app.ui.theme.LocalKairosColors
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

object FocusRotaryMath {
    const val ARC_START_DEG = 135f // 225deg math angle / 135deg screen clockwise from 3-o'clock -> bottom-left to bottom-right 270 sweep
    const val ARC_SWEEP_DEG = 270f

    fun unwrapDeltaDeg(newAngleDeg: Float, lastAngleDeg: Float): Float {
        return ((newAngleDeg - lastAngleDeg + 540f) % 360f) - 180f
    }

    fun arcFractionForMinutes(minutes: Int, maxMinutes: Int): Float =
        (minutes.toFloat() / maxMinutes.toFloat()).coerceIn(0f, 1f)

    fun minutesForArcFraction(fraction: Float, maxMinutes: Int): Int =
        (fraction.coerceIn(0f, 1f) * maxMinutes).roundToInt().coerceIn(0, maxMinutes)

    fun formatDialTime(minutes: Int): String {
        val safe = minutes.coerceAtLeast(0)
        return if (safe >= 60) {
            val h = safe / 60
            val m = safe % 60
            "%d:%02d:00".format(h, m)
        } else {
            "%02d:00".format(safe)
        }
    }
}

/**
 * Spec §5: Focus V4 Rotary 0–120m (expandable to 3h / 180m) + 2s horizontal Hold to Focus
 * with smooth reverse on early release and accessible direct/keyboard controls.
 */
@Composable
fun FocusRotaryV4Prototype(
    initialMinutes: Int = 25,
    onTickNotch: () -> Unit,
    onHoldFocusStart: (minutes: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var maxMinutes by remember { mutableIntStateOf(120) }
    var selectedMinutes by remember { mutableIntStateOf(initialMinutes.coerceIn(0, 120)) }
    var isDragging by remember { mutableStateOf(false) }
    var showExpand3h by remember { mutableStateOf(false) }

    var lastPointerAngle by remember { mutableFloatStateOf(0f) }
    var currentArcDeg by remember(selectedMinutes, maxMinutes) {
        mutableFloatStateOf(FocusRotaryMath.arcFractionForMinutes(selectedMinutes, maxMinutes) * 270f)
    }

    val holdProgress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    val updateMinutes: (Int) -> Unit = { next ->
        val clamped = next.coerceIn(0, maxMinutes)
        if (clamped != selectedMinutes) {
            selectedMinutes = clamped
            onTickNotch()
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    val step = if (event.isShiftPressed) 5 else 1
                    when (event.key) {
                        Key.DirectionRight, Key.DirectionUp -> {
                            updateMinutes(selectedMinutes + step)
                            showExpand3h = selectedMinutes == 120 && maxMinutes == 120
                            true
                        }
                        Key.DirectionLeft, Key.DirectionDown -> {
                            updateMinutes(selectedMinutes - step)
                            showExpand3h = selectedMinutes == 120 && maxMinutes == 120
                            true
                        }
                        Key.MoveHome -> {
                            updateMinutes(0)
                            showExpand3h = false
                            true
                        }
                        Key.MoveEnd -> {
                            updateMinutes(maxMinutes)
                            showExpand3h = selectedMinutes == 120 && maxMinutes == 120
                            true
                        }
                        else -> false
                    }
                } else false
            }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(300.dp)
                .pointerInput(maxMinutes) {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    val minRingPx = 78.dp.toPx()
                    detectDragGestures(
                        onDragStart = { start ->
                            val dx = start.x - cx
                            val dy = start.y - cy
                            if (hypot(dx, dy) >= minRingPx) {
                                isDragging = true
                                showExpand3h = false
                                lastPointerAngle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                                currentArcDeg = FocusRotaryMath.arcFractionForMinutes(selectedMinutes, maxMinutes) * 270f
                            }
                        },
                        onDrag = { change, _ ->
                            if (!isDragging) return@detectDragGestures
                            val dx = change.position.x - cx
                            val dy = change.position.y - cy
                            val angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                            val delta = FocusRotaryMath.unwrapDeltaDeg(angle, lastPointerAngle)
                            lastPointerAngle = angle
                            currentArcDeg = (currentArcDeg + delta).coerceIn(0f, 270f)
                            val newMin = FocusRotaryMath.minutesForArcFraction(currentArcDeg / 270f, maxMinutes)
                            updateMinutes(newMin)
                        },
                        onDragEnd = {
                            isDragging = false
                            showExpand3h = selectedMinutes == 120 && maxMinutes == 120
                        },
                        onDragCancel = {
                            isDragging = false
                            showExpand3h = selectedMinutes == 120 && maxMinutes == 120
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width * 0.5f, size.height * 0.5f)
                val ringR = 122.dp.toPx()
                val arcFrac = FocusRotaryMath.arcFractionForMinutes(selectedMinutes, maxMinutes)
                val sweepDeg = arcFrac * 270f

                // Outer bevel track
                drawArc(
                    color = Color(0xFF1D222D),
                    startAngle = FocusRotaryMath.ARC_START_DEG,
                    sweepAngle = 270f,
                    useCenter = false,
                    topLeft = Offset(center.x - ringR, center.y - ringR),
                    size = Size(ringR * 2f, ringR * 2f),
                    style = Stroke(width = 16.dp.toPx(), cap = StrokeCap.Round)
                )

                // Active sapphire/amethyst progress arc
                if (sweepDeg > 0.5f) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(Kairos2Tokens.Sapphire, Kairos2Tokens.Amethyst, Kairos2Tokens.Sapphire),
                            center = center
                        ),
                        startAngle = FocusRotaryMath.ARC_START_DEG,
                        sweepAngle = sweepDeg,
                        useCenter = false,
                        topLeft = Offset(center.x - ringR, center.y - ringR),
                        size = Size(ringR * 2f, ringR * 2f),
                        style = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // 61 precision tick marks
                for (i in 0..60) {
                    val deg = FocusRotaryMath.ARC_START_DEG + (i / 60f) * 270f
                    val rad = Math.toRadians(deg.toDouble())
                    val isMajor = i % 10 == 0
                    val inner = ringR - if (isMajor) 22.dp.toPx() else 16.dp.toPx()
                    val outer = ringR - 11.dp.toPx()
                    val lit = (i / 60f) <= arcFrac + 0.001f
                    drawLine(
                        color = if (lit) Kairos2Tokens.Sapphire else Color(0xFF3E4759),
                        start = Offset(center.x + (cos(rad) * inner).toFloat(), center.y + (sin(rad) * inner).toFloat()),
                        end = Offset(center.x + (cos(rad) * outer).toFloat(), center.y + (sin(rad) * outer).toFloat()),
                        strokeWidth = if (isMajor) 2.dp.toPx() else 1.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Metallic grooved rotary grip
                val gripDeg = FocusRotaryMath.ARC_START_DEG + sweepDeg
                val gripRad = Math.toRadians(gripDeg.toDouble())
                val gripCenter = Offset(
                    center.x + (cos(gripRad) * ringR).toFloat(),
                    center.y + (sin(gripRad) * ringR).toFloat()
                )
                rotate(degrees = gripDeg + 90f, pivot = gripCenter) {
                    val gw = 20.dp.toPx()
                    val gh = 31.dp.toPx()
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            listOf(Kairos2Tokens.TitaniumLight, Kairos2Tokens.TitaniumMid, Kairos2Tokens.TitaniumDark),
                            startY = gripCenter.y - gh * 0.5f,
                            endY = gripCenter.y + gh * 0.5f
                        ),
                        topLeft = Offset(gripCenter.x - gw * 0.5f, gripCenter.y - gh * 0.5f),
                        size = Size(gw, gh),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                    // Grooved center rib
                    drawLine(
                        color = Kairos2Tokens.Sapphire,
                        start = Offset(gripCenter.x, gripCenter.y - gh * 0.25f),
                        end = Offset(gripCenter.x, gripCenter.y + gh * 0.25f),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = FocusRotaryMath.formatDialTime(selectedMinutes),
                    color = Kairos2Tokens.OffWhite,
                    fontFamily = Kairos2Tokens.SpaceMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (selectedMinutes >= 60) 32.sp else 40.sp
                )
                Text(
                    text = if (maxMinutes == 180) "EXTENDED 3H SCALE" else "ROTATE RING 0–120M",
                    color = Kairos2Tokens.MutedGray,
                    fontFamily = Kairos2Tokens.SpaceMonoFamily,
                    fontSize = 10.sp
                )
            }
        }

        AnimatedVisibility(visible = showExpand3h && maxMinutes == 120) {
            Box(
                modifier = Modifier
                    .padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Kairos2Tokens.Sapphire.copy(alpha = 0.14f))
                    .border(1.dp, Kairos2Tokens.Sapphire.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    .clickable {
                        maxMinutes = 180
                        showExpand3h = false
                    }
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "Expand to 3h",
                    color = Kairos2Tokens.Sapphire,
                    fontFamily = Kairos2Tokens.SpaceMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }
        }

        // Spec §5: 2-second left-to-right Hold to Focus, smoothly reverses on early release
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Kairos2Tokens.GraphitePanel)
                .border(1.dp, Kairos2Tokens.ClearGlassRim.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                .pointerInput(selectedMinutes) {
                    detectTapGestures(
                        onPress = {
                            val job = scope.launch {
                                val remaining = (1f - holdProgress.value).coerceAtLeast(0.01f)
                                holdProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween((2000f * remaining).roundToInt(), easing = LinearEasing)
                                )
                                if (holdProgress.value >= 0.99f) {
                                    onHoldFocusStart(selectedMinutes)
                                    holdProgress.snapTo(0f)
                                }
                            }
                            val released = tryAwaitRelease()
                            if (released && holdProgress.value < 0.99f) {
                                job.cancel()
                                scope.launch {
                                    holdProgress.animateTo(
                                        targetValue = 0f,
                                        animationSpec = tween(260)
                                    )
                                }
                            }
                        }
                    )
                }
                .semantics { contentDescription = "Hold 2 seconds to start focus" }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(holdProgress.value)
                    .fillMaxHeight()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Kairos2Tokens.Sapphire.copy(alpha = 0.42f),
                                Kairos2Tokens.Amethyst.copy(alpha = 0.38f)
                            )
                        )
                    )
            )
            Text(
                text = if (holdProgress.value > 0.02f) "HOLDING ${(holdProgress.value * 100).roundToInt()}%" else "HOLD 2S TO FOCUS",
                color = Kairos2Tokens.OffWhite,
                fontFamily = Kairos2Tokens.SpaceMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        Spacer(Modifier.height(8.dp))

        // Accessible fallback controls (-5m / +5m / Direct Start)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("-5m" to -5, "+5m" to 5).forEach { (label, delta) ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Kairos2Tokens.GraphiteElevated)
                        .border(1.dp, Kairos2Tokens.FolderOutline.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .clickable {
                            updateMinutes(selectedMinutes + delta)
                            showExpand3h = selectedMinutes == 120 && maxMinutes == 120
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(label, color = Kairos2Tokens.OffWhite, fontFamily = Kairos2Tokens.SpaceMonoFamily, fontSize = 11.sp)
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Kairos2Tokens.Sapphire.copy(alpha = 0.16f))
                    .border(1.dp, Kairos2Tokens.Sapphire.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button) { onHoldFocusStart(selectedMinutes) }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text("Start Now", color = Kairos2Tokens.Sapphire, fontFamily = Kairos2Tokens.SpaceMonoFamily, fontSize = 11.sp)
            }
        }
    }
}

/**
 * Spec §5: Production Focus V4 Chronograph supporting both:
 * - Idle rotary dial (0–120m -> Expand to 3h, Open Timer toggle, 2s horizontal hold + reverse, Notch SFX)
 * - Running session state (smooth retreat along active ring, Pause/Resume, End inline confirmation, +1m/+5m packets)
 */
@Composable
fun FocusRotaryChronograph(
    isSessionActive: Boolean,
    isPaused: Boolean,
    isResting: Boolean,
    isOpenTimer: Boolean,
    selectedMinutes: Int,
    activeElapsedMs: Long,
    blockRemainingMs: Long,
    targetBlockMs: Long,
    restRemainingMs: Long,
    canAddTimePacket: Boolean,
    remainingPacketAllowanceMin: Int,
    onToggleOpenTimer: (Boolean) -> Unit,
    onMinutesChanged: (Int) -> Unit,
    onTickNotch: () -> Unit,
    onHoldFocusStart: (minutes: Int, openTimer: Boolean) -> Unit,
    onPauseToggle: () -> Unit,
    onEndSession: () -> Unit,
    onAddPacket: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var maxMinutes by remember { mutableIntStateOf(if (selectedMinutes > 120) 180 else 120) }
    var dragMinutes by remember { mutableStateOf<Int?>(null) }
    val latestMinutes by rememberUpdatedState(selectedMinutes)
    val commitMinutes by rememberUpdatedState(onMinutesChanged)
    val tickNotch by rememberUpdatedState(onTickNotch)
    val displayMinutes = dragMinutes ?: selectedMinutes
    val mercury = LocalKairosColors.current.accent == Color(0xFFD2DCE3)
    val dialAccent = if (mercury) Color(0xFFD2DCE3) else Kairos2Tokens.Sapphire
    var showExpand3h by remember { mutableStateOf(selectedMinutes == 120 && maxMinutes == 120) }
    var confirmEndArmed by remember(isSessionActive) { mutableStateOf(false) }

    val holdProgress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    val updateMinutes: (Int) -> Unit = { next ->
        val clamped = next.coerceIn(0, maxMinutes)
        if (clamped != selectedMinutes) {
            onMinutesChanged(clamped)
            onTickNotch()
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .onKeyEvent { event ->
                if (!isSessionActive && !isOpenTimer && event.type == KeyEventType.KeyDown) {
                    val step = if (event.isShiftPressed) 5 else 1
                    when (event.key) {
                        Key.DirectionRight, Key.DirectionUp -> {
                            val n = (selectedMinutes + step).coerceIn(0, maxMinutes)
                            updateMinutes(n)
                            showExpand3h = n == 120 && maxMinutes == 120
                            true
                        }
                        Key.DirectionLeft, Key.DirectionDown -> {
                            val n = (selectedMinutes - step).coerceIn(0, maxMinutes)
                            updateMinutes(n)
                            showExpand3h = n == 120 && maxMinutes == 120
                            true
                        }
                        else -> false
                    }
                } else false
            }
    ) {
        val dialFraction = when {
            isSessionActive && isResting -> {
                val safeTotal = targetBlockMs.coerceAtLeast(60_000L).toFloat()
                (restRemainingMs.toFloat() / safeTotal).coerceIn(0f, 1f)
            }
            isSessionActive && isOpenTimer -> {
                ((activeElapsedMs % 3_600_000L) / 3_600_000f).coerceIn(0.04f, 1f)
            }
            isSessionActive -> {
                val total = targetBlockMs.coerceAtLeast(1L).toFloat()
                (blockRemainingMs.toFloat() / total).coerceIn(0f, 1f)
            }
            isOpenTimer -> 0f
            else -> FocusRotaryMath.arcFractionForMinutes(displayMinutes, maxMinutes)
        }

        val currentDialFraction = rememberUpdatedState(dialFraction)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(292.dp)
                .kaiTourAnchor(KaiTourStop.FOCUS)
                .pointerInput(isSessionActive, isOpenTimer, maxMinutes) {
                    if (isSessionActive || isOpenTimer) return@pointerInput
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    val minRingPx = 74.dp.toPx()
                    var lastPointerAngle = 0f
                    var currentArcDeg = 0f
                    detectDragGestures(
                        onDragStart = { start ->
                            val dx = start.x - cx
                            val dy = start.y - cy
                            if (hypot(dx, dy) >= minRingPx) {
                                dragMinutes = latestMinutes
                                showExpand3h = false
                                lastPointerAngle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                                currentArcDeg = FocusRotaryMath.arcFractionForMinutes(latestMinutes, maxMinutes) * 270f
                            }
                        },
                        onDrag = { change, _ ->
                            if (dragMinutes == null) return@detectDragGestures
                            change.consume()
                            val dx = change.position.x - cx
                            val dy = change.position.y - cy
                            val angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                            val delta = FocusRotaryMath.unwrapDeltaDeg(angle, lastPointerAngle)
                            lastPointerAngle = angle
                            currentArcDeg = (currentArcDeg + delta).coerceIn(0f, 270f)
                            val newMin = FocusRotaryMath.minutesForArcFraction(currentArcDeg / 270f, maxMinutes)
                            if (newMin != dragMinutes) {
                                dragMinutes = newMin
                                tickNotch()
                            }
                        },
                        onDragEnd = {
                            val final = dragMinutes
                            if (final != null && final != latestMinutes) commitMinutes(final)
                            dragMinutes = null
                            showExpand3h = (final ?: latestMinutes) == 120 && maxMinutes == 120
                        },
                        onDragCancel = {
                            dragMinutes = null
                            showExpand3h = latestMinutes == 120 && maxMinutes == 120
                        }
                    )
                }
        ) {
            Box(Modifier.fillMaxSize().drawWithCache {
                val center = Offset(size.width * 0.5f, size.height * 0.5f)
                val ringR = 118.dp.toPx()
                val ticks = (0..60).map { i ->
                    val rad = Math.toRadians((FocusRotaryMath.ARC_START_DEG + i * 4.5).toDouble())
                    val inner = ringR - if (i % 10 == 0) 22.dp.toPx() else 16.dp.toPx()
                    val outer = ringR - 11.dp.toPx()
                    Offset(center.x + (cos(rad) * inner).toFloat(), center.y + (sin(rad) * inner).toFloat()) to
                        Offset(center.x + (cos(rad) * outer).toFloat(), center.y + (sin(rad) * outer).toFloat())
                }
                val arcBrush = Brush.sweepGradient(
                    if (isResting) listOf(Color(0xFF34A87F), dialAccent, Color(0xFF34A87F))
                    else if (mercury) listOf(Color(0xFF818F9B), Color(0xFFF2F6F8), dialAccent)
                    else listOf(Kairos2Tokens.Sapphire, Kairos2Tokens.Amethyst, Kairos2Tokens.Sapphire),
                    center = center
                )
                onDrawBehind {
                val fraction = currentDialFraction.value
                val sweepDeg = fraction * 270f

                drawArc(
                    color = Color(0xFF1D222D),
                    startAngle = FocusRotaryMath.ARC_START_DEG,
                    sweepAngle = 270f,
                    useCenter = false,
                    topLeft = Offset(center.x - ringR, center.y - ringR),
                    size = Size(ringR * 2f, ringR * 2f),
                    style = Stroke(width = 16.dp.toPx(), cap = StrokeCap.Round)
                )

                if (sweepDeg > 0.5f) {
                    drawArc(
                        brush = arcBrush,
                        startAngle = FocusRotaryMath.ARC_START_DEG,
                        sweepAngle = sweepDeg,
                        useCenter = false,
                        topLeft = Offset(center.x - ringR, center.y - ringR),
                        size = Size(ringR * 2f, ringR * 2f),
                        style = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                ticks.forEachIndexed { i, (start, end) ->
                    val isMajor = i % 10 == 0
                    drawLine(
                        color = if (i / 60f <= fraction + .001f) dialAccent else Color(0xFF3E4759),
                        start = start,
                        end = end,
                        strokeWidth = if (isMajor) 2.dp.toPx() else 1.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Grooved handle retreats along active ring while running
                val gripDeg = FocusRotaryMath.ARC_START_DEG + sweepDeg
                val gripRad = Math.toRadians(gripDeg.toDouble())
                val gripCenter = Offset(
                    center.x + (cos(gripRad) * ringR).toFloat(),
                    center.y + (sin(gripRad) * ringR).toFloat()
                )
                rotate(degrees = gripDeg + 90f, pivot = gripCenter) {
                    val gw = 19.dp.toPx()
                    val gh = 29.dp.toPx()
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            listOf(Kairos2Tokens.TitaniumLight, Kairos2Tokens.TitaniumMid, Kairos2Tokens.TitaniumDark),
                            startY = gripCenter.y - gh * 0.5f,
                            endY = gripCenter.y + gh * 0.5f
                        ),
                        topLeft = Offset(gripCenter.x - gw * 0.5f, gripCenter.y - gh * 0.5f),
                        size = Size(gw, gh),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                    drawLine(
                        color = if (isPaused) Kairos2Tokens.MutedGray else Kairos2Tokens.Sapphire,
                        start = Offset(gripCenter.x, gripCenter.y - gh * 0.25f),
                        end = Offset(gripCenter.x, gripCenter.y + gh * 0.25f),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
                }
            })

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val centerText = when {
                    isSessionActive && isResting -> com.kairos.app.domain.StudyDayCalculator.formatDurationHms(restRemainingMs)
                    isSessionActive && isOpenTimer -> com.kairos.app.domain.StudyDayCalculator.formatDurationHms(activeElapsedMs)
                    isSessionActive -> com.kairos.app.domain.StudyDayCalculator.formatDurationHms(blockRemainingMs)
                    isOpenTimer -> "00:00"
                    else -> FocusRotaryMath.formatDialTime(displayMinutes)
                }
                val subLabel = when {
                    isSessionActive && isResting -> "REST BREAK"
                    isSessionActive && isPaused -> "PAUSED"
                    isSessionActive && isOpenTimer -> "OPEN TIMER ACTIVE"
                    isSessionActive -> "FOCUS ACTIVE"
                    isOpenTimer -> "COUNT UP OPEN TIMER"
                    maxMinutes == 180 -> "EXTENDED 3H SCALE"
                    selectedMinutes == 0 -> "OPEN TIMER OR ROTATE"
                    else -> "Focus"
                }
                Text(
                    text = centerText,
                    color = Kairos2Tokens.OffWhite,
                    fontFamily = Kairos2Tokens.SpaceMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (centerText.length >= 7) 30.sp else 38.sp
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subLabel,
                    color = if (isPaused) Kairos2Tokens.Amethyst else Kairos2Tokens.MutedGray,
                    fontFamily = Kairos2Tokens.SpaceMonoFamily,
                    fontSize = 10.sp,
                    letterSpacing = 1.sp
                )
            }
            if (!isSessionActive && !isOpenTimer) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    listOf("−5 min" to -5, "+5 min" to 5).forEach { (label, delta) ->
                        val interaction = remember { MutableInteractionSource() }
                        val pressed by interaction.collectIsPressedAsState()
                        val pressScale by animateFloatAsState(
                            targetValue = if (pressed) 0.94f else 1f,
                            animationSpec = tween(90),
                            label = "dialStepScale"
                        )
                        val rimColor by animateColorAsState(
                            targetValue = if (pressed) dialAccent.copy(alpha = 0.55f) else Color(0x28FFFFFF),
                            animationSpec = tween(120),
                            label = "dialStepRim"
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(width = 66.dp, height = 38.dp)
                                .graphicsLayer {
                                    scaleX = pressScale
                                    scaleY = pressScale
                                }
                                .clip(CircleShape)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color(0x521F2634),
                                            Color(0x24101218)
                                        )
                                    )
                                )
                                .border(
                                    width = 0.8.dp,
                                    brush = Brush.verticalGradient(
                                        listOf(rimColor, Color(0x0AFFFFFF))
                                    ),
                                    shape = CircleShape
                                )
                                .clickable(
                                    interactionSource = interaction,
                                    indication = null,
                                    role = Role.Button
                                ) {
                                    val next = (selectedMinutes + delta).coerceIn(0, maxMinutes)
                                    updateMinutes(next)
                                    showExpand3h = next == 120 && maxMinutes == 120
                                }
                        ) {
                            Text(
                                text = label,
                                color = Kairos2Tokens.TitaniumLight,
                                fontFamily = Kairos2Tokens.SpaceMonoFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 10.5.sp
                            )
                        }
                    }
                }
            }
        }

        if (!isSessionActive) {
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isOpenTimer) Kairos2Tokens.Sapphire.copy(alpha = 0.16f) else Kairos2Tokens.GraphiteElevated)
                        .border(
                            1.dp,
                            if (isOpenTimer) Kairos2Tokens.Sapphire.copy(alpha = 0.55f) else Kairos2Tokens.FolderOutline,
                            RoundedCornerShape(14.dp)
                        )
                        .clickable { onToggleOpenTimer(!isOpenTimer) }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = if (isOpenTimer) "Open Timer: ON" else "Open Timer",
                        color = if (isOpenTimer) Kairos2Tokens.Sapphire else Kairos2Tokens.OffWhite,
                        fontFamily = Kairos2Tokens.SpaceMonoFamily,
                        fontSize = 11.sp
                    )
                }

                AnimatedVisibility(visible = !isOpenTimer && showExpand3h && maxMinutes == 120) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Kairos2Tokens.Sapphire.copy(alpha = 0.14f))
                            .border(1.dp, Kairos2Tokens.Sapphire.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                            .clickable {
                                maxMinutes = 180
                                showExpand3h = false
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "Expand to 3h",
                            color = Kairos2Tokens.Sapphire,
                            fontFamily = Kairos2Tokens.SpaceMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // 2s Hold left-to-right to Focus (smooth reverse on early release)
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Kairos2Tokens.GraphitePanel)
                    .border(1.dp, Kairos2Tokens.ClearGlassRim.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                    .drawWithCache {
                        val fill = Brush.horizontalGradient(listOf(
                            Kairos2Tokens.Sapphire.copy(alpha = .44f),
                            Kairos2Tokens.Amethyst.copy(alpha = .38f)
                        ))
                        onDrawBehind {
                            val progress = holdProgress.value
                            if (progress > 0f) drawRect(fill, size = Size(size.width * progress, size.height))
                        }
                    }
                    .pointerInput(selectedMinutes, isOpenTimer) {
                        detectTapGestures(onPress = {
                            coroutineScope {
                                val motion = launch {
                                    holdProgress.snapTo(0f)
                                    holdProgress.animateTo(1f, tween(2000, easing = LinearEasing))
                                }
                                val commit = launch {
                                    delay(2000)
                                    onHoldFocusStart(selectedMinutes, isOpenTimer || selectedMinutes == 0)
                                }
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    commit.cancel()
                                    motion.cancel()
                                    scope.launch { holdProgress.animateTo(0f, tween(260)) }
                                }
                            }
                        })
                    }
                    .onKeyEvent { event ->
                        if (event.type == KeyEventType.KeyUp && (event.key == Key.Enter || event.key == Key.Spacebar)) {
                            onHoldFocusStart(selectedMinutes, isOpenTimer || selectedMinutes == 0)
                            true
                        } else false
                    }
                    .focusable()
                    .semantics {
                        role = Role.Button
                        contentDescription = "Hold 2 seconds to start focus"
                        onClick(label = "Start focus") {
                            onHoldFocusStart(selectedMinutes, isOpenTimer || selectedMinutes == 0)
                            true
                        }
                    }
            ) {
                Text(
                    text = when {
                        isOpenTimer || selectedMinutes == 0 -> "Open Timer"
                        else -> "Start Focus"
                    },
                    color = Kairos2Tokens.OffWhite,
                    fontFamily = Kairos2Tokens.SpaceMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.Center)
                )
            }


        } else {
            Spacer(Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Kairos2Tokens.Sapphire.copy(alpha = 0.18f))
                        .border(1.dp, Kairos2Tokens.Sapphire.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                        .clickable {
                            confirmEndArmed = false
                            onPauseToggle()
                        }
                ) {
                    Text(
                        text = if (isPaused) "RESUME" else "PAUSE",
                        color = Kairos2Tokens.Sapphire,
                        fontFamily = Kairos2Tokens.SpaceMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (confirmEndArmed) Color(0x45C96279) else Kairos2Tokens.GraphitePanel
                        )
                        .border(
                            1.dp,
                            if (confirmEndArmed) Color(0xFFC96279) else Kairos2Tokens.FolderOutline,
                            RoundedCornerShape(16.dp)
                        )
                        .clickable {
                            if (confirmEndArmed) {
                                confirmEndArmed = false
                                onEndSession()
                            } else {
                                confirmEndArmed = true
                            }
                        }
                ) {
                    Text(
                        text = if (confirmEndArmed) "CONFIRM END" else "END",
                        color = if (confirmEndArmed) Color(0xFFFFB4C2) else Kairos2Tokens.OffWhite,
                        fontFamily = Kairos2Tokens.SpaceMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }

            if (canAddTimePacket) {
                Spacer(Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Kairos2Tokens.GraphiteElevated)
                            .border(1.dp, Kairos2Tokens.FolderOutline, RoundedCornerShape(14.dp))
                            .clickable { onAddPacket(1) }
                    ) {
                        Text("+1m Packet", color = Kairos2Tokens.OffWhite, fontFamily = Kairos2Tokens.SpaceMonoFamily, fontSize = 12.sp)
                    }
                    if (remainingPacketAllowanceMin >= 5) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Kairos2Tokens.GraphiteElevated)
                                .border(1.dp, Kairos2Tokens.FolderOutline, RoundedCornerShape(14.dp))
                                .clickable { onAddPacket(5) }
                        ) {
                            Text("+5m Packet", color = Kairos2Tokens.OffWhite, fontFamily = Kairos2Tokens.SpaceMonoFamily, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
