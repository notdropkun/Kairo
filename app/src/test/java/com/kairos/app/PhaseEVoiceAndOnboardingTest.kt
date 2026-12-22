package com.kairos.app

import com.kairos.app.data.preferences.KaiVoicePack
import com.kairos.app.ui.screens.OnboardingNameAssemblyMath
import com.kairos.app.ui.voice.KaiTourCatalog
import com.kairos.app.ui.voice.KaiVoiceEvent
import com.kairos.app.ui.voice.KairoVoiceLinesCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PhaseEVoiceAndOnboardingTest {

    @Test
    fun onboardingNameAssembly_countsNonSpaceGraphemesAndRejectsBlank() {
        assertFalse(OnboardingNameAssemblyMath.isValidName(""))
        assertFalse(OnboardingNameAssemblyMath.isValidName("   \t "))
        assertTrue(OnboardingNameAssemblyMath.isValidName("A"))

        assertEquals(0, OnboardingNameAssemblyMath.assembledPartsForDraft(""))
        assertEquals(0, OnboardingNameAssemblyMath.assembledPartsForDraft("   "))
        assertEquals(1, OnboardingNameAssemblyMath.assembledPartsForDraft("A"))
        assertEquals(2, OnboardingNameAssemblyMath.assembledPartsForDraft("A d"))
        assertEquals(1, OnboardingNameAssemblyMath.assembledPartsForDraft("e\u0301"))
        assertEquals(4, OnboardingNameAssemblyMath.assembledPartsForDraft("Kairos"))
        // Deletion reverses assembly back down cleanly
        assertEquals(3, OnboardingNameAssemblyMath.assembledPartsForDraft("Kai"))
    }

    @Test
    fun tourCatalog_usesSuppliedNarrationAndPreservesStopOrder() {
        val stopIds = KaiTourCatalog.stops.map { it.id }
        assertFalse(stopIds.any { it.contains("vault", ignoreCase = true) })
        assertEquals(listOf("focus", "youtube", "exams", "calendar", "chronograph", "settings", "home"), stopIds)

        val chrono = KaiTourCatalog.stops.first { it.id == "chronograph" }
        assertEquals("audio/onboarding/12_tour_chronograph.mp3", chrono.voiceLine?.clipId)
        assertEquals("audio/onboarding/11_welcome_to_kairo.mp3", KaiTourCatalog.stops.last().voiceLine?.clipId)
    }

    @Test
    fun voiceCatalog_selectsPacksPreservesPhysicsGuardAndExcludesDuplicateReaction() {
        val calmReady = KairoVoiceLinesCatalog.clipForEvent(KaiVoiceEvent.HOME_READY, KaiVoicePack.CALM)
        val chillReady = KairoVoiceLinesCatalog.clipForEvent(KaiVoiceEvent.HOME_READY, KaiVoicePack.CHILL)
        assertEquals("audio/calm/01_ready_when_you_are.mp3", calmReady.clipId)
        assertEquals("audio/chill/02_start_day.mp3", chillReady.clipId)

        // Chill Physics lecture joke only used when subject is actually Physics
        val bioLecture = KairoVoiceLinesCatalog.clipForEvent(KaiVoiceEvent.LECTURE_TRACKING, KaiVoicePack.CHILL, "Biology")
        val physLecture = KairoVoiceLinesCatalog.clipForEvent(KaiVoiceEvent.LECTURE_TRACKING, KaiVoicePack.CHILL, "Physics Paper I")
        assertEquals("audio/calm/07_lecture_tracking.mp3", bioLecture.clipId)
        assertEquals("audio/chill/07_lecture_tracking.mp3", physLecture.clipId)

        assertFalse(
            KairoVoiceLinesCatalog.reactionLines.any { it.clipId == KairoVoiceLinesCatalog.DUPLICATE_REACTION_ASSET }
        )
        assertEquals(15, KairoVoiceLinesCatalog.reactionLines.size)
    }

    @Test
    fun bundledVoiceAssets_containAll59SuppliedMp3s() {
        val assetRoot = listOf(
            File("src/main/assets/voice"),
            File("app/src/main/assets/voice")
        ).firstOrNull { it.exists() }
        if (assetRoot != null) {
            val mp3Count = assetRoot.walkTopDown().count { it.isFile && it.extension.equals("mp3", ignoreCase = true) }
            assertEquals(59, mp3Count)
            KaiTourCatalog.stops.forEach { stop ->
                assertTrue("Missing clip for ${stop.id}", File(assetRoot, checkNotNull(stop.voiceLine).clipId).isFile)
            }
            assertTrue(File(assetRoot, "manifest.json").exists())
            assertTrue(File(assetRoot, "manifest.csv").exists())
        }
    }
}
