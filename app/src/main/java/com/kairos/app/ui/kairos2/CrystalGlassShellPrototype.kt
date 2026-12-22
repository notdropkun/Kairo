package com.kairos.app.ui.kairos2

import androidx.annotation.DrawableRes
import com.kairos.app.ui.theme.LocalKairosColors
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.geometry.Rect
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairos.app.R
import com.kairos.app.ui.voice.KaiTourStop
import com.kairos.app.ui.voice.kaiTourAnchor

enum class Kairos2NavTab(val route:String,val label:String,@param:DrawableRes val iconRes:Int) {
    HOME("home","Home",R.drawable.ic_ph_house_simple),
    FOCUS("focus","Focus",R.drawable.ic_ph_timer),
    EXAMS("exams","Exams",R.drawable.ic_ph_folder_simple),
    CALENDAR("calendar","Calendar",R.drawable.ic_ph_calendar_dots)
}

/** Captured page blur behind tint, thin specular edge, no solid gradient backdrop. */
@Composable
private fun GlassCapsule(modifier: Modifier = Modifier, edgeLens: Boolean = false, dockSurface: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.clip(CircleShape)) {
        KairoGlassSample(Modifier.matchParentSize(), edgeLens = edgeLens)
        Box(Modifier.matchParentSize()
            .background(Brush.verticalGradient(if (dockSurface) listOf(Color(0x801D2531), Color(0x9410151D))
                else listOf(Color(0x541D2531), Color(0x6410151D))))
            .border(1.dp,Brush.verticalGradient(listOf(Color(0xA1E0ECFF),Color(0x354E607C),Color(0x6A9DAFCB))),CircleShape))
        content()
    }
}
@Composable
fun CrystalGlassHeader(onLogoTap:()->Unit,onSettingsTap:()->Unit,modifier:Modifier=Modifier,onGearBounds:(Rect)->Unit={}) {
    Row(modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=9.dp),
        horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
        Row(
            Modifier.heightIn(min = 48.dp).clip(CircleShape)
                .clickable(role = Role.Button, onClick = onLogoTap)
                .semantics { contentDescription = "Kairo Home" }.padding(end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(painterResource(R.drawable.ic_timefold), contentDescription = null, modifier = Modifier.size(30.dp))
            Text("kairo", color = Kairos2Tokens.OffWhite, fontFamily = Kairos2Tokens.SpaceMonoFamily,
                fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
            Box(Modifier.align(Alignment.CenterVertically).offset(y = 7.dp).size(5.dp)
                .background(Kairos2Tokens.Sapphire, CircleShape))
        }
        GlassCapsule(Modifier.kaiTourAnchor(KaiTourStop.SETTINGS).size(46.dp).onGloballyPositioned { onGearBounds(it.boundsInRoot()) }.clickable(role=Role.Button,onClick=onSettingsTap)
            .semantics{contentDescription="Settings"}) {
            Icon(painterResource(R.drawable.ic_ph_gear_six),contentDescription=null,
                tint=Kairos2Tokens.OffWhite,modifier=Modifier.align(Alignment.Center).size(24.dp))
        }
    }
}

/** IRL's draggable lens, projected landing and independent pressed scale. */
@Composable
fun LiquidRecompileDock(
    selectedTab: Kairos2NavTab,
    onSelectTab: (Kairos2NavTab) -> Unit,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = rememberReducedMotion()
) {
    val mercury = LocalKairosColors.current.accent == Color(0xFFD2DCE3)
    val tabs = Kairos2NavTab.entries
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val selectedIndex = if (rtl) tabs.lastIndex - selectedTab.ordinal else selectedTab.ordinal
    val currentSelection by rememberUpdatedState(selectedIndex)
    val haptics by rememberUpdatedState(LocalHapticFeedback.current)
    val selectTab by rememberUpdatedState(onSelectTab)
    val lens = remember { Animatable(selectedIndex.toFloat()) }
    var dragIndex by remember { mutableFloatStateOf(Float.NaN) }
    var releaseIndex by remember { mutableFloatStateOf(Float.NaN) }
    val dragging = !dragIndex.isNaN()
    LaunchedEffect(selectedIndex, dragging, reducedMotion) {
        if (!dragging) {
            if (reducedMotion) lens.snapTo(selectedIndex.toFloat())
            else {
                if (!releaseIndex.isNaN()) {
                    lens.snapTo(releaseIndex)
                    releaseIndex = Float.NaN
                }
                lens.animateTo(selectedIndex.toFloat(), spring(dampingRatio = .76f, stiffness = 430f))
            }
        }
    }
    val stretch = animateFloatAsState(if (dragging && !reducedMotion) 1.065f else 1f,
        if (reducedMotion) snap() else spring(stiffness = 500f), label = "Dock lens stretch")

    GlassCapsule(modifier.widthIn(max = 430.dp).fillMaxWidth().padding(horizontal = 22.dp, vertical = 6.dp),
        edgeLens = !reducedMotion, dockSurface = true) {
        Row(
            Modifier.fillMaxWidth().padding(5.dp)
                .pointerInput(rtl) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val cell = size.width.toFloat() / tabs.size
                        if (cell <= 0f || abs(down.position.x - (currentSelection + .5f) * cell) > cell * .65f)
                            return@awaitEachGesture
                        val velocity = VelocityTracker()
                        velocity.addPosition(down.uptimeMillis, down.position)
                        val start = lens.value
                        var lastCrossing = start.roundToInt()
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    if (!dragIndex.isNaN() && !change.isConsumed) {
                                        change.consume()
                                        val projected = dragIndex + velocity.calculateVelocity().x / cell * .12f
                                        val physical = projected.roundToInt().coerceIn(0, tabs.lastIndex)
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        selectTab(tabs[if (rtl) tabs.lastIndex - physical else physical])
                                    }
                                    break
                                }
                                if (change.isConsumed) break
                                val dx = change.position.x - down.position.x
                                if (!dragIndex.isNaN() || abs(dx) > viewConfiguration.touchSlop * .45f) {
                                    change.consume()
                                    velocity.addPosition(change.uptimeMillis, change.position)
                                    dragIndex = (start + dx / cell).coerceIn(0f, tabs.lastIndex.toFloat())
                                    val crossing = dragIndex.roundToInt()
                                    if (crossing != lastCrossing) {
                                        lastCrossing = crossing
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            }
                        } finally {
                            releaseIndex = dragIndex
                            dragIndex = Float.NaN
                        }
                    }
                }
                .drawWithCache {
                    val cell = size.width / tabs.size
                    val fill = Brush.verticalGradient(if (mercury) listOf(Color(0x907E8D99), Color(0x50818F9B)) else listOf(Color(0x705D80B4), Color(0x3E334964)))
                    val rim = Brush.verticalGradient(if (mercury) listOf(Color(0xCCF2F6F8), Color(0x81818F9B), Color(0x90D2DCE3)) else listOf(Color(0xBBD7E8FF), Color(0x62536D96), Color(0x859DB4DE)))
                    val stroke = Stroke(.8.dp.toPx())
                    onDrawBehind {
                        val position = if (dragIndex.isNaN()) lens.value else dragIndex
                        val width = cell * stretch.value
                        val left = position * cell + (cell - width) / 2
                        val corner = CornerRadius(minOf(width, size.height) / 2)
                        val topLeft = Offset(left, 0f)
                        val dimensions = Size(width, size.height)
                        drawRoundRect(fill, topLeft, dimensions, corner)
                        drawRoundRect(rim, topLeft, dimensions, corner, style = stroke)
                    }
                }.selectableGroup(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val active = selectedTab == tab
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val pressScale = animateFloatAsState(if (pressed && !reducedMotion) .92f else 1f,
                    if (reducedMotion) snap() else spring(dampingRatio = .63f, stiffness = 550f), label = "Dock tab press")
                val ink = if (active) Color(0xFFF2F6FF) else Color(0xFFB9C3D1)
                Box(
                    Modifier.weight(1f).heightIn(min = 55.dp).clip(CircleShape)
                        .selectable(selected = active, interactionSource = interaction, indication = null,
                            role = Role.Tab, onClick = {
                                if (!active) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectTab(tab)
                            }).padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(Modifier.graphicsLayer { scaleX = pressScale.value; scaleY = pressScale.value },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(painterResource(tab.iconRes), contentDescription = null, tint = ink, modifier = Modifier.size(26.dp))
                        Text(tab.label, color = ink, fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}
