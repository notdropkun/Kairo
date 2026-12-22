package com.kairos.app.ui.kairos2

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.kairos.app.R

object Kairos2Tokens {
    // Minimal Graphite & Clear Glass Palette (Spec §2, §4, §7, §8, §9, §10)
    val Graphite = Color(0xFF101115)
    val GraphiteElevated = Color(0xFF1A1D23)
    val GraphitePanel = Color(0xFF1A1D23)
    val Hairline = Color(0xFF30343D)
    val ScrimShade = Color(0xB0050609)

    val OffWhite = Color(0xFFF0F2F5)
    val MutedGray = Color(0xFFA0A7B4)
    val SubtleSlate = Color(0xFF8393A7)

    val Sapphire = Color(0xFFA5CAFF)
    val Amethyst = Color(0xFFC4A9FF)
    val TitaniumLight = Color(0xFFC3CBD5)
    val TitaniumMid = Color(0xFF798496)
    val TitaniumDark = Color(0xFF282E3A)

    val ClearGlassTint = Color(0x18101114)
    val ClearGlassRim = Color(0x65D0E1FF)
    val ClearGlassInnerHighlight = Color(0x28FFFFFF)

    val FolderBack = Color(0xFF222A35)
    val FolderOutline = Color(0xFF53637A)
    val FolderPaperA = Color(0xFF252C37)
    val FolderPaperB = Color(0xFF303846)
    val FolderFrontBorder = Color(0xFF586981)

    val SpaceMonoFamily = FontFamily(
        Font(R.font.space_mono_regular, FontWeight.Normal),
        Font(R.font.space_mono_bold, FontWeight.Bold)
    )
}

fun isReducedMotionEnabled(context: Context): Boolean = runCatching {
    val scale = Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f
    )
    scale <= 0.01f
}.getOrDefault(false)

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) { isReducedMotionEnabled(context) }
}
