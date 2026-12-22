package com.kairos.app.ui.kairos2

import android.graphics.Paint
import android.graphics.Path
import android.graphics.Region
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import com.kairos.app.R

private class RailFace(
    val a: Offset, val b: Offset, val c: Offset, val d: Offset,
    val from: Float, val until: Float, val color: Color
) {
    val path = Path()

    fun outline(progress: Float): Path {
        val endA = lerp(a, d, progress)
        val endB = lerp(b, c, progress)
        return path.apply {
            rewind()
            moveTo(a.x, a.y)
            lineTo(b.x, b.y)
            lineTo(endB.x, endB.y)
            lineTo(endA.x, endA.y)
            close()
        }
    }
}

private data class RailGlyph(val x: Float, val y: Float, val position: Float, val color: Color)

@Composable
internal fun KairoCompileRail(modifier: Modifier = Modifier, onFinished: () -> Unit = {}) {
    val finish by rememberUpdatedState(onFinished)
    if (rememberReducedMotion()) {
        Image(painterResource(R.drawable.ic_timefold), contentDescription = null, modifier = modifier)
        LaunchedEffect(Unit) { finish() }
        return
    }
    val frost = Kairos2Tokens.OffWhite
    val blue = Kairos2Tokens.Sapphire
    val faces = remember(frost, blue) {
        listOf(
            RailFace(Offset(44f, 80f), Offset(72f, 44f), Offset(215f, 44f), Offset(188f, 80f), 0f, .24f, frost),
            RailFace(Offset(188f, 80f), Offset(195f, 80f), Offset(72f, 176f), Offset(64f, 176f), .24f, .48f, frost),
            RailFace(Offset(72f, 176f), Offset(44f, 212f), Offset(187f, 212f), Offset(215f, 176f), .48f, .69f, frost),
            RailFace(Offset(215f, 176f), Offset(154f, 176f), Offset(44f, 80f), Offset(105f, 80f), .69f, 1f, blue)
        )
    }
    val glyphs = remember(faces) {
        val clip = Region(0, 0, 256, 256)
        val filled = faces.map { Region().apply { setPath(it.outline(1f), clip) } }
        buildList {
            for (row in 0..37) for (column in 0..38) {
                val x = 44f + column * 4.5f
                val y = 44f + row * 4.5f
                val face = filled.indices.lastOrNull { filled[it].contains(x.toInt(), y.toInt()) } ?: continue
                val across = ((x - 44f) / 171f).coerceIn(0f, 1f)
                val down = ((y - 80f) / 96f).coerceIn(0f, 1f)
                val position = when (face) {
                    0 -> .24f * across
                    1 -> .24f + .24f * down
                    2 -> .48f + .21f * across
                    else -> .69f + .31f * (1f - down)
                }
                add(RailGlyph(x, y, position, faces[face].color))
            }
        }
    }
    val paint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textSize = 5f
            textAlign = Paint.Align.CENTER
        }
    }
    val elapsed = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        elapsed.animateTo(1.6f, tween(1600, easing = LinearEasing))
        finish()
    }

    Canvas(modifier) {
        val seconds = elapsed.value
        val scan = railEase((seconds - .035f) / 1.03f)
        val fill = railEase((seconds - .48f) / 1.07f)
        val canvas = drawContext.canvas.nativeCanvas
        val saved = canvas.save()
        val scale = size.minDimension / 256f
        canvas.translate((size.width - 256f * scale) / 2f, (size.height - 256f * scale) / 2f)
        canvas.scale(scale, scale)
        faces.forEach { face ->
            val progress = ((fill - face.from) / (face.until - face.from)).coerceIn(0f, 1f)
            if (progress > 0f) {
                paint.color = face.color.toArgb()
                canvas.drawPath(face.outline(progress), paint)
            }
        }
        glyphs.forEachIndexed { index, glyph ->
            val opacity = railSmooth((scan - glyph.position + .026f) / .05f) *
                (1f - railSmooth((fill - glyph.position + .025f) / .06f))
            if (opacity > .005f) {
                paint.color = glyph.color.copy(alpha = opacity).toArgb()
                canvas.drawText(RailCharacters[(index * 7 + (seconds * 24).toInt()) % RailCharacters.size],
                    glyph.x, glyph.y + 1.5f, paint)
            }
        }
        if (scan > 0f && scan < .99f) {
            val faceIndex = faces.indexOfFirst { scan < it.until }
            val face = faces[faceIndex]
            val end = if (faceIndex == 1) face.c else face.d
            val tip = lerp(face.a, end, (scan - face.from) / (face.until - face.from))
            paint.color = frost.toArgb()
            canvas.drawCircle(tip.x, tip.y, 1.2f, paint)
        }
        canvas.restoreToCount(saved)
    }
}

private val RailCharacters = listOf("0", "1", ":", "+", "=", "#")

private fun railEase(value: Float): Float {
    val t = value.coerceIn(0f, 1f)
    return t * t * t * (t * (t * 6f - 15f) + 10f)
}

private fun railSmooth(value: Float): Float {
    val t = value.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
