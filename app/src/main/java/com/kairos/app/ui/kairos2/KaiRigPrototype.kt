package com.kairos.app.ui.kairos2

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kairos.app.R
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.cos

enum class KaiExpression {
    NEUTRAL, CURIOUS, HAPPY, THINKING, FOCUSED, ENCOURAGING, SARCASTIC,
    CELEBRATING, GENTLE_CONCERN, SPEAKING, WINK
}
enum class KaiTapReaction(val caption: String, val expression: KaiExpression) {
    HI("Hi.", KaiExpression.HAPPY), HMM("Hmm?", KaiExpression.CURIOUS),
    OH("Oh!", KaiExpression.FOCUSED), SMILE(":)", KaiExpression.WINK),
    PROCESSING("Processing…", KaiExpression.THINKING)
}

/** Exact Titanium v1.0 SVG layers. Do not recreate mascot geometry in other screens.
 * Image resources are decoded once; the draw phase alone reads animated values.
 */
@Composable
fun KaiMechanicalCompanion(
    modifier: Modifier = Modifier,
    size: Dp = 128.dp,
    expression: KaiExpression = KaiExpression.NEUTRAL,
    assembledParts: Int = 4,
    awakeningActive: Boolean = false,
    isSpeaking: Boolean = false,
    speakingAmplitude: Float = 0f,
    gazeBiasX: Float = 0f,
    gazeBiasY: Float = 0f,
    onTapReaction: ((KaiTapReaction) -> Unit)? = null,
    reducedMotion: Boolean = rememberReducedMotion(),
    assemblyEntryDistance: Dp = 0.dp
) {
    val halo = ImageBitmap.imageResource(R.drawable.kai_titanium_halo)
    val chassis = ImageBitmap.imageResource(R.drawable.kai_titanium_chassis)
    val visor = ImageBitmap.imageResource(R.drawable.kai_titanium_visor)
    val left = ImageBitmap.imageResource(R.drawable.kai_titanium_left)
    val right = ImageBitmap.imageResource(R.drawable.kai_titanium_right)
    val eyeLeft = ImageBitmap.imageResource(R.drawable.kai_titanium_eye_left)
    val eyeRight = ImageBitmap.imageResource(R.drawable.kai_titanium_eye_right)
    val parts = assembledParts.coerceIn(0,4)
    val motion = remember { List(4) { Animatable(if(parts > it) 1f else 0f) } }
    motion.forEachIndexed { index, part ->
        LaunchedEffect(parts > index, reducedMotion) {
            val target = if(parts > index) 1f else 0f
            if(reducedMotion) part.snapTo(target)
            else part.animateTo(target, tween(430, easing = CubicBezierEasing(.2f,.85f,.3f,1f)))
        }
    }
    val flight = remember { Animatable(1f) }
    LaunchedEffect(awakeningActive, reducedMotion) {
        if(awakeningActive && !reducedMotion) {
            flight.snapTo(0f)
            flight.animateTo(1f, tween(3200, easing = LinearEasing))
        } else flight.snapTo(1f)
    }
    var activeReaction by remember { mutableStateOf<KaiTapReaction?>(null) }
    var reactionIndex by remember { mutableIntStateOf(0) }
    var lastTap by remember { mutableLongStateOf(-1000L) }
    var reactionNonce by remember { mutableIntStateOf(0) }
    LaunchedEffect(reactionNonce) {
        if(reactionNonce > 0) { delay(2100); activeReaction = null }
    }
    val idle = if(!reducedMotion) {
        val transition = rememberInfiniteTransition(label = "Kai idle")
        transition.animateFloat(0f, 1f, infiniteRepeatable(tween(6300, easing = LinearEasing), RepeatMode.Restart), label = "Kai phase")
    } else remember { mutableFloatStateOf(0f) }
    val interaction = remember { MutableInteractionSource() }
    val input = modifier.size(size).then(
        if (onTapReaction != null) Modifier.clickable(
            interactionSource = interaction, indication = null, role = Role.Button
        ) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastTap >= 350L) {
                lastTap = now
                val reaction = KaiTapReaction.entries[reactionIndex++ % KaiTapReaction.entries.size]
                activeReaction = reaction
                reactionNonce++
                onTapReaction(reaction)
            }
        } else Modifier
    ).semantics { contentDescription = "Kai study companion" }
    Canvas(input) {
        val w = minOf(this.size.width,this.size.height)
        val entry = assemblyEntryDistance.toPx() * 768f / w.coerceAtLeast(1f)
        val tick = idle.value
        val theta = tick * 2f * PI.toFloat()
        val phase = flight.value
        val envelope = sin(phase * PI.toFloat())
        val fx = if(reducedMotion) 0f else w*.23f * envelope * sin(phase*PI.toFloat()*2.7f)
        val fy = if(reducedMotion) 0f else w*.16f * envelope * cos(phase*PI.toFloat()*3.1f)
        val bank = if(reducedMotion) 0f else 12f*envelope*sin(phase*PI.toFloat()*3f)
        val amp = speakingAmplitude.coerceIn(0f, 1f)
        val hasLiveAmp = isSpeaking && amp > 0.01f && !reducedMotion
        val cy = (this.size.height - w)/2 + fy +
            (if(reducedMotion) 0f else 3.dp.toPx()*sin(theta)) -
            (if(hasLiveAmp) 2.dp.toPx()*amp else 0f)
        val cx = (this.size.width - w)/2 + fx
        val expressionNow = activeReaction?.expression ?: if(isSpeaking) KaiExpression.SPEAKING else expression
        val blinkWindow = ((tick - .88f)/.027f).coerceIn(0f,1f)
        val blink = if(reducedMotion || tick < .88f || tick > .907f) 1f else 1f-.88f*sin(blinkWindow*PI.toFloat())
        withTransform({
            translate(cx,cy); rotate(bank,Offset(w*.5f,w*.5f))
            scale(w/768f,w/768f,Offset.Zero)
        }) {
            // All component images share a 768px page; transforms preserve the approved proportions.
            fun part(image: ImageBitmap, index: Int, dx: Float, dy: Float, angle: Float, pivot: Offset) {
                val p = motion[index].value
                withTransform({
                    translate(dx*(1-p),dy*(1-p)); rotate(angle*(1-p),pivot)
                }) { drawImage(image,alpha=if (entry > 0f) p else .60f+.40f*p) }
            }
            drawImage(halo, alpha=motion[0].value)
            part(chassis,0,0f,160f-entry,-12f,Offset(384f,384f))
            part(left,2,-46f,-140f-entry,-25f,Offset(83.7f,384f))
            part(right,3,46f,140f-entry,25f,Offset(684.3f,384f))
            val p = motion[1].value
            withTransform({ translate(0f,(-165f-entry)*(1-p)); rotate(8f*(1-p),Offset(384f,374f)) }) {
                drawImage(visor,alpha=if (entry > 0f) p else .60f+.40f*p)
                if(p > .04f) {
                    val lookX = (gazeBiasX*12f + if(reducedMotion) 0f else 4f*sin(theta) + envelope*16f*sin(phase*14f)).coerceIn(-22f,22f)
                    val lookY = (gazeBiasY*10f + envelope*10f*cos(phase*11f)).coerceIn(-15f,15f)
                    for (index in 0..1) {
                        val eye = if(index==0) eyeLeft else eyeRight
                        val x = (if(index==0) 359f else 641f)*.768f
                        val y = 487f*.768f
                        val center = Offset(x+lookX,y+lookY)
                        when(expressionNow) {
                            KaiExpression.HAPPY, KaiExpression.CELEBRATING, KaiExpression.ENCOURAGING -> {
                                val curve = Path().apply {
                                    moveTo(center.x-30.72f,center.y-1.5f)
                                    quadraticTo(center.x,center.y-26.1f,center.x+30.72f,center.y-1.5f)
                                }
                                drawPath(curve,Color(0xFFA4C7FF),style=Stroke(12.29f,cap=StrokeCap.Round),alpha=p)
                            }
                            KaiExpression.WINK -> if(index==1) {
                                drawLine(Color(0xFFA4C7FF),center-Offset(25f,0f),center+Offset(25f,0f),8f,StrokeCap.Round,alpha=p)
                            } else withTransform({translate(lookX,lookY); scale(1f,blink,Offset(x,y))}) { drawImage(eye,alpha=p) }
                            else -> {
                                val sx = when(expressionNow) {
                                    KaiExpression.CURIOUS -> if(index==0) .86f else 1.10f
                                    KaiExpression.FOCUSED -> 1.05f
                                    else -> 1f
                                }
                                val sy = when(expressionNow) {
                                    KaiExpression.THINKING -> if(index==0) .65f else 1f
                                    KaiExpression.FOCUSED -> .75f
                                    KaiExpression.SARCASTIC -> .46f
                                    KaiExpression.GENTLE_CONCERN -> if(index==0) 1.1f else .8f
                                    KaiExpression.SPEAKING -> when {
                                        reducedMotion -> 1f
                                        amp > 0.01f -> 0.86f + 0.34f * amp
                                        else -> 1f + .12f * sin(theta * 8f)
                                    }
                                    else -> 1f
                                }
                                withTransform({translate(lookX,lookY); scale(sx,sy*blink,Offset(x,y))}) {
                                    drawImage(eye,alpha=p)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
