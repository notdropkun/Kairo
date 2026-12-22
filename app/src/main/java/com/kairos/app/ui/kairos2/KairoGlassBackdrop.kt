package com.kairos.app.ui.kairos2

import android.os.Build
import android.graphics.RuntimeShader
import android.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** Captures only the page beneath the chrome; never captures header/dock themselves. */
@Stable
class KairoBackdrop(val layer:GraphicsLayer) {
    var origin by mutableStateOf(Offset.Zero)
}
val LocalKairoBackdrop = compositionLocalOf<KairoBackdrop?> { null }

@Composable
fun rememberKairoBackdrop(): KairoBackdrop {
    val layer=rememberGraphicsLayer()
    return remember(layer) { KairoBackdrop(layer) }
}
fun Modifier.captureKairoBackdrop(backdrop: KairoBackdrop):Modifier=
    onGloballyPositioned { backdrop.origin=it.positionInRoot() }.drawWithContent {
        backdrop.layer.record { this@drawWithContent.drawContent() }
        drawLayer(backdrop.layer)
    }

/**
 * Sample actual scrolling content underneath this chrome. API 31+ blur is clipped
 * to the surface; API 29/30 use transparent tint, never screenshot readback.
 */
@Composable
fun KairoGlassSample(modifier:Modifier=Modifier, edgeLens: Boolean = false) {
    val backdrop=LocalKairoBackdrop.current ?: return
    if(Build.VERSION.SDK_INT<31) return
    var origin by remember { mutableStateOf(Offset.Zero) }
    val px=with(LocalDensity.current) { 8.dp.toPx() }
    val blur=remember(px) { BlurEffect(px,px,TileMode.Clamp) }
    val lens = remember(edgeLens) {
        if (edgeLens && Build.VERSION.SDK_INT >= 33 && !Build.MODEL.contains("sdk_gphone", ignoreCase = true))
            runCatching { dockLensShader() }.getOrNull()
        else null
    }
    Canvas(modifier.onSizeChanged { size ->
        if (Build.VERSION.SDK_INT >= 33) lens?.setFloatUniform("extent", size.width.toFloat(), size.height.toFloat())
    }.onGloballyPositioned { origin=it.positionInRoot() }.graphicsLayer {
        renderEffect=if (lens != null && Build.VERSION.SDK_INT >= 33) {
            RenderEffect.createRuntimeShaderEffect(lens, "page").asComposeRenderEffect()
        } else blur
        clip=true
    }) {
        if (backdrop.layer.size.width>0 && backdrop.layer.size.height>0) {
            val relative=backdrop.origin-origin
            translate(relative.x,relative.y) { drawLayer(backdrop.layer) }
        }
    }
}


/** Fade the captured page across the full chrome, not only the system inset.
 * Drawn behind interactive controls; no input interception or screenshot readback.
 */
@Composable
fun KairoChromeBackdrop(modifier: Modifier, top: Boolean, reducedMotion: Boolean) {
    val mask = if (top) listOf(Color.Black, Color.Black, Color.Transparent)
        else listOf(Color.Transparent, Color.Black, Color.Black)
    val tint = if (top) Brush.verticalGradient(
        0f to Color(0xD91B2C46), 0.65f to Color(0xB6111925), 1f to Color.Transparent
    ) else Brush.verticalGradient(
        0f to Color.Transparent, 0.42f to Color(0xB010151D), 1f to Color(0xE610141A)
    )
    Box(modifier) {
        if (Build.VERSION.SDK_INT >= 31 && !reducedMotion) {
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(Brush.verticalGradient(mask), blendMode = BlendMode.DstIn)
                    }
            ) { KairoGlassSample(Modifier.fillMaxSize()) }
        }
        Box(Modifier.fillMaxSize().background(tint))
    }
}

@androidx.annotation.RequiresApi(33)
private fun dockLensShader(): RuntimeShader = RuntimeShader("""
    uniform shader page;
    uniform float2 extent;
    half4 main(float2 p) {
        float radius = extent.y * 0.5;
        float2 q = p - extent * 0.5;
        float2 n = float2(q.x - clamp(q.x, -extent.x * 0.5 + radius, extent.x * 0.5 - radius), q.y);
        float d = length(n);
        float edge = smoothstep(radius * 0.68, radius, d);
        float2 sampleAt = p - n / max(d, 1.0) * edge * edge * radius * 0.15;
        float r = max(1.0, radius * 0.045);
        return page.eval(sampleAt) * 0.50 +
            (page.eval(sampleAt + float2(r, 0.0)) + page.eval(sampleAt - float2(r, 0.0)) +
             page.eval(sampleAt + float2(0.0, r)) + page.eval(sampleAt - float2(0.0, r))) * 0.125;
    }
""")
