package com.kairos.app.ui.bits

import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Typeface
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairos.app.data.preferences.AmbientShaderStyle
import com.kairos.app.ui.theme.LocalKairosColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private const val HEAT_WAVE_AGSL = """
uniform float2 uRes;
uniform float uTime;
uniform float2 uTouch;
layout(color) uniform half4 uBg;
layout(color) uniform half4 uAccent;
layout(color) uniform half4 uWarm;

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uRes, float2(1.0));
    float2 p = uv - float2(0.5, 0.85);
    float distTouch = length(uv - uTouch);
    float ripple = sin(distTouch * 20.0 - uTime * 3.0) * exp(-distTouch * 3.5) * 0.08;

    float wave1 = sin(uv.x * 5.2 + uTime * 0.8 + uv.y * 2.5 + ripple * 4.0);
    float wave2 = cos(uv.x * 3.6 - uTime * 0.6 + uv.y * 4.2);
    float band = smoothstep(-0.35, 0.85, wave1 * 0.5 + wave2 * 0.5 - (1.0 - uv.y) * 0.45);
    float glow = exp(-length(p) * 2.6) * 0.42 + ripple * 0.6;

    half3 col = mix(uBg.rgb, uAccent.rgb, half(band * 0.22));
    col = mix(col, uWarm.rgb, half(clamp(glow, 0.0, 0.35)));
    return half4(col, 1.0);
}
"""

private const val TOPOGRAPHY_AGSL = """
uniform float2 uRes;
uniform float uTime;
uniform float2 uTouch;
layout(color) uniform half4 uBg;
layout(color) uniform half4 uAccent;
layout(color) uniform half4 uWarm;

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uRes, float2(1.0));
    float d = length(uv - uTouch);
    float elev = sin(uv.x * 6.0 + uTime * 0.35) * cos(uv.y * 5.0 - uTime * 0.28)
               + 0.45 * sin((uv.x + uv.y) * 4.0 + uTime * 0.25)
               + 0.35 * exp(-d * 4.0);
    float contour = abs(fract(elev * 4.2) - 0.5);
    float line = 1.0 - smoothstep(0.02, 0.085, contour);
    half3 col = mix(uBg.rgb, uAccent.rgb, half(line * 0.16));
    col += uWarm.rgb * half(line * 0.06 * (1.0 - uv.y));
    return half4(col, 1.0);
}
"""

private const val LASER_FLOW_AGSL = """
uniform float2 uRes;
uniform float uTime;
uniform float2 uTouch;
layout(color) uniform half4 uBg;
layout(color) uniform half4 uAccent;
layout(color) uniform half4 uWarm;

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uRes, float2(1.0));
    float beamX = 0.5 + 0.18 * sin(uTime * 0.55) + (uTouch.x - 0.5) * 0.22;
    float dBeam = abs(uv.x - beamX - 0.08 * sin(uv.y * 6.0 - uTime * 1.6));
    float core = exp(-dBeam * 18.0) * (1.0 - uv.y * 0.45);
    float fog = exp(-dBeam * 4.2) * 0.35 * (0.6 + 0.4 * sin(uv.y * 8.0 - uTime * 1.2));
    half3 col = uBg.rgb + uAccent.rgb * half(core * 0.34 + fog * 0.24) + uWarm.rgb * half(core * 0.14);
    return half4(col, 1.0);
}
"""

/**
 * Interactive GPU shader backdrop powered by Android 13+ AGSL RuntimeShader (with smooth
 * Canvas gradient fallback on Android 10-12).
 */
@Composable
fun KairosShaderBackdrop(
    style: AmbientShaderStyle,
    modifier: Modifier = Modifier,
    intensity: Float = 1f
) {
    val colors = LocalKairosColors.current
    val inf = rememberInfiniteTransition(label = "shaderTime")
    val timeSec by inf.animateFloat(
        initialValue = 0f,
        targetValue = 62.83f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 36_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "uTime"
    )

    var touchX by remember { mutableFloatStateOf(0.5f) }
    var touchY by remember { mutableFloatStateOf(0.35f) }

    val shaderSource = when (style) {
        AmbientShaderStyle.HEAT_WAVE -> HEAT_WAVE_AGSL
        AmbientShaderStyle.TOPOGRAPHY -> TOPOGRAPHY_AGSL
        AmbientShaderStyle.LASER_FLOW -> LASER_FLOW_AGSL
    }

    val runtimeShader = remember(style) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(shaderSource) }.getOrNull()
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    touchX = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    touchY = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (runtimeShader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                runtimeShader.setFloatUniform("uRes", size.width, size.height)
                runtimeShader.setFloatUniform("uTime", timeSec)
                runtimeShader.setFloatUniform("uTouch", touchX, touchY)
                val bg = colors.background
                val ac = colors.accent.copy(alpha = intensity)
                val wm = colors.gold.copy(alpha = intensity)
                runtimeShader.setColorUniform("uBg", bg.toArgb())
                runtimeShader.setColorUniform("uAccent", ac.toArgb())
                runtimeShader.setColorUniform("uWarm", wm.toArgb())
                drawRect(brush = ShaderBrush(runtimeShader))
            } else {
                drawRect(color = colors.background)
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(colors.accent.copy(alpha = 0.18f * intensity), Color.Transparent),
                        center = Offset(size.width * touchX, size.height * touchY),
                        radius = size.minDimension * 0.7f
                    ),
                    radius = size.minDimension * 0.7f,
                    center = Offset(size.width * touchX, size.height * touchY)
                )
            }
        }
    }
}

/**
 * Interactive Dot Field / Dither Veil overlay texture for hero surfaces.
 */
@Composable
fun DotFieldTexture(
    modifier: Modifier = Modifier,
    dotColor: Color? = null,
    spacingDp: Float = 16f
) {
    val colors = LocalKairosColors.current
    val resolved = dotColor ?: colors.textSecondary.copy(alpha = if (colors.isDark) 0.14f else 0.10f)
    Canvas(modifier = modifier) {
        val step = spacingDp.dp.toPx().coerceAtLeast(8f)
        var x = step * 0.5f
        while (x < size.width) {
            var y = step * 0.5f
            while (y < size.height) {
                drawCircle(color = resolved, radius = 1.2.dp.toPx(), center = Offset(x, y))
                y += step
            }
            x += step
        }
    }
}

/**
 * Ultra-calm, eye-friendly ambient silk glow backdrop for the Home Cockpit.
 * Keeps background contrast dark/clean while giving subtle living depth beneath cards.
 */
@Composable
fun SubtleHomeAmbientBackdrop(
    modifier: Modifier = Modifier
) {
    val colors = LocalKairosColors.current
    val inf = rememberInfiniteTransition(label = "homeSubtle")
    val drift by inf.animateFloat(
        initialValue = 0f,
        targetValue = (PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "homeDrift"
    )
    val breath by inf.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7_500, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "homeBreath"
    )

    val bg = colors.background
    val glowPrimary = colors.accent
    val glowWarm = colors.gold

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = bg)
        val w = size.width
        val h = size.height

        // Calm drifting upper silk aura (soft sapphire/purple mist, zero eye strain)
        val cx1 = w * (0.28f + 0.14f * cos(drift.toDouble()).toFloat())
        val cy1 = h * (0.16f + 0.05f * sin(drift.toDouble()).toFloat())
        val r1 = size.minDimension * 0.85f * breath
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(glowPrimary.copy(alpha = if (colors.isDark) 0.085f else 0.055f), Color.Transparent),
                center = Offset(cx1, cy1),
                radius = r1
            ),
            radius = r1,
            center = Offset(cx1, cy1)
        )

        // Subtle secondary horizon aura blending softly in violet/rose harmony
        val cx2 = w * (0.76f - 0.14f * sin(drift.toDouble() * 0.8).toFloat())
        val cy2 = h * (0.68f + 0.06f * cos(drift.toDouble() * 0.7).toFloat())
        val r2 = size.minDimension * 0.74f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(glowWarm.copy(alpha = if (colors.isDark) 0.055f else 0.04f), Color.Transparent),
                center = Offset(cx2, cy2),
                radius = r2
            ),
            radius = r2,
            center = Offset(cx2, cy2)
        )
    }
}

/**
 * Calm, precision orbital chronometer dial.
 * Keeps idle appearance restful and minimalist; softly animates halo & progress comet when active.
 */
@Composable
fun StrandsOrb(
    progress: Float,
    isActive: Boolean,
    isResting: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalKairosColors.current
    val inf = rememberInfiniteTransition(label = "strands")
    val phase by inf.animateFloat(
        initialValue = 0f,
        targetValue = (PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(if (isActive) 5600 else 12_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "strandPhase"
    )

    val primary = if (isResting) colors.emerald else colors.accent
    val secondary = if (isResting) colors.accent else colors.gold
    val strandColors = remember(primary, secondary) { listOf(primary, secondary) }
    val strandPaths = remember { List(2) { Path() } }

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = size.minDimension * 0.41f
        val clampedProgress = progress.coerceIn(0f, 1f)

        // Subtle calm core bloom (non-distracting luminance)
        drawCircle(
            brush = Brush.radialGradient(
                listOf(primary.copy(alpha = if (isActive) 0.16f else 0.08f), Color.Transparent),
                center = Offset(cx, cy),
                radius = radius * 1.28f
            ),
            radius = radius * 1.28f,
            center = Offset(cx, cy)
        )

        // Minimalist 60-tick precision chronometer ticks inside bezel
        val tickOuter = radius * 0.89f
        for (i in 0 until 60) {
            val isMajor = i % 5 == 0
            val rad = (i * 6.0 - 90.0) * (PI / 180.0)
            val tickInner = radius * if (isMajor) 0.81f else 0.85f
            val tx1 = cx + tickInner * cos(rad).toFloat()
            val ty1 = cy + tickInner * sin(rad).toFloat()
            val tx2 = cx + tickOuter * cos(rad).toFloat()
            val ty2 = cy + tickOuter * sin(rad).toFloat()
            drawLine(
                color = if (isMajor) primary.copy(alpha = 0.34f) else colors.border.copy(alpha = 0.28f),
                start = Offset(tx1, ty1),
                end = Offset(tx2, ty2),
                strokeWidth = if (isMajor) 1.5.dp.toPx() else 0.9.dp.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            )
        }

        // Track ring
        drawCircle(
            color = colors.border.copy(alpha = 0.36f),
            radius = radius,
            center = Offset(cx, cy),
            style = Stroke(width = 5.5.dp.toPx())
        )

        // Soft orbital strands ONLY when actively focusing or resting (calm when idle)
        if (isActive || isResting) {
            val ampScale = 0.055f
            val steps = 56
            for (idx in 0..1) {
                val path = strandPaths[idx]
                path.rewind()
                val freq = 3 + idx
                val offset = phase + idx * 1.8f
                for (i in 0..steps) {
                    val theta = (i / steps.toFloat()) * (PI * 2.0).toFloat()
                    val wobble = sin((theta * freq + offset).toDouble()).toFloat() * (radius * ampScale)
                    val r = radius + wobble
                    val px = cx + r * cos(theta.toDouble()).toFloat()
                    val py = cy + r * sin(theta.toDouble()).toFloat()
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                drawPath(
                    path = path,
                    color = strandColors[idx].copy(alpha = 0.32f),
                    style = Stroke(width = 1.8.dp.toPx()),
                    blendMode = if (colors.isDark) BlendMode.Screen else BlendMode.SrcOver
                )
            }
        }

        // Crisp progress arc + subtle comet dot
        val arcSweep = 360f * clampedProgress
        drawArc(
            color = primary,
            startAngle = -90f,
            sweepAngle = arcSweep,
            useCenter = false,
            topLeft = Offset(cx - radius, cy - radius),
            size = androidx.compose.ui.geometry.Size(radius * 2f, radius * 2f),
            style = Stroke(width = 5.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
        )

        val tipRad = (-90.0 + arcSweep.toDouble()) * (PI / 180.0)
        val tipX = cx + radius * cos(tipRad).toFloat()
        val tipY = cy + radius * sin(tipRad).toFloat()
        drawCircle(
            color = Color.White.copy(alpha = 0.90f),
            radius = 3.dp.toPx(),
            center = Offset(tipX, tipY)
        )
    }
}

private val ASCII_RAMP = arrayOf(" ", ".", ":", "-", "=", "+", "*", "#", "%", "@")

/**
 * React Bits Gradient ASCII inspired interactive background for the Intro / Tutorial flow.
 * Renders a living monospace glyph field forming flowing gradient waves & orbital ripples.
 */
@Composable
fun GradientAsciiBackdrop(
    primaryColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = LocalKairosColors.current
    val inf = rememberInfiniteTransition(label = "asciiFlow")
    val timeSec by inf.animateFloat(
        initialValue = 0f,
        targetValue = (PI * 20.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 32_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "asciiTime"
    )

    var touchX by remember { mutableFloatStateOf(0.5f) }
    var touchY by remember { mutableFloatStateOf(0.28f) }

    val paint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textAlign = Paint.Align.CENTER
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    touchX = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    touchY = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(color = colors.background)

            val cellPx = 19.dp.toPx().coerceAtLeast(24f)
            paint.textSize = 13.5.sp.toPx()
            val cols = (size.width / cellPx).toInt().coerceAtLeast(10)
            val rows = (size.height / cellPx).toInt().coerceAtLeast(16)
            val xPad = (size.width - cols * cellPx) / 2f + cellPx * 0.5f
            val yPad = (size.height - rows * cellPx) / 2f + cellPx * 0.65f

            drawIntoCanvas { canvas ->
                val nc = canvas.nativeCanvas
                for (r in 0 until rows) {
                    val v = r / rows.toFloat()
                    for (c in 0 until cols) {
                        val u = c / cols.toFloat()
                        val dTouch = hypot(u - touchX, v - touchY)
                        val waveA = sin(u * 6.5f + timeSec * 1.1f + v * 3.2f)
                        val waveB = cos(v * 7.2f - timeSec * 0.85f + sin(u * 4.0f))
                        val ripple = sin(dTouch * 16.0f - timeSec * 2.4f) * exp(-dTouch * 3.4f)
                        val energy = ((waveA * 0.42f + waveB * 0.38f + ripple * 0.75f + 1.0f) * 0.5f)
                            .coerceIn(0f, 1f)

                        val idx = (energy * (ASCII_RAMP.size - 1)).roundToInt().coerceIn(0, ASCII_RAMP.size - 1)
                        if (idx == 0) continue

                        val glyph = ASCII_RAMP[idx]
                        val gradT = ((u * 0.55f + (1f - v) * 0.45f) + 0.15f * sin(timeSec * 0.6f)).coerceIn(0f, 1f)
                        val baseCol = lerp(primaryColor, secondaryColor, gradT)
                        val alpha = (0.06f + energy * 0.22f).coerceIn(0.05f, 0.28f)
                        paint.color = baseCol.copy(alpha = alpha).toArgb()
                        nc.drawText(glyph, xPad + c * cellPx, yPad + r * cellPx, paint)
                    }
                }
            }
        }
    }
}
