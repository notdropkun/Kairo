package com.kairos.app.ui.kairos2

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import com.kairos.app.R
import kotlinx.coroutines.isActive
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

const val ASCII_BRIGHTNESS_RAMP = " .,:;irsXA253hMHGS#9B&@"

enum class DailyAsciiPreset(val displayName: String) {
    SATURN("Saturn"),
    EVENT_HORIZON("Event Horizon"),
    SPIRAL_GALAXY("Spiral Galaxy"),
    LUNAR_SURFACE("Lunar Surface"),
    ALPINE_RANGE("Alpine Range"),
    JELLYFISH("Jellyfish"),
    BUTTERFLY("Butterfly"),
    BONSAI("Bonsai"),
    RETRO_TERMINAL("Retro Terminal"),
    HOURGLASS("Hourglass"),
    LIGHTHOUSE("Lighthouse"),
    TOPOLOGY_TORUS("Topology Torus");

    companion object {
        fun forDayOfYear(epochDay: Long): DailyAsciiPreset {
            val idx = (((epochDay * 5L) % entries.size) + entries.size).toInt() % entries.size
            return entries[idx]
        }

        fun forDate(date: LocalDate = LocalDate.now()): DailyAsciiPreset =
            forDayOfYear(date.toEpochDay())
    }
}

data class AsciiCellGrid(
    val cols: Int,
    val rows: Int,
    val chars: CharArray,
    val intensities: FloatArray
)

/**
 * Deterministic 84x32 procedural ASCII art generator & cache for all 12 Home V2 presets.
 */
object DailyAsciiArtGenerator {
    private val cache = mutableMapOf<DailyAsciiPreset, AsciiCellGrid>()

    @Synchronized
    fun getCached(preset: DailyAsciiPreset): AsciiCellGrid =
        cache.getOrPut(preset) { generate(preset) }

    fun generate(preset: DailyAsciiPreset, cols: Int = 84, rows: Int = 32): AsciiCellGrid {
        val chars = CharArray(cols * rows) { ' ' }
        val intensities = FloatArray(cols * rows) { 0f }

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val nx = (c / (cols - 1f)) * 2f - 1f // -1..1
                val ny = (r / (rows - 1f)) * 2f - 1f // -1..1
                val ax = nx * 1.65f // aspect correction for monospace 4x6 cells
                val v = samplePreset(preset, nx, ny, ax, c, r).coerceIn(0f, 1f)
                val idx = r * cols + c
                intensities[idx] = v
                val rampIdx = (v * (ASCII_BRIGHTNESS_RAMP.length - 1)).roundToInt()
                    .coerceIn(0, ASCII_BRIGHTNESS_RAMP.length - 1)
                chars[idx] = ASCII_BRIGHTNESS_RAMP[rampIdx]
            }
        }
        return AsciiCellGrid(cols, rows, chars, intensities)
    }

    private fun samplePreset(
        preset: DailyAsciiPreset,
        nx: Float,
        ny: Float,
        ax: Float,
        c: Int,
        r: Int
    ): Float {
        return when (preset) {
            DailyAsciiPreset.SATURN -> {
                val planet = (0.46f - hypot(ax * 0.96f, ny * 1.15f)) * 2.8f
                val rx = ax * 0.72f + ny * 0.36f
                val ry = ny * 2.05f - ax * 0.36f
                val ringDist = abs(hypot(rx, ry) - 0.82f)
                val ring = if (ringDist < 0.14f && hypot(ax, ny) < 1.32f && (ny > 0.04f || planet < 0.15f)) {
                    (1f - ringDist / 0.14f) * 0.86f
                } else 0f
                val stars = if (starHash(c, r, 0x7FL)) 0.32f else 0f
                max(max(planet, ring), stars)
            }
            DailyAsciiPreset.EVENT_HORIZON -> {
                val d = hypot(ax * 0.9f, ny * 1.25f)
                val core = if (d < 0.32f) 0f else expDecay(abs(d - 0.44f), 9f)
                val disk = expDecay(abs(ny * 1.4f - sin(ax * 1.5f) * 0.06f), 11f) * (1.1f - abs(ax) * 0.45f)
                val lensing = expDecay(abs(d - 0.56f), 16f) * 0.65f
                max(core, max(disk, lensing))
            }
            DailyAsciiPreset.SPIRAL_GALAXY -> {
                val rDist = hypot(ax * 0.85f, ny * 1.2f)
                val theta = atan2(ny * 1.2f, ax * 0.85f)
                val arm = cos(2f * theta - rDist * 6.5f) * 0.5f + 0.5f
                val core = expDecay(rDist, 4.2f)
                val spiral = arm * expDecay(rDist, 1.5f) * 0.85f
                max(core, spiral)
            }
            DailyAsciiPreset.LUNAR_SURFACE -> {
                val sphere = (0.72f - hypot(ax * 0.95f, ny * 1.05f)) * 2.5f
                if (sphere <= 0f) {
                    if (starHash(c, r, 0x7FL)) 0.3f else 0f
                } else {
                    val crater1 = abs(hypot(ax + 0.25f, ny + 0.2f) - 0.18f) < 0.05f
                    val crater2 = abs(hypot(ax - 0.3f, ny - 0.15f) - 0.13f) < 0.04f
                    val shade = (0.55f - ax * 0.42f + (if (crater1 || crater2) -0.25f else 0.08f))
                    (shade * sphere.coerceAtMost(1f)).coerceIn(0.08f, 1f)
                }
            }
            DailyAsciiPreset.ALPINE_RANGE -> {
                val ridge1 = 0.20f - abs(nx + 0.35f) * 0.85f + sin(nx * 9f) * 0.06f
                val ridge2 = 0.38f - abs(nx - 0.28f) * 0.95f + cos(nx * 11f) * 0.05f
                val peak = max(ridge1, ridge2)
                when {
                    -ny > peak + 0.12f -> if (starHash(c, r, 0x7FL)) 0.32f else 0f
                    -ny > peak - 0.06f -> 0.92f
                    else -> (0.35f + 0.45f * sin(nx * 14f + ny * 6f)).coerceIn(0.15f, 0.78f)
                }
            }
            DailyAsciiPreset.JELLYFISH -> {
                val bell = (0.52f - hypot(ax * 0.8f, (ny + 0.32f) * 1.35f)) * 2.4f
                val inBell = ny < -0.05f && bell > 0f
                val tentacleWave = sin(ny * 10f + ax * 4f) * 0.07f
                val tentacles = if (ny >= -0.05f && abs(ax) < 0.55f) {
                    val colMatch = abs(((ax + 0.55f + tentacleWave) * 5.2f) % 1f - 0.5f)
                    if (colMatch < 0.18f) (1f - ny) * 0.65f else 0f
                } else 0f
                if (inBell) bell.coerceAtMost(0.95f) else tentacles
            }
            DailyAsciiPreset.BUTTERFLY -> {
                val x = abs(ax)
                val body = if (x < 0.06f && abs(ny) < 0.58f) 0.95f else 0f
                val upperWing = (0.52f - hypot((x - 0.48f) * 1.1f, (ny + 0.22f) * 1.3f)) * 2.2f
                val lowerWing = (0.36f - hypot((x - 0.36f) * 1.25f, (ny - 0.34f) * 1.35f)) * 2.2f
                val spot = if (hypot(x - 0.52f, ny + 0.24f) < 0.13f) 0.25f else 0f
                max(body, (max(upperWing, lowerWing) - spot).coerceAtLeast(0f))
            }
            DailyAsciiPreset.BONSAI -> {
                val trunk = if (ny > -0.15f && ny < 0.72f && abs(ax - sin(ny * 4f) * 0.14f) < 0.08f) 0.85f else 0f
                val pot = if (ny in 0.68f..0.90f && abs(ax) < 0.44f) 0.68f else 0f
                val canopy1 = (0.42f - hypot((ax + 0.28f) * 0.9f, (ny + 0.32f) * 1.6f)) * 2.2f
                val canopy2 = (0.38f - hypot((ax - 0.34f) * 0.95f, (ny + 0.12f) * 1.7f)) * 2.1f
                max(max(trunk, pot), max(canopy1, canopy2))
            }
            DailyAsciiPreset.RETRO_TERMINAL -> {
                val outer = abs(ax) < 0.92f && abs(ny) < 0.84f
                val border = outer && (abs(ax) > 0.84f || abs(ny) > 0.76f)
                val prompt = abs(ny + 0.18f) < 0.10f && ax in -0.58f..0.38f && ((c + r) % 2 == 0)
                val stand = ny > 0.76f && abs(ax) < 0.26f
                when {
                    border -> 0.88f
                    prompt -> 0.96f
                    stand -> 0.65f
                    outer -> 0.14f
                    else -> 0f
                }
            }
            DailyAsciiPreset.HOURGLASS -> {
                val cap = abs(ny) > 0.78f && abs(ny) < 0.90f && abs(ax) < 0.68f
                val coneWidth = (abs(ny) * 0.75f + 0.06f)
                val glass = abs(abs(ax) - coneWidth) < 0.07f && abs(ny) <= 0.78f
                val sand = abs(ax) < coneWidth * 0.82f && ((ny > 0.32f && ny < 0.75f) || (ny in -0.35f..-0.06f))
                val trickle = abs(ax) < 0.03f && ny in -0.06f..0.35f
                when {
                    cap -> 0.92f
                    glass -> 0.85f
                    sand || trickle -> 0.62f
                    else -> 0f
                }
            }
            DailyAsciiPreset.LIGHTHOUSE -> {
                val towerW = 0.12f + (ny + 0.5f) * 0.12f
                val tower = ny in -0.45f..0.85f && abs(ax) < towerW
                val lantern = ny in -0.64f..-0.45f && abs(ax) < 0.14f
                val beam = ax > 0.12f && abs((ny + 0.55f) - ax * 0.14f) < (0.06f + ax * 0.22f)
                val stripe = ((r / 3) % 2 == 0)
                when {
                    lantern -> 1.0f
                    beam -> (0.78f - ax * 0.38f).coerceAtLeast(0.15f)
                    tower -> if (stripe) 0.82f else 0.45f
                    ny > 0.80f -> 0.42f
                    else -> 0f
                }
            }
            DailyAsciiPreset.TOPOLOGY_TORUS -> {
                val tx = ax * 0.88f
                val ty = ny * 1.25f
                val ring = hypot(tx, ty)
                val tube = 0.34f - abs(ring - 0.62f)
                if (tube <= 0f) 0f else {
                    val norm = (tube / 0.34f).coerceIn(0f, 1f)
                    val shading = 0.55f + 0.45f * sin(atan2(ty, tx) * 2f - tx * 3f)
                    (sqrt(norm) * shading).coerceIn(0.12f, 1f)
                }
            }
        }
    }

    private fun starHash(c: Int, r: Int, mask: Long): Boolean {
        val mixed = ((c.toLong() * 2654435761L) xor (r.toLong() * 2246822519L))
        val avalanche = (mixed xor (mixed ushr 16)) * 0x45d9f3bL
        return ((avalanche xor (avalanche ushr 16)) and mask) == 0L
    }

    private fun expDecay(d: Float, k: Float): Float =
        kotlin.math.exp((-d * k).toDouble()).toFloat()
}

/**
 * Spec §4: Home V2 cached 84x32 Daily ASCII Art with subtle idle life and touch repulsion.
 */
@Composable
fun DailyAsciiArtCanvas(
    preset: DailyAsciiPreset,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = rememberReducedMotion()
) {
    val grid = remember(preset) { DailyAsciiArtGenerator.getCached(preset) }
    val density = LocalDensity.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val spaceMono = remember(context) {
        ResourcesCompat.getFont(context, R.font.space_mono_bold) ?: Typeface.MONOSPACE
    }
    val paint = remember(density, spaceMono) {
        AndroidPaint().apply {
            isAntiAlias = true
            typeface = spaceMono
            textSize = with(density) { 6.5.sp.toPx() }
            textAlign = AndroidPaint.Align.CENTER
        }
    }

    var touchPoint by remember { mutableStateOf<Offset?>(null) }
    var elapsedMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) return@LaunchedEffect
        val start = System.nanoTime()
        var lastRender = 0L
        while (isActive) {
            withFrameMillis { frameMs ->
                val targetStep = if (touchPoint != null) 33L else 66L // ~30fps touch / 15fps idle
                if (frameMs - lastRender >= targetStep) {
                    lastRender = frameMs
                    elapsedMs = (System.nanoTime() - start) / 1_000_000L
                }
            }
        }
    }

    val radiusPx = with(density) { 37.dp.toPx() }
    val maxPushPx = with(density) { 9.5.dp.toPx() }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(192.dp)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = { offset ->
                        touchPoint = offset
                        tryAwaitRelease()
                        touchPoint = null
                    }
                )
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { touchPoint = it },
                    onDrag = { change, _ -> touchPoint = change.position },
                    onDragEnd = { touchPoint = null },
                    onDragCancel = { touchPoint = null }
                )
            }
            .semantics { contentDescription = "Daily ASCII artwork: ${preset.displayName}" }
    ) {
        val cellW = size.width / grid.cols
        val cellH = size.height / grid.rows
        val phase = (elapsedMs / 1000f) * 1.6f
        val tp = touchPoint

        drawIntoCanvas { canvas ->
            for (r in 0 until grid.rows) {
                for (c in 0 until grid.cols) {
                    val idx = r * grid.cols + c
                    val ch = grid.chars[idx]
                    if (ch == ' ') continue
                    val intensity = grid.intensities[idx]
                    var px = (c + 0.5f) * cellW
                    var py = (r + 0.72f) * cellH

                    if (!reducedMotion) {
                        py += sin(phase + c * 0.16f) * 0.65.dp.toPx()
                    }

                    if (tp != null) {
                        val dx = px - tp.x
                        val dy = py - tp.y
                        val dist = hypot(dx, dy)
                        if (dist in 0.5f..radiusPx) {
                            val falloff = 1f - (dist / radiusPx)
                            val push = falloff * falloff * maxPushPx
                            px += (dx / dist) * push
                            py += (dy / dist) * push
                        }
                    }

                    val idleOpacity = if (reducedMotion) 0.96f else 0.90f + 0.10f * sin(phase * 1.2f + r * 0.25f)
                    val alpha = (intensity * idleOpacity * 255f).roundToInt().coerceIn(32, 245)
                    val isAccent = intensity > 0.78f
                    paint.color = if (isAccent) {
                        android.graphics.Color.argb(alpha, 164, 199, 255)
                    } else {
                        android.graphics.Color.argb(alpha, 232, 232, 232)
                    }
                    canvas.nativeCanvas.drawText(ch.toString(), px, py, paint)
                }
            }
        }
    }
}

private data class StencilMask(
    val cols: Int,
    val rows: Int,
    val mask: BooleanArray
)

private fun buildHelloThereMask(typeface: Typeface, cols: Int = 64, rows: Int = 30): StencilMask {
    val scale = 2
    val bmp = Bitmap.createBitmap(cols * scale, rows * scale, Bitmap.Config.ALPHA_8)
    val c = AndroidCanvas(bmp)
    val p = AndroidPaint().apply {
        isAntiAlias = true
        this.typeface = typeface
        color = android.graphics.Color.WHITE
        textSize = rows * scale * 0.46f
        textAlign = AndroidPaint.Align.CENTER
        letterSpacing = -0.02f
    }
    c.drawText("Hello", cols * scale * 0.5f, rows * scale * 0.43f, p)
    c.drawText("there.", cols * scale * 0.5f, rows * scale * 0.89f, p)
    val mask = BooleanArray(cols * rows)
    for (y in 0 until rows) {
        for (x in 0 until cols) {
            val alpha = (bmp.getPixel(x * scale + 1, y * scale + 1) ushr 24) and 0xFF
            mask[y * cols + x] = alpha > 110
        }
    }
    bmp.recycle()
    return StencilMask(cols, rows, mask)
}

private const val LIVING_GLYPHS = ".:;+=*#%@01"

/**
 * Spec §3.1: V7.4 Living ASCII "Hello / there." sand-and-glue greeting.
 * Vertical falling ASCII tiles adhere to the greeting stencil while excess falls away.
 */
@Composable
fun LivingAsciiGreetingCanvas(
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = rememberReducedMotion()
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val density = LocalDensity.current
    val spaceMonoBold = remember(context) {
        ResourcesCompat.getFont(context, R.font.space_mono_bold) ?: Typeface.DEFAULT_BOLD
    }
    val stencil = remember(spaceMonoBold) { buildHelloThereMask(spaceMonoBold) }
    val paint = remember(density, spaceMonoBold) {
        AndroidPaint().apply {
            isAntiAlias = true
            typeface = spaceMonoBold
            textSize = with(density) { 6.2.sp.toPx() }
            textAlign = AndroidPaint.Align.CENTER
        }
    }

    var touchPoint by remember { mutableStateOf<Offset?>(null) }
    var elapsedMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            elapsedMs = 4500L
            return@LaunchedEffect
        }
        val start = System.nanoTime()
        while (isActive) {
            withFrameMillis {
                elapsedMs = (System.nanoTime() - start) / 1_000_000L
            }
        }
    }

    val radiusPx = with(density) { 65.dp.toPx() }
    val maxPushPx = with(density) { 37.5.dp.toPx() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { touchPoint = it },
                    onDrag = { change, _ -> touchPoint = change.position },
                    onDragEnd = { touchPoint = null },
                    onDragCancel = { touchPoint = null }
                )
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = { offset ->
                        touchPoint = offset
                        tryAwaitRelease()
                        touchPoint = null
                    }
                )
            }
            .semantics { contentDescription = "Hello there." }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cellW = size.width / stencil.cols
            val cellH = size.height / stencil.rows
            val fallProgress = (elapsedMs / 4300f).coerceIn(0f, 1f)
            val shimmerStep = (elapsedMs / 140L).toInt()
            val waveTime = elapsedMs / 1000f
            val breathe = if (reducedMotion) 0f else sin(waveTime * 1.4f) * 1.8.dp.toPx()
            val tp = touchPoint

            drawIntoCanvas { canvas ->
                for (r in 0 until stencil.rows) {
                    for (c in 0 until stencil.cols) {
                        val idx = r * stencil.cols + c
                        val targetFilled = stencil.mask[idx]
                        val colPhase = ((c * 19 + r * 7) % 13) / 26f
                        val tileProgress = ((fallProgress * 1.45f) - colPhase).coerceIn(0f, 1f)

                        if (targetFilled) {
                            val startY = -cellH * 2f - ((c * 11) % 5) * cellH
                            val targetY = (r + 0.78f) * cellH + breathe
                            var px = (c + 0.5f) * cellW
                            var py = startY + (targetY - startY) * (1f - (1f - tileProgress) * (1f - tileProgress))

                            if (!reducedMotion && tileProgress >= 0.98f) {
                                py += sin(waveTime * 2.1f + c * 0.25f) * 1.35f + sin(waveTime * 1.3f + r * 0.35f) * 0.5f
                            }

                            if (tp != null) {
                                val dx = px - tp.x
                                val dy = py - tp.y
                                val dist = hypot(dx, dy)
                                if (dist in 0.5f..radiusPx) {
                                    val f = 1f - dist / radiusPx
                                    val push = f * f * maxPushPx
                                    px += (dx / dist) * push
                                    py += (dy / dist) * push
                                }
                            }

                            val shimmerSeed = (c * 31 + r * 17 + shimmerStep) % 40
                            val glyphIdx = if (shimmerSeed == 0) {
                                (c + r + shimmerStep) % LIVING_GLYPHS.length
                            } else {
                                4 + ((c * 3 + r * 5) % (LIVING_GLYPHS.length - 4))
                            }
                            paint.color = android.graphics.Color.argb(235, 232, 232, 232)
                            canvas.nativeCanvas.drawText(LIVING_GLYPHS[glyphIdx].toString(), px, py, paint)
                        } else if (!reducedMotion && fallProgress < 0.95f && ((c + r) % 7 == 0)) {
                            // Excess falling sand tiles dropping away cleanly below the stencil
                            val excessY = ((fallProgress * 1.4f + ((c * 13 + r * 5) % 10) / 10f) % 1f) * size.height
                            val alpha = ((1f - fallProgress) * 95f).roundToInt().coerceIn(0, 95)
                            paint.color = android.graphics.Color.argb(alpha, 133, 133, 133)
                            canvas.nativeCanvas.drawText(".", (c + 0.5f) * cellW, excessY, paint)
                        }
                    }
                }
            }
        }
    }
}
