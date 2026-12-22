package com.kairos.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairos.app.ui.kairos2.Kairos2Tokens
import kotlinx.coroutines.delay

internal class ExamFolderMotion {
    var previewId by mutableStateOf<String?>(null)
    var openingId by mutableStateOf<String?>(null)
}

@Composable
internal fun ExamFolderTile(
    id: String,
    title: String,
    detail: String,
    badge: String?,
    tint: Color,
    motion: ExamFolderMotion,
    reducedMotion: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable (() -> Unit)? = null,
    chapterLabel: String? = null
) {
    val preview = motion.previewId == id
    val opening = motion.openingId == id
    val interaction = remember { MutableInteractionSource() }
    val haptics = LocalHapticFeedback.current
    val pressed by interaction.collectIsPressedAsState()
    val progress = animateFloatAsState(
        targetValue = when {
            opening || preview -> 1f
            pressed -> .48f
            else -> 0f
        },
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = .76f, stiffness = 330f),
        label = "Folder opening"
    )
    fun openFolder() {
        if (motion.openingId == null) {
            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
            motion.openingId = id
        }
    }
    LaunchedEffect(opening) {
        if (opening) {
            try {
                if (!reducedMotion) delay(340)
                if (motion.openingId != id) return@LaunchedEffect
                motion.previewId = null
                onOpen()
            } finally {
                if (motion.openingId == id) motion.openingId = null
            }
        }
    }

    Column(
        modifier.combinedClickable(
                interactionSource = interaction,
                indication = null,
                enabled = motion.openingId == null,
                role = Role.Button,
                onClickLabel = "Open folder",
                onLongClickLabel = "Preview folder",
                onLongClick = { motion.previewId = id },
                onClick = ::openFolder
            ),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 14.dp)) {
            // The approved folder is 196 wide by 156 high, with a deep front cover.
            val coverOffset = maxWidth * (40f / 196f)
            val coverHeight = maxWidth * (116f / 196f)
            val paperHeight = maxWidth * .37f
            val frontShape = RoundedCornerShape(12.dp)
            Box(Modifier.fillMaxWidth()) {
                Box(Modifier.matchParentSize().padding(horizontal = 4.dp)) {
                    Box(Modifier.matchParentSize().folderBack(tint))
                    FolderPaper(
                        modifier = Modifier.align(Alignment.TopCenter)
                            .padding(top = coverOffset * .62f).fillMaxWidth(.86f),
                        height = paperHeight, lift = { progress.value }, slant = -1f,
                        color = Kairos2Tokens.TitaniumMid
                    )
                    FolderPaper(
                        modifier = Modifier.align(Alignment.TopCenter)
                            .padding(top = coverOffset * .72f).fillMaxWidth(.85f),
                        height = paperHeight, lift = { progress.value }, slant = 1f,
                        color = Kairos2Tokens.OffWhite
                    )
                }
                Column(
                    Modifier.fillMaxWidth().padding(top = coverOffset).heightIn(min = coverHeight)
                        .graphicsLayer {
                            val amount = progress.value
                            transformOrigin = TransformOrigin(.5f, 1f)
                            rotationX = -30f * amount
                            cameraDistance = 28.dp.toPx()
                        }
                        .background(
                            Brush.verticalGradient(listOf(
                                lerp(Kairos2Tokens.FolderBack, tint, .34f),
                                lerp(Kairos2Tokens.FolderBack, tint, .21f)
                            )),
                            frontShape
                        )
                        .border(1.dp, tint.copy(alpha = if (opening || preview) .68f else .30f), frontShape)
                        .padding(horizontal = 11.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.Bottom)
                ) {
                    val label = chapterLabel ?: badge
                    if (label != null) {
                        Text(
                            label, color = tint, fontFamily = Kairos2Tokens.SpaceMonoFamily,
                            fontSize = 11.sp, fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        title, color = Kairos2Tokens.OffWhite, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                        maxLines = 3, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        detail, color = Kairos2Tokens.OffWhite.copy(alpha = .8f), fontSize = 11.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (preview && !opening) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { motion.previewId = null }) { Text("Close") }
                TextButton(onClick = ::openFolder) { Text("Open") }
            }
        }
        actions?.invoke()
    }
}

private fun Modifier.folderBack(tint: Color): Modifier = drawWithCache {
    val curve = 10.dp.toPx().coerceAtMost(size.width / 8f)
    val tab = size.width * .4f
    val shoulder = size.width * .07f
    val outline = Path().apply {
        moveTo(0f, curve)
        quadraticTo(0f, 0f, curve, 0f)
        lineTo(tab - curve, 0f)
        quadraticTo(tab, 0f, tab + curve / 2f, shoulder)
        lineTo(size.width - curve, shoulder)
        quadraticTo(size.width, shoulder, size.width, shoulder + curve)
        lineTo(size.width, size.height - curve)
        quadraticTo(size.width, size.height, size.width - curve, size.height)
        lineTo(curve, size.height)
        quadraticTo(0f, size.height, 0f, size.height - curve)
        close()
    }
    val fill = Brush.verticalGradient(listOf(
        lerp(Kairos2Tokens.FolderBack, tint, .22f),
        Kairos2Tokens.FolderBack
    ))
    val stroke = Stroke(width = 1.dp.toPx())
    onDrawBehind {
        drawPath(outline, fill)
        drawPath(outline, tint.copy(alpha = .30f), style = stroke)
    }
}

@Composable
private fun FolderPaper(modifier: Modifier, height: Dp, lift: () -> Float, slant: Float, color: Color) {
    Column(
        modifier.height(height).graphicsLayer {
            val amount = lift()
            transformOrigin = TransformOrigin(.5f, 1f)
            rotationZ = slant * (3f + amount * 5f)
            translationX = slant * 9.dp.toPx() * amount
            translationY = -(if (slant > 0f) 22.dp else 16.dp).toPx() * amount
        }.background(color, RoundedCornerShape(5.dp)).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        repeat(3) { index ->
            Box(Modifier.fillMaxWidth(if (index == 2) .65f else 1f).height(1.dp)
                .background(Kairos2Tokens.TitaniumDark.copy(alpha = .34f)))
        }
    }
}
