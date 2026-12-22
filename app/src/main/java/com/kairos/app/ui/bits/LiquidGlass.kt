package com.kairos.app.ui.bits

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairos.app.ui.theme.LocalKairosColors
import kotlin.math.abs

enum class GlassVariant { REGULAR, CLEAR, TINTED }

/**
 * Apple Liquid Glass surface modifier (HIG materials.md / liquid-glass.md):
 * Translucent atmospheric fill, top-lit specular border highlight, and soft depth shadow.
 */
fun Modifier.liquidGlassSurface(
    shape: Shape,
    variant: GlassVariant = GlassVariant.REGULAR,
    tintColor: Color? = null
): Modifier = composed {
    val colors = LocalKairosColors.current
    val baseFill = when (variant) {
        GlassVariant.REGULAR -> if (colors.isDark) Color(0xCC121622) else Color(0xE8FFFFFF)
        GlassVariant.CLEAR -> if (colors.isDark) Color(0x8A101420) else Color(0xBEFFFFFF)
        GlassVariant.TINTED -> {
            val tint = tintColor ?: colors.accent
            if (colors.isDark) tint.copy(alpha = 0.20f) else tint.copy(alpha = 0.14f)
        }
    }

    val specularTop = Color.White.copy(alpha = if (colors.isDark) 0.13f else 0.85f)
    val specularMid = Color.White.copy(alpha = if (colors.isDark) 0.04f else 0.34f)
    val specularBottom = (tintColor ?: colors.border).copy(alpha = if (colors.isDark) 0.16f else 0.40f)

    this
        .shadow(
            elevation = if (colors.isDark) 10.dp else 5.dp,
            shape = shape,
            ambientColor = (tintColor ?: colors.accent).copy(alpha = 0.18f),
            spotColor = (tintColor ?: colors.accent).copy(alpha = 0.14f)
        )
        .clip(shape)
        .background(
            Brush.verticalGradient(
                colors = listOf(
                    baseFill,
                    baseFill.copy(alpha = (baseFill.alpha * 0.90f).coerceIn(0f, 1f))
                )
            )
        )
        .border(
            width = 1.dp,
            brush = Brush.verticalGradient(listOf(specularTop, specularMid, specularBottom)),
            shape = shape
        )
}

fun Modifier.kairosGlassCard(
    cornerRadius: Dp = 24.dp,
    tintColor: Color? = null
): Modifier = this.liquidGlassSurface(
    shape = RoundedCornerShape(cornerRadius),
    variant = if (tintColor != null) GlassVariant.TINTED else GlassVariant.REGULAR,
    tintColor = tintColor
)

@Composable
fun GradualBlurEdge(
    isTop: Boolean,
    height: Dp = 80.dp,
    solidPortion: Float = 0.72f,
    modifier: Modifier = Modifier
) {
    val colors = LocalKairosColors.current
    // Keep the scrim opaque through the actual bar area so scrolling content never
    // shows through the controls; fade only in the strip beyond the bar.
    val solid = solidPortion.coerceIn(0.1f, 0.95f)
    val scrim = colors.background.copy(alpha = 0.94f)
    val gradient = if (isTop) {
        Brush.verticalGradient(
            0f to scrim,
            solid to scrim,
            1f to Color.Transparent
        )
    } else {
        Brush.verticalGradient(
            0f to Color.Transparent,
            (1f - solid) to scrim,
            1f to scrim
        )
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(gradient)
    )
}

data class FloatingTabItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

/**
 * Floating Clear Apple Liquid Glass bottom navigation capsule:
 * stretchy fluid droplet indicator that visibly glides with spring overshoot,
 * soft accent halo, and individual icon lift & pop on selection.
 */
@Composable
fun LiquidGlassFloatingTabBar(
    tabs: List<FloatingTabItem>,
    selectedRoute: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKairosColors.current
    val haptic = LocalHapticFeedback.current
    val selectedIndex = tabs.indexOfFirst { it.route == selectedRoute }.coerceAtLeast(0)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(74.dp)
                .liquidGlassSurface(
                    shape = RoundedCornerShape(999.dp),
                    variant = GlassVariant.CLEAR
                )
                .padding(6.dp)
        ) {
            val slotWidth = maxWidth / tabs.size.coerceAtLeast(1)
            val indicatorX by animateDpAsState(
                targetValue = slotWidth * selectedIndex,
                animationSpec = spring(dampingRatio = 0.64f, stiffness = 290f),
                label = "tabPillX"
            )
            // Fluid droplet stretch when capsule travels swiftly between tabs
            val targetCenter = slotWidth * selectedIndex
            val deltaFraction = (abs((indicatorX - targetCenter).value) / maxWidth.value.coerceAtLeast(1f)).coerceIn(0f, 0.35f)
            val pillScaleY = 1f - deltaFraction * 0.42f
            val pillScaleX = 1f + deltaFraction * 0.65f

            Box(
                modifier = Modifier
                    .offset { IntOffset(indicatorX.roundToPx(), 0) }
                    .width(slotWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = pillScaleX
                        scaleY = pillScaleY
                    }
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                colors.accent.copy(alpha = if (colors.isDark) 0.24f else 0.18f),
                                colors.gold.copy(alpha = if (colors.isDark) 0.18f else 0.12f)
                            )
                        )
                    )
                    .border(
                        width = 0.9.dp,
                        brush = Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = if (colors.isDark) 0.20f else 0.55f),
                                colors.accent.copy(alpha = 0.38f)
                            )
                        ),
                        shape = RoundedCornerShape(999.dp)
                    )
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
            ) {
                tabs.forEach { tab ->
                    val isSelected = tab.route == selectedRoute
                    val interaction = remember { MutableInteractionSource() }
                    val iconScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.18f else 0.94f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 380f),
                        label = "tabIconScale_${tab.route}"
                    )
                    val iconLiftDp by animateDpAsState(
                        targetValue = if (isSelected) (-1.5).dp else 0.dp,
                        animationSpec = spring(dampingRatio = 0.65f, stiffness = 360f),
                        label = "tabIconLift_${tab.route}"
                    )
                    val itemTint by animateColorAsState(
                        targetValue = if (isSelected) colors.accent else colors.textPrimary.copy(alpha = 0.68f),
                        animationSpec = tween(260),
                        label = "tabItemTint_${tab.route}"
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(
                                interactionSource = interaction,
                                indication = null
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(tab.route)
                            }
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = itemTint,
                            modifier = Modifier
                                .size(23.dp)
                                .offset(y = iconLiftDp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                }
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = tab.label,
                            color = itemTint,
                            fontSize = 11.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}
