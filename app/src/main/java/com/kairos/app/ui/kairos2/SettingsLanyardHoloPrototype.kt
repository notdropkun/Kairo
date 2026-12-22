package com.kairos.app.ui.kairos2

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Spec §9: Settings V2.2 Split Overlay with suspended portrait lanyard card
 * (two straps converging at ONE central clasp, zero drag instruction labels) and
 * full-screen Holo Card (no straps/clasp, touch-controlled foil glints).
 */
@Composable
fun SettingsLanyardHoloOverlay(
    studentName: String,
    bio: String = "Offline-first focus architecture",
    onDismiss: () -> Unit,
    onActionTap: (String) -> Unit,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = rememberReducedMotion()
) {
    var fullSettingsMode by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val enterProgress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (reducedMotion) tween(0) else tween(520, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
        label = "splitEnter"
    )

    LaunchedEffect(Unit) {
        visible = true
    }

    val dismissSmoothly: () -> Unit = {
        if (reducedMotion) {
            onDismiss()
        } else {
            scope.launch {
                visible = false
                delay(320L)
                onDismiss()
            }
        }
    }

    val dragX = remember { Animatable(0f) }
    val dragY = remember { Animatable(0f) }

    var holoRotateX by remember { mutableFloatStateOf(0f) }
    var holoRotateY by remember { mutableFloatStateOf(0f) }
    val animHoloX by animateFloatAsState(
        targetValue = holoRotateX,
        animationSpec = tween(if (holoRotateX == 0f) 500 else 60),
        label = "holoX"
    )
    val animHoloY by animateFloatAsState(
        targetValue = holoRotateY,
        animationSpec = tween(if (holoRotateY == 0f) 500 else 60),
        label = "holoY"
    )

    val categories = remember {
        listOf(
            "Appearance",
            "Kai",
            "Study Preferences",
            "Notifications",
            "Calendar Integration",
            "Backup & Restore",
            "Open Full Settings"
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Kairos2Tokens.ScrimShade.copy(alpha = 0.72f * enterProgress))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (!fullSettingsMode) dismissSmoothly()
            }
    ) {
        val totalHeightPx = with(LocalDensity.current) { maxHeight.toPx() }
        val totalWidthPx = with(LocalDensity.current) { maxWidth.toPx() }

        // Upper half: Portrait Lanyard Card with TWO straps converging at ONE central clasp (Compact mode only)
        if (!fullSettingsMode) {
            val cardYOffsetPx = -(1f - enterProgress) * (totalHeightPx * 0.45f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.5f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { dismissSmoothly() }
                    )
            ) {
                // Two straps originating at x=19% and x=81%, converging at ONE central metal clasp
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val anchorLeft = Offset(size.width * 0.19f, -10f)
                    val anchorRight = Offset(size.width * 0.81f, -10f)
                    val claspCenter = Offset(
                        size.width * 0.5f + dragX.value * 0.85f,
                        size.height * 0.24f + cardYOffsetPx + dragY.value * 0.85f
                    )
                    drawLine(
                        color = Color(0xFF2B3240),
                        start = anchorLeft,
                        end = claspCenter,
                        strokeWidth = 7.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = Color(0xFF2B3240),
                        start = anchorRight,
                        end = claspCenter,
                        strokeWidth = 7.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    // Single central metallic clasp
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Kairos2Tokens.TitaniumLight, Kairos2Tokens.TitaniumDark),
                            center = claspCenter,
                            radius = 11.dp.toPx()
                        ),
                        radius = 10.dp.toPx(),
                        center = claspCenter
                    )
                }

                // Suspended Portrait ID Card (139:193 aspect ratio)
                val tiltDeg = ((dragX.value / 10f) * 1.4f).coerceIn(-28f, 28f)
                PortraitIdentityCard(
                    studentName = studentName,
                    bio = bio,
                    holoActive = false,
                    holoRx = 0f,
                    holoRy = 0f,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset {
                            IntOffset(
                                x = dragX.value.roundToInt(),
                                y = (totalHeightPx * 0.04f + cardYOffsetPx + dragY.value).roundToInt()
                            )
                        }
                        .graphicsLayer {
                            rotationZ = tiltDeg
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                        }
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    scope.launch {
                                        dragX.snapTo((dragX.value + dragAmount.x).coerceIn(-totalWidthPx * 0.25f, totalWidthPx * 0.25f))
                                        dragY.snapTo((dragY.value + dragAmount.y).coerceIn(-40f, 110f))
                                    }
                                },
                                onDragEnd = {
                                    scope.launch {
                                        launch {
                                            dragX.animateTo(0f, spring(dampingRatio = 0.52f, stiffness = 240f))
                                        }
                                        launch {
                                            dragY.animateTo(0f, spring(dampingRatio = 0.58f, stiffness = 260f))
                                        }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch {
                                        dragX.animateTo(0f, spring(Spring.DampingRatioMediumBouncy))
                                        dragY.animateTo(0f, spring(Spring.DampingRatioMediumBouncy))
                                    }
                                }
                            )
                        }
                        .clickable { onActionTap("Edit Local Profile") }
                )
            }
        }

        // Bottom Settings Drawer: exactly 50% height in compact mode, fills screen in Full Settings
        val panelFraction = if (fullSettingsMode) 0.96f else 0.5f
        val panelTranslateY = (1f - enterProgress) * (totalHeightPx * 0.5f)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(panelFraction)
                .graphicsLayer { translationY = panelTranslateY }
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(Kairos2Tokens.Graphite)
                .border(
                    width = 1.dp,
                    color = Kairos2Tokens.ClearGlassRim.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {} // consume tap inside panel
                )
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (fullSettingsMode) "FULL SETTINGS" else "SETTINGS",
                    color = Kairos2Tokens.OffWhite,
                    fontFamily = Kairos2Tokens.SpaceMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (fullSettingsMode) {
                        Text(
                            text = "Compact",
                            color = Kairos2Tokens.Sapphire,
                            fontFamily = Kairos2Tokens.SpaceMonoFamily,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { fullSettingsMode = false }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Kairos2Tokens.GraphiteElevated)
                            .clickable { dismissSmoothly() }
                            .semantics { contentDescription = "Close Settings" }
                    ) {
                        Text("X", color = Kairos2Tokens.OffWhite, fontFamily = Kairos2Tokens.SpaceMonoFamily, fontSize = 12.sp)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // Full Settings displays the Holo Card WITHOUT straps/clasp
                AnimatedVisibility(
                    visible = fullSettingsMode,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp)
                    ) {
                        PortraitIdentityCard(
                            studentName = studentName,
                            bio = bio,
                            holoActive = true,
                            holoRx = animHoloX,
                            holoRy = animHoloY,
                            modifier = Modifier
                                .size(width = 151.dp, height = 208.dp)
                                .pointerInput(Unit) {
                                    detectDragGestures(
                                        onDrag = { change, _ ->
                                            change.consume()
                                            val nx = ((change.position.x / size.width) * 2f - 1f).coerceIn(-1f, 1f)
                                            val ny = ((change.position.y / size.height) * 2f - 1f).coerceIn(-1f, 1f)
                                            holoRotateY = nx * 23f
                                            holoRotateX = -ny * 19f
                                        },
                                        onDragEnd = {
                                            holoRotateX = 0f
                                            holoRotateY = 0f
                                        },
                                        onDragCancel = {
                                            holoRotateX = 0f
                                            holoRotateY = 0f
                                        }
                                    )
                                }
                                .clickable { onActionTap("Edit Local Profile") }
                        )
                    }
                }

                categories.forEach { cat ->
                    if (fullSettingsMode && cat == "Open Full Settings") return@forEach
                    val isFullAction = cat == "Open Full Settings"
                    val isBackup = cat == "Backup & Restore"
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                when {
                                    isFullAction -> Kairos2Tokens.Sapphire.copy(alpha = 0.14f)
                                    isBackup -> Kairos2Tokens.Amethyst.copy(alpha = 0.10f)
                                    else -> Kairos2Tokens.GraphiteElevated
                                }
                            )
                            .border(
                                1.dp,
                                if (isFullAction) Kairos2Tokens.Sapphire.copy(alpha = 0.45f) else Kairos2Tokens.FolderOutline.copy(alpha = 0.35f),
                                RoundedCornerShape(14.dp)
                            )
                            .clickable {
                                if (isFullAction) {
                                    fullSettingsMode = true
                                } else {
                                    onActionTap(cat)
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = cat,
                            color = if (isFullAction) Kairos2Tokens.Sapphire else Kairos2Tokens.OffWhite,
                            fontFamily = Kairos2Tokens.SpaceMonoFamily,
                            fontWeight = if (isFullAction || isBackup) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 13.sp
                        )
                        Text(
                            text = if (isFullAction) "Expand" else ">",
                            color = Kairos2Tokens.MutedGray,
                            fontFamily = Kairos2Tokens.SpaceMonoFamily,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PortraitIdentityCard(
    studentName: String,
    bio: String,
    holoActive: Boolean,
    holoRx: Float,
    holoRy: Float,
    modifier: Modifier = Modifier
) {
    val glintOffset = (holoRy / 23f) * 0.4f + 0.5f
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .size(width = 139.dp, height = 193.dp)
            .graphicsLayer {
                if (holoActive) {
                    rotationX = holoRx
                    rotationY = holoRy
                    cameraDistance = 14f * density
                }
            }
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF1A1E27),
                        if (holoActive) Color(0xFF232B3B) else Color(0xFF141820),
                        Color(0xFF101319)
                    )
                )
            )
            .border(
                width = 1.2.dp,
                brush = Brush.linearGradient(
                    listOf(
                        Kairos2Tokens.Sapphire.copy(alpha = if (holoActive) 0.72f else 0.42f),
                        Kairos2Tokens.Amethyst.copy(alpha = if (holoActive) 0.65f else 0.25f),
                        Color.White.copy(alpha = 0.22f)
                    )
                ),
                shape = RoundedCornerShape(14.dp)
            )
            .padding(12.dp)
    ) {
        // Subtle restrained sapphire/amethyst foil shimmer when tilted
        if (holoActive) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        Brush.horizontalGradient(
                            0f to Color.Transparent,
                            glintOffset.coerceIn(0.15f, 0.85f) to Kairos2Tokens.Sapphire.copy(alpha = 0.75f),
                            1f to Kairos2Tokens.Amethyst.copy(alpha = 0.45f)
                        )
                    )
            )
        } else {
            Spacer(Modifier.height(4.dp))
        }

        // Portrait Avatar Frame (65x68 ref)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(width = 65.dp, height = 68.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0B0D12))
                .border(1.dp, Kairos2Tokens.FolderOutline, RoundedCornerShape(10.dp))
        ) {
            Text(
                text = studentName.trim().take(1).uppercase().ifBlank { "K" },
                color = Kairos2Tokens.Sapphire,
                fontFamily = Kairos2Tokens.SpaceMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = studentName.ifBlank { "Student" },
                color = Kairos2Tokens.OffWhite,
                fontFamily = Kairos2Tokens.SpaceMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                maxLines = 1
            )
            Text(
                text = bio,
                color = Kairos2Tokens.MutedGray,
                fontFamily = Kairos2Tokens.SpaceMonoFamily,
                fontSize = 7.5.sp,
                maxLines = 1
            )
        }

        // Decorative barcode strip
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
        ) {
            val bars = 18
            val step = size.width / bars
            for (i in 0 until bars) {
                val w = if (i % 3 == 0) step * 0.55f else step * 0.28f
                drawRect(
                    color = Kairos2Tokens.OffWhite.copy(alpha = 0.55f),
                    topLeft = Offset(i * step, 0f),
                    size = Size(w, size.height)
                )
            }
        }
    }
}
