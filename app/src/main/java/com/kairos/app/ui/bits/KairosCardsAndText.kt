package com.kairos.app.ui.bits

import android.graphics.Paint
import android.graphics.Path as AndroidPath
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairos.app.ui.theme.LocalKairosColors
import kotlin.math.PI
import kotlin.math.absoluteValue
import kotlin.math.cos
import kotlin.math.sin

/**
 * Interactive Holo / Reflective Card with animated sweeping Border Glow and subtle touch tilt.
 * Reserved for hero showcase surfaces so content hierarchy stays crisp.
 */
@Composable
fun BorderGlowHoloCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    glowColor: Color? = null,
    enableTilt: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = LocalKairosColors.current
    val resolvedGlow = glowColor ?: colors.accent
    val inf = rememberInfiniteTransition(label = "borderGlow")
    val angle by inf.animateFloat(
        initialValue = 0f,
        targetValue = (PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(5600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "glowAngle"
    )

    var tiltX by remember { mutableFloatStateOf(0f) }
    var tiltY by remember { mutableFloatStateOf(0f) }
    var glareX by remember { mutableFloatStateOf(0.5f) }
    var glareY by remember { mutableFloatStateOf(0.3f) }

    val animTiltX by animateFloatAsState(tiltX, spring(dampingRatio = 0.7f, stiffness = 360f), label = "tx")
    val animTiltY by animateFloatAsState(tiltY, spring(dampingRatio = 0.7f, stiffness = 360f), label = "ty")

    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .graphicsLayer {
                if (enableTilt) {
                    rotationX = animTiltX
                    rotationY = animTiltY
                    cameraDistance = 14f * density
                }
            }
            .clip(shape)
            .background(colors.surface)
            .drawWithCache {
                val radiusPx = cornerRadius.toPx()
                onDrawBehind {
                    // Reflective diagonal sheen + holo radial shimmer
                    val gx = size.width * glareX
                    val gy = size.height * glareY
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                resolvedGlow.copy(alpha = if (colors.isDark) 0.14f else 0.08f),
                                colors.gold.copy(alpha = if (colors.isDark) 0.05f else 0.03f),
                                Color.Transparent
                            ),
                            center = Offset(gx, gy),
                            radius = size.maxDimension * 0.75f
                        )
                    )
                    val sx = size.width * (0.5f + 0.5f * cos(angle.toDouble()).toFloat())
                    val sy = size.height * (0.5f + 0.5f * sin(angle.toDouble()).toFloat())
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                resolvedGlow.copy(alpha = 0.75f),
                                colors.border
                            ),
                            center = Offset(sx, sy),
                            radius = size.maxDimension * 0.65f
                        ),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(radiusPx, radiusPx),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2.dp.toPx())
                    )
                }
            }
            .then(
                if (enableTilt) {
                    Modifier.pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = { tiltX = 0f; tiltY = 0f },
                            onDragCancel = { tiltX = 0f; tiltY = 0f }
                        ) { change, _ ->
                            val nx = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            val ny = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                            glareX = nx
                            glareY = ny
                            tiltY = (nx - 0.5f) * 8f
                            tiltX = (0.5f - ny) * 8f
                        }
                    }
                } else {
                    Modifier
                }
            ),
        content = content
    )
}

/**
 * React Bits Curved Loop marquee flowing edge-to-edge along a full-bleed luminous ribbon band.
 */
@Composable
fun CurvedLoopText(
    text: String,
    modifier: Modifier = Modifier,
    textColor: Color? = null,
    textSizeSp: Float = 28f,
    curveAmplitudeDp: Float = 36f,
    heightDp: Dp = 112.dp,
    showRibbonBackdrop: Boolean = true
) {
    val colors = LocalKairosColors.current
    val resolvedColor = textColor ?: colors.accent
    val inf = rememberInfiniteTransition(label = "curvedLoop")
    val offsetFrac by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 15_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "curveOffset"
    )
    var dragBias by remember { mutableFloatStateOf(0f) }

    val repeated = remember(text) { "$text   ✦   $text   ✦   $text   ✦   $text" }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(heightDp)
            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    dragBias += dragAmount.x
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val amp = curveAmplitudeDp.dp.toPx()
        val baseY = h * 0.80f
        val ctrlY = baseY - amp * 2.15f
        val textSizePx = textSizeSp.sp.toPx()

        if (showRibbonBackdrop) {
            val halfBand = (textSizePx * 0.96f).coerceAtLeast(24.dp.toPx())
            val ribbonFill = androidx.compose.ui.graphics.Path().apply {
                moveTo(-w * 0.08f, baseY - halfBand * 1.15f)
                quadraticTo(w * 0.5f, ctrlY - halfBand * 1.15f, w * 1.08f, baseY - halfBand * 1.15f)
                lineTo(w * 1.08f, baseY + halfBand * 0.72f)
                quadraticTo(w * 0.5f, ctrlY + halfBand * 0.72f, -w * 0.08f, baseY + halfBand * 0.72f)
                close()
            }
            drawPath(
                path = ribbonFill,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        colors.surface.copy(alpha = 0.82f),
                        colors.surfaceElevated.copy(alpha = 0.88f),
                        colors.surface.copy(alpha = 0.82f)
                    )
                )
            )
            drawPath(
                path = ribbonFill,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        resolvedColor.copy(alpha = 0.24f),
                        colors.gold.copy(alpha = 0.16f),
                        resolvedColor.copy(alpha = 0.24f)
                    )
                )
            )
            val topEdge = androidx.compose.ui.graphics.Path().apply {
                moveTo(-w * 0.08f, baseY - halfBand * 1.15f)
                quadraticTo(w * 0.5f, ctrlY - halfBand * 1.15f, w * 1.08f, baseY - halfBand * 1.15f)
            }
            val bottomEdge = androidx.compose.ui.graphics.Path().apply {
                moveTo(-w * 0.08f, baseY + halfBand * 0.72f)
                quadraticTo(w * 0.5f, ctrlY + halfBand * 0.72f, w * 1.08f, baseY + halfBand * 0.72f)
            }
            drawPath(
                path = topEdge,
                brush = Brush.horizontalGradient(
                    listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.14f))
                ),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.4.dp.toPx())
            )
            drawPath(
                path = bottomEdge,
                brush = Brush.horizontalGradient(
                    listOf(resolvedColor.copy(alpha = 0.22f), resolvedColor.copy(alpha = 0.58f), resolvedColor.copy(alpha = 0.22f))
                ),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.4.dp.toPx())
            )
        }

        val path = AndroidPath().apply {
            moveTo(-w * 0.20f, baseY)
            quadTo(w * 0.5f, ctrlY, w * 1.20f, baseY)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = resolvedColor.toArgb()
            textSize = textSizePx
            letterSpacing = 0.06f
            isFakeBoldText = true
        }
        val textWidth = paint.measureText("$text   ✦   ").coerceAtLeast(1f)
        val hOffset = -((offsetFrac * textWidth * 2f - dragBias) % textWidth)
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawTextOnPath(repeated, path, hOffset, 0f, paint)
        }
    }
}

/**
 * React Bits Circular Text inspired rotating ring badge for empty/404/focus emblems.
 */
@Composable
fun CircularTextRing(
    text: String,
    modifier: Modifier = Modifier,
    ringColor: Color? = null,
    textSizeSp: Float = 11f
) {
    val colors = LocalKairosColors.current
    val resolvedColor = ringColor ?: colors.textSecondary
    val inf = rememberInfiniteTransition(label = "circularText")
    val rotation by inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "circRot"
    )

    Canvas(
        modifier = modifier.graphicsLayer { rotationZ = rotation }
    ) {
        val radius = size.minDimension * 0.38f
        val cx = size.width / 2f
        val cy = size.height / 2f
        val path = AndroidPath().apply {
            addCircle(cx, cy, radius, AndroidPath.Direction.CW)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = resolvedColor.toArgb()
            textSize = textSizeSp.sp.toPx()
            letterSpacing = 0.14f
            isFakeBoldText = true
        }
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawTextOnPath(text, path, 0f, 0f, paint)
        }
    }
}

/**
 * React Bits Split Text staggered word reveal.
 */
@Composable
fun SplitRevealText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color? = null,
    fontSizeSp: Float = 26f,
    fontWeight: FontWeight = FontWeight.Bold
) {
    val colors = LocalKairosColors.current
    val resolvedColor = color ?: colors.textPrimary
    val words = remember(text) { text.split(" ") }
    var visible by remember(text) { mutableStateOf(false) }

    LaunchedEffect(text) {
        visible = true
    }

    Row(modifier = modifier) {
        words.forEachIndexed { idx, word ->
            val anim by animateFloatAsState(
                targetValue = if (visible) 1f else 0f,
                animationSpec = tween(
                    durationMillis = 420,
                    delayMillis = idx * 65,
                    easing = FastOutSlowInEasing
                ),
                label = "word_$idx"
            )
            Text(
                text = if (idx == words.lastIndex) word else "$word ",
                color = resolvedColor,
                fontSize = fontSizeSp.sp,
                fontWeight = fontWeight,
                modifier = Modifier.graphicsLayer {
                    alpha = anim
                    translationY = (1f - anim) * 18f
                }
            )
        }
    }
}

/**
 * React Bits Fuzzy Text inspired subtly jittering glitch emblem for empty/404 states.
 */
@Composable
fun FuzzyGlitchText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color? = null,
    fontSizeSp: Float = 22f
) {
    val colors = LocalKairosColors.current
    val resolvedColor = color ?: colors.textPrimary
    val inf = rememberInfiniteTransition(label = "fuzzy")
    val jitter by inf.animateFloat(
        initialValue = -1.2f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(140, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "fuzzyJitter"
    )
    var active by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.pointerInput(Unit) {
            detectTapGestures { active = !active }
        }
    ) {
        Text(
            text = text,
            color = colors.accent.copy(alpha = if (active) 0.5f else 0.2f),
            fontSize = fontSizeSp.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.graphicsLayer {
                translationX = if (active) jitter * 2.5f else jitter * 0.6f
            }
        )
        Text(
            text = text,
            color = resolvedColor,
            fontSize = fontSizeSp.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * Depth-scaled horizontal hero carousel (React Bits Depth Carousel inspired) for Upcoming Exams.
 */
@Composable
fun <T> DepthExamCarousel(
    items: List<T>,
    modifier: Modifier = Modifier,
    itemContent: @Composable (item: T, depthModifier: Modifier) -> Unit
) {
    val pagerState = rememberPagerState(pageCount = { items.size })
    HorizontalPager(
        state = pagerState,
        pageSize = PageSize.Fixed(278.dp),
        contentPadding = PaddingValues(horizontal = 4.dp),
        pageSpacing = 12.dp,
        modifier = modifier.fillMaxWidth()
    ) { page ->
        val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
            .absoluteValue.coerceIn(0f, 1f)
        val depthModifier = Modifier.graphicsLayer {
            val scale = 1f - (pageOffset * 0.06f)
            scaleX = scale
            scaleY = scale
            alpha = 1f - (pageOffset * 0.28f)
        }
        itemContent(items[page], depthModifier)
    }
}
