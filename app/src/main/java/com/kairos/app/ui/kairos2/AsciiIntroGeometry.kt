package com.kairos.app.ui.kairos2

import kotlin.math.max
import kotlin.math.min

/** Unit-free geometry. Call with dp or px consistently. */
object AsciiIntroGeometry {
    data class Rect(val x: Float, val y: Float, val width: Float, val height: Float) {
        val cx get() = x + width/2
        val cy get() = y + height/2
    }
    data class Layout(val greeting: Rect, val greetingButton: Rect, val nameTitle: Rect,
        val nameField: Rect, val nameButton: Rect, val mascot: Rect)
    fun layout(width: Float, height: Float): Layout {
        require(width > 0 && height > 0)
        val unit = width / 360f
        val compact = height / width < 1.65f
        val nameFieldWidth = width*.85f
        val fieldH = min(52f*unit,height*.16f)
        val buttonH = min(52f*unit,height*.155f)
        val nameFieldY = height*(if(compact) .62f else .60f)
        val bot = min(min(width*.79f,height*(if(compact) .55f else .43f)), (nameFieldY-fieldH*1.14f).coerceAtLeast(1f))
        return Layout(
            greeting = Rect(width*.07f,height*.30f,width*.86f,min(width*.62f,height*.26f)),
            greetingButton = Rect(width*.25f,height*.78f,width*.50f,buttonH),
            nameTitle = Rect(width*.06f,nameFieldY-fieldH*.92f,width*.88f,fieldH*.72f),
            nameField = Rect((width-nameFieldWidth)/2,nameFieldY,nameFieldWidth,fieldH),
            nameButton = Rect(width*.25f,min(nameFieldY+fieldH+height*.035f,height-buttonH-height*.04f),width*.50f,buttonH),
            mascot = Rect((width-bot)/2,max(0f,nameFieldY-fieldH*1.12f-bot),bot,bot)
        )
    }
    fun rainColumns(width:Float, density:Float): Int =
        (width/(5.4f*density)).toInt().coerceIn(42,96)
    fun fall(elapsed: Float, start:Float, duration:Float): Float {
        val t=((elapsed-start)/duration).coerceIn(0f,1f)
        return t*t*(.50f+.50f*t)
    }
}
