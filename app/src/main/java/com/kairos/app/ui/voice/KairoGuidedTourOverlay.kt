package com.kairos.app.ui.voice

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairos.app.audio.KairosSfxEvent
import com.kairos.app.ui.kairos2.KaiExpression
import com.kairos.app.ui.kairos2.KaiMechanicalCompanion
import com.kairos.app.ui.kairos2.Kairos2Tokens
import com.kairos.app.ui.kairos2.rememberReducedMotion
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.sin

enum class KaiTourStop(
    val id: String,
    val route: String,
    val title: String,
    val caption: String,
    val expression: KaiExpression
) {
    FOCUS("focus", "focus", "Focus dial",
        "Turn the dial to set a duration. Hold to begin, or select Open Timer to count up.",
        KaiExpression.FOCUSED),
    YOUTUBE("youtube", "focus", "Lecture Pill",
        "The pill needs display-over-apps access. Notification access lets Kairo read lecture details when YouTube shares them. You can set both up later.",
        KaiExpression.CURIOUS),
    EXAMS("exams", "exams", "Exams and Study Plan",
        "Organize your subjects by exam. Use Today’s Study Plan to choose what to work on next.",
        KaiExpression.ENCOURAGING),
    CALENDAR("calendar", "calendar", "Calendar",
        "See your exams, revisions and events together. Connecting your device calendar is optional.",
        KaiExpression.THINKING),
    CHRONOGRAPH("chronograph", "focus", "Chronograph",
        "Open Log to revisit recorded study sessions and saved lecture timestamps.",
        KaiExpression.FOCUSED),
    SETTINGS("settings", "home", "Settings",
        "Change how Kairo works for you, manage permissions and back up your study data.",
        KaiExpression.CURIOUS),
    HOME("home", "home", "Home",
        "Your exam countdown and daily artwork are here. Kai will be beside your greeting.",
        KaiExpression.HAPPY);

    val voiceLine: KairoVoiceLine?
        get() = if (this == HOME) KairoVoiceLinesCatalog.welcomeToKairoLine else KairoVoiceLinesCatalog.tourLines[id]
}

object KaiTourCatalog {
    val stops: List<KaiTourStop> = KaiTourStop.entries
}

internal class KaiTourAnchor {
    val requester = BringIntoViewRequester()
    var bounds by mutableStateOf<Rect?>(null)
}

internal class KaiTourAnchors {
    val entries = mutableStateMapOf<KaiTourStop, KaiTourAnchor>()
    var homeKai by mutableStateOf<Rect?>(null)
}

internal val LocalKaiTourAnchors = staticCompositionLocalOf<KaiTourAnchors?> { null }

@Composable
internal fun Modifier.kaiTourAnchor(stop: KaiTourStop): Modifier {
    val anchors = LocalKaiTourAnchors.current ?: return this
    val anchor = remember(anchors, stop) { KaiTourAnchor() }
    DisposableEffect(anchors, stop, anchor) {
        anchors.entries[stop] = anchor
        onDispose { if (anchors.entries[stop] === anchor) anchors.entries.remove(stop) }
    }
    return bringIntoViewRequester(anchor.requester).onGloballyPositioned {
        anchor.bounds = it.boundsInRoot().takeUnless { rect -> rect.isEmpty }
    }
}

@Composable
internal fun Modifier.kaiTourLanding(): Modifier {
    val anchors = LocalKaiTourAnchors.current ?: return this
    return onGloballyPositioned { anchors.homeKai = it.boundsInRoot().takeUnless { bounds -> bounds.isEmpty } }
}

private data class KaiPose(val center: Offset, val width: Float)

@Composable
internal fun KairoGuidedTourOverlay(
    voiceEnabled: Boolean,
    hasCalendarPermission: Boolean,
    origin: Rect?,
    onPlaySfx: (KairosSfxEvent) -> Unit,
    onToggleVoice: (Boolean) -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onNavigateStop: suspend (KaiTourStop) -> Unit,
    onFinishTour: () -> Unit,
    modifier: Modifier = Modifier
) {
    val anchors = checkNotNull(LocalKaiTourAnchors.current)
    val density = LocalDensity.current
    val context = LocalContext.current
    val reducedMotion = rememberReducedMotion()
    val guide = remember(context) { KairoVoiceGuide(context) }
    val isSpeaking by guide.isSpeaking.collectAsState()
    val speakingAmplitude by guide.speakingAmplitude.collectAsState()
    val navigate by rememberUpdatedState(onNavigateStop)
    val finish by rememberUpdatedState(onFinishTour)

    var index by rememberSaveable { mutableStateOf(0) }
    var landing by remember { mutableStateOf(false) }
    var settled by remember { mutableStateOf(false) }
    var narrationComplete by remember { mutableStateOf(false) }
    var localOrigin by remember { mutableStateOf(Offset.Zero) }
    var captionTop by remember { mutableStateOf<Float?>(null) }
    var pose by remember { mutableStateOf<KaiPose?>(null) }
    var tilt by remember { mutableStateOf(0f) }
    var spotlight by remember { mutableStateOf<KaiTourAnchor?>(null) }

    val stop = if (landing) KaiTourStop.HOME else KaiTourCatalog.stops[index]
    val narration = stop.voiceLine
    val canContinue = settled && !landing && (!voiceEnabled || narration == null || narrationComplete)

    DisposableEffect(guide) {
        onDispose { guide.shutdown() }
    }

    fun advance(delta: Int) {
        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
        settled = false
        narrationComplete = false
        guide.stop()
        index += delta
    }

    fun land() {
        if (landing) return
        landing = true
        guide.stop()
    }

    val continueTour by rememberUpdatedState<() -> Boolean>({
        if (!settled || landing || (voiceEnabled && narration != null && !narrationComplete)) false
        else {
            if (index < KaiTourCatalog.stops.lastIndex) advance(1) else land()
            true
        }
    })

    BackHandler {
        if (!landing) {
            if (index > 0 && settled) advance(-1) else land()
        }
    }

    BoxWithConstraints(
        modifier.fillMaxSize().onGloballyPositioned { localOrigin = it.positionInRoot() }
            .pointerInput(Unit) { detectTapGestures { continueTour() } }
            .semantics {
                if (canContinue) onClick(
                    label = if (index == KaiTourCatalog.stops.lastIndex) "Finish tour" else "Continue tour",
                    action = { continueTour() }
                )
            }
    ) {
        val width = with(density) { maxWidth.toPx() }
        val height = with(density) { maxHeight.toPx() }
        val kaiSize = with(density) { minOf(152.dp, maxWidth * 0.44f, maxHeight * 0.25f).toPx() }
        val edge = with(density) { 10.dp.toPx() }
        val initialPose = origin?.let { KaiPose(it.center - localOrigin, it.width) }
            ?: KaiPose(Offset(width / 2, height * 0.31f), kaiSize)

        LaunchedEffect(stop, landing, width, height, reducedMotion) {
            settled = false
            narrationComplete = false
            spotlight = null
            guide.stop()
            navigate(stop)
            withFrameNanos { }
            val anchor = withTimeoutOrNull(900) { snapshotFlow { anchors.entries[stop] }.filterNotNull().first() }
            anchor?.requester?.bringIntoView()
            withFrameNanos { }
            val rect = anchor?.bounds?.translate(-localOrigin)
            spotlight = anchor
            val homeKai = anchors.homeKai?.translate(-localOrigin)

            val spaceBelow = (captionTop ?: height * 0.70f) - edge
            val side = if (index % 2 == 0) 1f else -1f
            val destination = if (landing && homeKai != null) {
                KaiPose(homeKai.center, homeKai.width)
            } else {
                val besideY = rect?.center?.y ?: height * 0.35f
                val above = (rect?.top ?: besideY) - kaiSize * 0.42f
                val below = (rect?.bottom ?: besideY) + kaiSize * 0.45f
                val y = when {
                    below + kaiSize / 2 < spaceBelow -> below
                    above - kaiSize / 2 > edge -> above
                    else -> spaceBelow - kaiSize / 2
                }
                KaiPose(Offset(width * (0.5f + side * 0.28f), y.coerceIn(kaiSize / 2, height - kaiSize / 2)), kaiSize)
            }
            val from = pose ?: initialPose
            val arc = with(density) { (if (index % 2 == 0) 70.dp else 47.dp).toPx() }
            if (reducedMotion) {
                pose = destination
                tilt = 0f
            } else {
                Animatable(0f).animateTo(1f, tween(if (landing) 850 else 760, easing = FastOutSlowInEasing)) {
                    val t = value
                    val lift = sin(t * PI.toFloat())
                    pose = KaiPose(
                        center = from.center + (destination.center - from.center) * t +
                            Offset(side * arc * lift * 0.40f, -arc * lift),
                        width = from.width + (destination.width - from.width) * t
                    )
                    tilt = sin(t * PI.toFloat() * 2f) * side * 14f
                }
            }
            settled = true
            if (landing) finish()
        }

        LaunchedEffect(settled, voiceEnabled, stop, landing) {
            narrationComplete = false
            if (settled && voiceEnabled && !landing && narration != null) {
                guide.playBundledLine(narration) { narrationComplete = true }
            } else guide.stop()
        }

        Box(Modifier.fillMaxSize().drawWithCache {
            val rect = spotlight?.bounds?.translate(-localOrigin)?.inflate(4.dp.toPx())
            val dim = Color(0xFF050609).copy(alpha = if (landing) 0.28f else 0.75f)
            if (rect == null) {
                onDrawBehind { drawRect(dim) }
            } else {
                val corners = CornerRadius(13.dp.toPx())
                val mask = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(Offset.Zero, size))
                    addRoundRect(RoundRect(rect, corners))
                }
                val border = Stroke(1.dp.toPx())
                onDrawBehind {
                    drawPath(mask, dim)
                    drawRoundRect(
                        Kairos2Tokens.Sapphire.copy(alpha = 0.66f),
                        rect.topLeft, rect.size, corners, style = border
                    )
                }
            }
        })

        KaiMechanicalCompanion(
            size = with(density) { kaiSize.toDp() },
            expression = stop.expression,
            isSpeaking = isSpeaking,
            speakingAmplitude = speakingAmplitude,
            gazeBiasX = if (index % 2 == 0) -0.35f else 0.35f,
            gazeBiasY = 0.13f,
            reducedMotion = reducedMotion || landing,
            modifier = Modifier.align(Alignment.TopStart).graphicsLayer {
                val current = pose ?: initialPose
                val scale = if (size.width > 0f) current.width / size.width else 1f
                scaleX = scale
                scaleY = scale
                translationX = current.center.x - size.width / 2
                translationY = current.center.y - size.height / 2
                rotationZ = tilt
            }
        )

        if (!landing) {
            Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 14.dp, vertical = 12.dp)
                    .widthIn(max = 480.dp).fillMaxWidth().onGloballyPositioned { captionTop = it.positionInRoot().y - localOrigin.y }
                    .background(Kairos2Tokens.GraphiteElevated, RoundedCornerShape(18.dp))
                    .border(1.dp, Kairos2Tokens.FolderOutline, RoundedCornerShape(18.dp))
                    .padding(start = 14.dp, end = 12.dp, bottom = 3.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stop.title, Modifier.weight(1f), color = Kairos2Tokens.Sapphire,
                        fontFamily = Kairos2Tokens.SpaceMonoFamily, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = {
                        narrationComplete = false
                        if (voiceEnabled) guide.stop()
                        onToggleVoice(!voiceEnabled)
                    }) {
                        Icon(if (voiceEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                            if (voiceEnabled) "Mute tour voice" else "Enable tour voice", tint = Kairos2Tokens.OffWhite)
                    }
                }
                Text(
                    if (isSpeaking && voiceEnabled) narration?.script ?: stop.caption else stop.caption,
                    color = Kairos2Tokens.OffWhite, fontSize = 13.sp, lineHeight = 19.sp
                )
                if (stop == KaiTourStop.CALENDAR && !hasCalendarPermission) {
                    TextButton(onClick = onRequestCalendarPermission) { Text("Connect calendar") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(enabled = index > 0 && settled, onClick = { advance(-1) }) { Text("Back") }
                    TextButton(onClick = ::land) { Text("Skip") }
                    if (canContinue) {
                        Text("Tap anywhere", modifier = Modifier.align(Alignment.CenterVertically),
                            color = Kairos2Tokens.MutedGray, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
