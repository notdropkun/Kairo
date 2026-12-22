package com.kairos.app.ui.kairos2

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Rect as PixelRect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import com.kairos.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

internal enum class OnboardingScene { GREETING, NAME, AWAKENING }

internal data class AsciiOnboardingLayout(
    val greeting: Rect,
    val greetingNext: Rect,
    val nameTitle: Rect,
    val nameField: Rect,
    val nameNext: Rect
)

private data class Grain(val position: Offset, val size: Float, val ink: Int, val letter: String? = null)

private fun sampleLabel(label: String, center: Offset, textSize: Float, paint: Paint): List<Grain> {
    paint.textSize = textSize
    val advance = paint.measureText("M")
    val start = center.x - label.length * advance / 2 + advance / 2
    return label.mapIndexedNotNull { index, character ->
        if (character.isWhitespace()) null
        else Grain(Offset(start + index * advance, center.y), textSize, SILVER, character.toString())
    }
}

private fun sampleText(
    lines: List<String>, center: Offset, textSize: Float, spacing: Float, paint: Paint, ink: Int
): List<Grain> {
    paint.textSize = textSize
    val width = (lines.maxOf { paint.measureText(it) } + textSize).roundToInt().coerceAtLeast(1)
    val height = (textSize * (lines.size + 1)).roundToInt().coerceAtLeast(1)
    val mask = Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8)
    val canvas = AndroidCanvas(mask)
    lines.forEachIndexed { index, line ->
        canvas.drawText(line, (width - paint.measureText(line)) / 2, (index + 1) * textSize, paint)
    }
    val coverage = IntArray(width * height)
    mask.getPixels(coverage, 0, width, 0, 0, width, height)
    mask.recycle()
    var top = height
    var bottom = 0
    for (index in coverage.indices) {
        if (coverage[index] ushr 24 > 96) {
            top = minOf(top, index / width)
            bottom = maxOf(bottom, index / width)
        }
    }
    return buildList {
        val step = spacing.roundToInt().coerceAtLeast(2)
        for (y in top..bottom step step) {
            for (x in 0 until width step step) {
                if (coverage[y * width + x] ushr 24 > 96) {
                    add(Grain(Offset(center.x + x - width / 2f, center.y + y - (top + bottom) / 2f), step * 1.43f, ink))
                }
            }
        }
    }
}

private fun sampleOutline(bounds: Rect, corner: Float, spacing: Float, ink: Int): List<Grain> {
    val radius = minOf(corner, bounds.width / 2, bounds.height / 2)
    val path = android.graphics.Path().apply {
        addRoundRect(bounds.left, bounds.top, bounds.right, bounds.bottom, radius, radius, android.graphics.Path.Direction.CW)
    }
    val pathMeasure = android.graphics.PathMeasure(path, true)
    val coordinates = FloatArray(2)
    val count = (pathMeasure.length / spacing).roundToInt().coerceAtLeast(1)
    return List(count) { index ->
        pathMeasure.getPosTan(index * pathMeasure.length / count, coordinates, null)
        Grain(Offset(coordinates[0], coordinates[1]), spacing * 1.25f, ink)
    }
}

private const val GLYPHS = ".:;+x*#%01"
private val glyphs = GLYPHS.map { it.toString() }
private const val SILVER = 0xE6EAF4
private const val SAPPHIRE = 0xA4C7FF
private const val AMETHYST = 0xC4A9FF

/** One uploaded image, sampled as independently timed columns. There is no text layout during rain. */
private class RainAtlas(width: Int, height: Int, density: Float, typeface: Typeface?) {
    private val columns = AsciiIntroGeometry.rainColumns(width.toFloat(), density)
    private val stripHeight = (height * 1.12f).roundToInt().coerceAtLeast(1)
    private val bitmap = Bitmap.createBitmap(width, stripHeight, Bitmap.Config.ARGB_8888)
    private val strips = List(columns) { index ->
        PixelRect(index * width / columns, 0, (index + 1) * width / columns, stripHeight)
    }
    private val delays = FloatArray(columns)
    private val durations = FloatArray(columns)
    private val destination = RectF()
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    init {
        val canvas = AndroidCanvas(bitmap)
        val rng = Random(710)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textAlign = Paint.Align.CENTER
        }
        strips.forEachIndexed { index, strip ->
            val cell = strip.width().toFloat()
            delays[index] = rng.nextFloat() * 0.32f
            durations[index] = 2.20f + rng.nextFloat() * 0.38f
            paint.textSize = cell * 1.3f
            var y = cell
            canvas.save()
            canvas.clipRect(strip)
            while (y < stripHeight) {
                paint.color = (rng.nextInt(90, 235) shl 24) or
                    if (index % 9 == 0) SAPPHIRE else SILVER
                canvas.drawText(glyphs[rng.nextInt(glyphs.size)], strip.exactCenterX(), y, paint)
                y += cell * (1.35f + rng.nextFloat() * 0.65f)
            }
            canvas.restore()
        }
    }

    fun draw(canvas: AndroidCanvas, seconds: Float, height: Float) {
        strips.forEachIndexed { index, strip ->
            val t = ((seconds - delays[index]) / durations[index]).coerceIn(0f, 1f)
            if (t == 0f || t == 1f) return@forEachIndexed
            val y = -stripHeight + (height + stripHeight) * t * (0.62f + 0.38f * t)
            destination.set(strip.left.toFloat(), y, strip.right.toFloat(), y + stripHeight)
            canvas.drawBitmap(bitmap, strip, destination, bitmapPaint)
        }
    }
}

// Each stencil slot owns the grain that lands in it. The same indices carry the particles
// from their opening positions to the name controls, even when the keyboard resizes the scene.
@Composable
internal fun OnboardingAsciiField(
    scene: OnboardingScene,
    layout: AsciiOnboardingLayout,
    reducedMotion: Boolean,
    leaving: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val bold = remember(context) { ResourcesCompat.getFont(context, R.font.space_mono_bold) }
    val density = LocalDensity.current.density
    val viewport = remember { mutableStateOf(IntSize.Zero) }
    val rain by produceState<RainAtlas?>(null, viewport.value, density, bold, reducedMotion) {
        val bounds = viewport.value
        if (!reducedMotion && bounds.width >= 42 && bounds.height >= 32) {
            value = withContext(Dispatchers.Default) { RainAtlas(bounds.width, bounds.height, density, bold) }
        } else value = null
    }
    val random = remember { Random(74).let { rng -> FloatArray(2048) { rng.nextFloat() } } }
    val clock = remember { mutableStateOf(0f) }
    val morph = remember { Animatable(if (scene == OnboardingScene.GREETING) 0f else 1f) }
    val dissolve = remember { Animatable(if (leaving) 1f else 0f) }
    val touch = remember { mutableStateOf(Offset.Unspecified) }
    val touchReleasedAt = remember { mutableStateOf(0f) }
    val rainReady = rain != null

    LaunchedEffect(scene, reducedMotion) {
        val target = if (scene == OnboardingScene.GREETING) 0f else 1f
        if (reducedMotion) morph.snapTo(target) else morph.animateTo(target, tween(680))
    }
    LaunchedEffect(leaving, reducedMotion) {
        val target = if (leaving) 1f else 0f
        if (reducedMotion) dissolve.snapTo(target) else dissolve.animateTo(target, tween(650))
    }
    LaunchedEffect(reducedMotion, rainReady, leaving) {
        if (!reducedMotion && rainReady && !leaving) {
            val elapsed = clock.value
            val first = withFrameNanos { it }
            var previous = first
            while (isActive) {
                withFrameNanos { now ->
                    val interval = if (clock.value < 4f || touch.value != Offset.Unspecified) 0L else 50_000_000L
                    if (now - previous >= interval) {
                        clock.value = elapsed + (now - first) / 1_000_000_000f
                        if (clock.value - touchReleasedAt.value > .6f) touch.value = Offset.Unspecified
                        previous = now
                    }
                }
            }
        }
    }

    val touchModifier = if (reducedMotion) Modifier else Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            touch.value = down.position
            touchReleasedAt.value = Float.POSITIVE_INFINITY
            try {
                do {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                    if (change != null) touch.value = change.position
                } while (change?.pressed == true)
            } finally {
                touchReleasedAt.value = clock.value
            }
        }
    }

    Canvas(modifier.onSizeChanged { viewport.value = it }.then(touchModifier).drawWithCache {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = bold }
        val opening = (
            sampleText(listOf("Hello", "there."), layout.greeting.center,
                minOf(86.sp.toPx(), layout.greeting.width / 3.8f, layout.greeting.height * .45f), 3.5.dp.toPx(), paint, SILVER) +
            sampleOutline(layout.greetingNext, 18.dp.toPx(), 3.6.dp.toPx(), AMETHYST) +
            sampleLabel("Next", layout.greetingNext.center, 17.sp.toPx(), paint)
        ).sortedWith(compareBy({ it.position.x }, { it.position.y }))
        val name = (
            sampleLabel("Write your name", layout.nameTitle.center,
                minOf(23.sp.toPx(), layout.nameTitle.width / 10f, layout.nameTitle.height * .85f), paint) +
            sampleOutline(layout.nameField, 6.dp.toPx(), 3.3.dp.toPx(), SAPPHIRE) +
            sampleOutline(layout.nameNext, 18.dp.toPx(), 3.6.dp.toPx(), AMETHYST) +
            sampleLabel("Next", layout.nameNext.center, 17.sp.toPx(), paint)
        ).sortedWith(compareBy({ it.position.x }, { it.position.y }))
        val radius = 65.dp.toPx()
        val push = 9.dp.toPx()
        val waveX = .4.dp.toPx()
        val waveY = .7.dp.toPx()

        onDrawBehind {
            val time = clock.value
            val exit = dissolve.value
            val amount = morph.value
            val canvas = drawContext.canvas.nativeCanvas
            val tip = touch.value
            val spring = (1f - (time - touchReleasedAt.value).coerceAtLeast(0f) / 0.6f).coerceIn(0f, 1f)

            fun drawGrain(index: Int, spot: Offset, glyphSize: Float, ink: Int, opacity: Float, alive: Boolean, letter: String? = null) {
                if (spot.y < -glyphSize || spot.y > size.height + glyphSize || opacity <= 0f) return
                val seed = random[index % random.size]
                val wave = if (alive && !reducedMotion) sin(time * (1.25f + seed) + index * 1.7f) else 0f
                val delta = if (spring > 0f && tip != Offset.Unspecified) spot - tip else Offset.Zero
                val distance = if (delta == Offset.Zero) 0f else hypot(delta.x, delta.y)
                val pressure = if (alive && distance in 0.1f..radius) {
                    (1f - distance / radius) * push * spring * spring / distance
                } else 0f
                // Only a small changing subset swaps glyphs at a time.
                val shift = if (alive && !reducedMotion && seed < 0.12f) (time * 2 + index).toInt() else index
                val glyph = letter ?: glyphs[(shift + (seed * 100).toInt()) % glyphs.size]
                paint.textSize = glyphSize
                paint.color = ((opacity * 255).roundToInt().coerceIn(0, 255) shl 24) or ink
                canvas.drawText(glyph, spot.x - glyphSize * 0.31f + delta.x * pressure + wave * waveX,
                    spot.y + glyphSize * 0.32f + delta.y * pressure + wave * waveY, paint)
            }

            if (!reducedMotion && time < 3f && amount < .03f && exit == 0f) rain?.draw(canvas, time, size.height)
            if (opening.isEmpty() || name.isEmpty() || exit >= 1f) return@onDrawBehind
            val count = maxOf(opening.size, name.size)
            val settled = reducedMotion || time >= 3f
            val bendScale = sin(amount * PI.toFloat()) * size.width * 0.16f
            val screenHeight = size.height.coerceAtLeast(1f)
            for (i in 0 until count) {
                val seed = random[i % random.size]
                val sourceIndex = i * opening.size / count
                val targetIndex = i * name.size / count
                val source = opening[sourceIndex]
                val target = name[targetIndex]
                val firstSource = i == 0 || (i - 1) * opening.size / count != sourceIndex
                val firstTarget = i == 0 || (i - 1) * name.size / count != targetIndex
                if ((amount == 0f && !firstSource) || (amount == 1f && !firstTarget)) continue

                val top = -size.height * (0.035f + seed * 0.12f)
                val fall = if (settled) 1f else AsciiIntroGeometry.fall(time, seed * 0.32f,
                    1.15f + source.position.y / screenHeight * 0.92f)
                val origin = Offset(source.position.x, top + (source.position.y - top) * fall)
                val bend = bendScale * (seed - 0.5f)
                val drop = (exit - seed * 0.15f).coerceAtLeast(0f)
                val spot = origin + (target.position - origin) * amount +
                    Offset(0f, bend + size.height * drop * drop)
                val opacity = (if (firstSource) 1f else amount) *
                    (if (firstTarget) 1f else 1f - amount) * (1f - exit)
                val glyph = if (amount < 0.5f) source else target
                drawGrain(i, spot, source.size + (target.size - source.size) * amount,
                    glyph.ink, opacity, fall == 1f && exit == 0f, glyph.letter)
            }
        }
    }) {}
}
