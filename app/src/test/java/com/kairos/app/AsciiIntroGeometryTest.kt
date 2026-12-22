package com.kairos.app
import com.kairos.app.ui.kairos2.AsciiIntroGeometry as G
import com.kairos.app.ui.screens.OnboardingNameAssemblyMath.assembledPartsForDraft
import org.junit.Assert.*
import org.junit.Test

class AsciiIntroGeometryTest {
    @Test fun keyboardAndViewportKeepTargetsInsideScreen() {
        val cases=listOf(320f to 560f,360f to 800f,393f to 873f,412f to 915f,360f to 390f,360f to 300f,600f to 970f)
        for((w,h) in cases) {
            val l=G.layout(w,h)
            for(r in listOf(l.greeting,l.greetingButton,l.nameTitle,l.nameField,l.nameButton,l.mascot)) {
                assertTrue(r.x>=0 && r.y>=0 && r.x+r.width<=w+.01 && r.y+r.height<=h+.01)
            }
            assertTrue(l.nameTitle.y+l.nameTitle.height<l.nameField.y)
            assertTrue(l.nameField.y+l.nameField.height<=l.nameButton.y)
            assertTrue(l.mascot.y+l.mascot.height<=l.nameTitle.y+.01)
        }
    }
    @Test fun rainDensityAndFall() {
        for(w in listOf(320f,360f,412f,768f)) assertTrue(G.rainColumns(w,1f) in 42..96)
        assertEquals(0f,G.fall(-1f,0f,1f),.0001f)
        assertEquals(1f,G.fall(1f,0f,1f),.0001f)
        assertTrue(G.fall(.75f,0f,1f)>G.fall(.5f,0f,1f))
    }
    @Test fun nameAssemblyReversible() {
        assertEquals(0, assembledPartsForDraft(""))
        assertEquals(1, assembledPartsForDraft(" A "))
        assertEquals(3, assembledPartsForDraft("Kai"))
        assertEquals(4, assembledPartsForDraft("Kairo"))
        assertEquals(0, assembledPartsForDraft("  "))
        assertEquals(1, assembledPartsForDraft("😀"))
    }
}
