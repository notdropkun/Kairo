package com.kairos.app.ui.bits

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairos.app.ui.theme.LocalKairosColors

/**
 * ReactBits-inspired Specular + Glare Glass Pill Button:
 * Deep obsidian/accent frosted core, soft edge spotlight rim, delicate non-blinding glare sweep,
 * and smooth magnetic spring feedback.
 */
@Composable
fun SpecularActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    accentColor: Color = LocalKairosColors.current.accent,
    enabled: Boolean = true,
    height: Dp = 50.dp,
    cornerRadius: Dp = 16.dp,
    fontSize: TextUnit = 14.sp
) {
    val colors = LocalKairosColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "magnetBtnScale"
    )

    val inf = rememberInfiniteTransition(label = "glareHoverSweep")
    val sheenProgress by inf.animateFloat(
        initialValue = -0.65f,
        targetValue = 1.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "glarePos"
    )

    val shape = RoundedCornerShape(cornerRadius)
    val darkCore = if (colors.isDark) Color(0xFF141826) else accentColor
    val topFill = if (enabled) lerp(darkCore, accentColor, if (colors.isDark) 0.56f else 0.92f) else accentColor.copy(alpha = 0.25f)
    val bottomFill = if (enabled) lerp(darkCore, Color(0xFF0A0D16), if (colors.isDark) 0.45f else 0.16f) else accentColor.copy(alpha = 0.18f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .defaultMinSize(minHeight = height)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(topFill, bottomFill)))
            .drawWithContent {
                drawContent()
                if (enabled) {
                    val beamX = size.width * sheenProgress
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.11f),
                                Color.White.copy(alpha = 0.03f),
                                Color.Transparent
                            ),
                            start = Offset(beamX - size.width * 0.25f, 0f),
                            end = Offset(beamX + size.width * 0.18f, size.height)
                        )
                    )
                }
            }
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        lerp(accentColor, Color.White, 0.35f).copy(alpha = if (enabled) 0.55f else 0.15f),
                        accentColor.copy(alpha = if (enabled) 0.22f else 0.08f)
                    )
                ),
                shape = shape
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color(0xFFF1F5FD).copy(alpha = if (enabled) 0.94f else 0.48f),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                color = Color(0xFFF1F5FD).copy(alpha = if (enabled) 0.96f else 0.52f),
                fontSize = fontSize,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (trailingIcon != null) {
                Spacer(Modifier.width(7.dp))
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    tint = Color(0xFFF1F5FD).copy(alpha = if (enabled) 0.90f else 0.48f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
