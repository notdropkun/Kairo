package com.kairos.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairos.app.audio.KairosSfxEvent
import com.kairos.app.ui.kairos2.AsciiIntroGeometry
import com.kairos.app.ui.kairos2.AsciiOnboardingLayout
import com.kairos.app.ui.kairos2.KaiExpression
import com.kairos.app.ui.kairos2.KaiMechanicalCompanion
import com.kairos.app.ui.kairos2.Kairos2Tokens
import com.kairos.app.ui.kairos2.OnboardingAsciiField
import com.kairos.app.ui.kairos2.OnboardingScene
import com.kairos.app.ui.kairos2.rememberReducedMotion
import com.kairos.app.ui.voice.KairoVoiceGuide
import com.kairos.app.ui.voice.KairoVoiceLine
import com.kairos.app.ui.voice.KairoVoiceLinesCatalog
import kotlinx.coroutines.delay
import java.text.BreakIterator
import java.util.Locale

object OnboardingNameAssemblyMath {
    fun assembledPartsForDraft(draft: String): Int {
        val boundaries = BreakIterator.getCharacterInstance(Locale.ROOT).apply { setText(draft) }
        var start = boundaries.first()
        var count = 0
        var end = boundaries.next()
        while (end != BreakIterator.DONE && count < 4) {
            if (draft.substring(start, end).any { !it.isWhitespace() }) count++
            start = end
            end = boundaries.next()
        }
        return count
    }

    fun isValidName(draft: String): Boolean = draft.any { !it.isWhitespace() }
}

@Composable
fun IntroOnboardingScreen(
    initialName: String,
    initialFocusMinutes: Int,
    voiceEnabled: Boolean,
    onPlaySfx: (KairosSfxEvent) -> Unit,
    onToggleVoice: (Boolean) -> Unit,
    onFinishIntro: (studentName: String, focusMinutes: Int, startVoiceTour: Boolean, kaiOrigin: Rect?) -> Unit
) {
    val reducedMotion = rememberReducedMotion()
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val guide = remember(context) { KairoVoiceGuide(context) }
    val isSpeaking by guide.isSpeaking.collectAsState()
    val speakingAmplitude by guide.speakingAmplitude.collectAsState()
    val density = LocalDensity.current

    var scene by rememberSaveable { mutableStateOf(OnboardingScene.GREETING) }
    var name by rememberSaveable { mutableStateOf(initialName) }
    var awakeningPlayed by rememberSaveable { mutableStateOf(false) }
    var launching by remember { mutableStateOf(false) }
    var awakeningActive by remember { mutableStateOf(false) }
    var nameError by remember { mutableStateOf(false) }
    var line by remember { mutableStateOf<KairoVoiceLine?>(null) }
    var reactionIndex by remember { mutableIntStateOf(0) }
    var kaiBounds by remember { mutableStateOf<Rect?>(null) }

    DisposableEffect(guide) {
        onDispose { guide.shutdown() }
    }

    fun back() {
        guide.stop()
        line = null
        launching = false
        awakeningActive = false
        when (scene) {
            OnboardingScene.AWAKENING -> scene = OnboardingScene.NAME
            OnboardingScene.NAME -> scene = OnboardingScene.GREETING
            OnboardingScene.GREETING -> Unit
        }
    }

    BackHandler(scene != OnboardingScene.GREETING) { back() }

    LaunchedEffect(launching) {
        if (launching) {
            if (!reducedMotion && OnboardingNameAssemblyMath.assembledPartsForDraft(name) < 4) delay(1240)
            scene = OnboardingScene.AWAKENING
            launching = false
        }
    }

    LaunchedEffect(scene) {
        if (scene == OnboardingScene.AWAKENING && !awakeningPlayed) {
            awakeningPlayed = true
            awakeningActive = !reducedMotion
            onPlaySfx(KairosSfxEvent.KAI_AWAKENING)
            delay(650)
            line = KairoVoiceLinesCatalog.awakeningLine
            if (voiceEnabled) guide.speakLine(KairoVoiceLinesCatalog.awakeningLine)
            delay(2550)
            awakeningActive = false
            delay(500)
            if (line == KairoVoiceLinesCatalog.awakeningLine) line = null
        }
    }

    LaunchedEffect(reactionIndex) {
        if (reactionIndex > 0) {
            delay(2100)
            line = null
        }
    }

    fun proceedFromName() {
        if (launching) return
        if (!OnboardingNameAssemblyMath.isValidName(name)) {
            nameError = true
            return
        }
        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
        focus.clearFocus()
        keyboard?.hide()
        launching = true
    }

    fun finish(tour: Boolean) {
        guide.stop()
        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
        onFinishIntro(name.trim(), initialFocusMinutes, tour, kaiBounds)
    }

    val ime = WindowInsets.ime.getBottom(density)
    val navigation = WindowInsets.navigationBars.getBottom(density)
    val safeTop = with(density) { WindowInsets.displayCutout.getTop(density).toDp() }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val bottom = maxHeight - with(density) { maxOf(navigation, if (scene == OnboardingScene.GREETING) 0 else ime).toDp() }
        val initial = AsciiIntroGeometry.layout(maxWidth.value.coerceAtLeast(1f),
            (maxHeight - with(density) { navigation.toDp() }).value.coerceAtLeast(1f))
        val entry = AsciiIntroGeometry.layout(maxWidth.value.coerceAtLeast(1f), bottom.value.coerceAtLeast(1f))
        val asciiLayout = with(density) {
            fun AsciiIntroGeometry.Rect.px() = Rect(
                Offset(x.dp.toPx(), y.dp.toPx()), Size(width.dp.toPx(), height.dp.toPx())
            )
            AsciiOnboardingLayout(initial.greeting.px(), initial.greetingButton.px(),
                entry.nameTitle.px(), entry.nameField.px(), entry.nameButton.px())
        }
        OnboardingAsciiField(scene, asciiLayout, reducedMotion, leaving = scene == OnboardingScene.AWAKENING,
            modifier = Modifier.fillMaxSize())

        if (scene != OnboardingScene.GREETING) {
            val naming = scene == OnboardingScene.NAME
            val assembledParts = if (launching || !naming) 4 else OnboardingNameAssemblyMath.assembledPartsForDraft(name)
            val rigSize by animateDpAsState(
                targetValue = if (naming) {
                    entry.mascot.width.dp
                } else minOf(268.dp, maxWidth * 0.72f, bottom * 0.49f),
                animationSpec = if (reducedMotion || ime > navigation) snap() else tween(480),
                label = "Kai size"
            )
            val rigTop = if (naming) entry.mascot.y.dp
                else (bottom * 0.15f).coerceAtLeast(safeTop + 50.dp)
            val rigY by animateDpAsState(
                targetValue = rigTop,
                animationSpec = if (reducedMotion || ime > navigation) snap() else tween(480),
                label = "Kai height"
            )
            KaiMechanicalCompanion(
                modifier = Modifier.align(Alignment.TopCenter).offset(y = rigY)
                    .onGloballyPositioned { kaiBounds = it.boundsInRoot() },
                size = rigSize,
                expression = if (naming && assembledParts == 4) KaiExpression.HAPPY else KaiExpression.NEUTRAL,
                assembledParts = assembledParts,
                awakeningActive = awakeningActive,
                isSpeaking = isSpeaking,
                speakingAmplitude = speakingAmplitude,
                gazeBiasY = if (naming) 0.25f else 0f,
                reducedMotion = reducedMotion,
                assemblyEntryDistance = rigY + rigSize,
                onTapReaction = if (!naming && !awakeningActive) {
                    { tapReaction ->
                        onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                        val reaction = KairoVoiceLinesCatalog.nextReactionLine(tapReaction)
                        line = reaction
                        reactionIndex++
                        if (voiceEnabled) guide.speakLine(reaction)
                    }
                } else null
            )
        }

        when (scene) {
            OnboardingScene.GREETING -> {
                Box(Modifier.align(Alignment.TopCenter).offset(y = initial.greeting.y.dp)
                    .size(initial.greeting.width.dp, initial.greeting.height.dp)
                    .semantics { heading(); contentDescription = "Hello there." })
                AsciiNext(
                    Modifier.align(Alignment.TopCenter).offset(y = initial.greetingButton.y.dp).size(initial.greetingButton.width.dp, initial.greetingButton.height.dp),
                    enabled = true
                ) {
                    onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                    scene = OnboardingScene.NAME
                }
            }
            OnboardingScene.NAME -> {
                BasicTextField(
                    value = name,
                    onValueChange = { name = it; nameError = false },
                    enabled = !launching,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { proceedFromName() }),
                    textStyle = TextStyle(
                        color = Kairos2Tokens.OffWhite,
                        fontFamily = Kairos2Tokens.SpaceMonoFamily,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    cursorBrush = SolidColor(Kairos2Tokens.Sapphire),
                    modifier = Modifier.align(Alignment.TopCenter).offset(y = entry.nameField.y.dp).size(entry.nameField.width.dp, entry.nameField.height.dp)
                        .semantics { contentDescription = "Write your name" },
                    decorationBox = { inner ->
                        Box(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                            inner()
                        }
                    }
                )
                AsciiNext(Modifier.align(Alignment.TopCenter).offset(y = entry.nameButton.y.dp).size(entry.nameButton.width.dp, entry.nameButton.height.dp),
                    enabled = !launching, onClick = ::proceedFromName)
                if (nameError) {
                    Text("Enter your name", color = Color(0xFFF2A5B4), fontSize = 13.sp,
                        modifier = Modifier.align(Alignment.TopCenter).offset(y = (entry.nameField.y + entry.nameField.height).dp))
                }
            }
            OnboardingScene.AWAKENING -> {
                Row(
                    Modifier.align(Alignment.TopCenter).padding(top = safeTop).fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = ::back) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Kairos2Tokens.OffWhite)
                    }
                    IconButton(onClick = {
                        if (voiceEnabled) guide.stop()
                        onToggleVoice(!voiceEnabled)
                    }) {
                        Icon(if (voiceEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                            if (voiceEnabled) "Mute voice" else "Enable voice", tint = Kairos2Tokens.OffWhite)
                    }
                }

                Column(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = with(density) { navigation.toDp() } + 18.dp)
                        .widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Systems online.", color = Kairos2Tokens.OffWhite, textAlign = TextAlign.Center,
                        fontFamily = Kairos2Tokens.SpaceMonoFamily, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Box(Modifier.heightIn(min = 48.dp).padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                        line?.let {
                            Text(it.script, color = Kairos2Tokens.Sapphire, textAlign = TextAlign.Center, fontSize = 13.sp)
                        }
                    }
                    TextButton(onClick = { finish(true) }) {
                        Text("Take Kai’s tour", color = Kairos2Tokens.Sapphire, fontFamily = Kairos2Tokens.SpaceMonoFamily)
                    }
                    TextButton(onClick = { finish(false) }) {
                        Text("Enter Kairo", color = Kairos2Tokens.OffWhite, fontFamily = Kairos2Tokens.SpaceMonoFamily)
                    }
                }
            }
        }
    }
}

@Composable
private fun AsciiNext(modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null, role = Role.Button, enabled = enabled, onClick = onClick
        ).semantics { contentDescription = "Next" }
    )
}
