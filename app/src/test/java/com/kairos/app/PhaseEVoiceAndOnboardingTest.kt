package com.kairos.app

import com.kairos.app.data.preferences.KaiVoicePack
import com.kairos.app.ui.kairos2.KaiExpression
import com.kairos.app.ui.kairos2.KaiTapReaction
import com.kairos.app.ui.screens.OnboardingNameAssemblyMath
import com.kairos.app.ui.voice.KaiSituationalEvent
import com.kairos.app.ui.voice.KaiTourCatalog
import com.kairos.app.ui.voice.KaiVoiceEvent
import com.kairos.app.ui.voice.KairoVoiceLinesCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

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
    fun tourCatalog_usesOpenModelOggNarrationAndPreservesStopOrder() {
        val stopIds = KaiTourCatalog.stops.map { it.id }
        assertFalse(stopIds.any { it.contains("vault", ignoreCase = true) })
        assertEquals(listOf("focus", "youtube", "exams", "calendar", "chronograph", "settings", "home"), stopIds)

        val chrono = KaiTourCatalog.stops.first { it.id == "chronograph" }
        assertEquals("audio/onboarding/08_tour_chronograph.ogg", chrono.voiceLine?.clipId)
        assertEquals("audio/onboarding/15_welcome_to_kairo.ogg", KaiTourCatalog.stops.last().voiceLine?.clipId)
    }

    @Test
    fun voiceCatalog_rotatesWithoutImmediateRepeatAndGuardsPhysicsQuips() {
        KairoVoiceLinesCatalog.resetRotationHistory()
        val rng = Random(42)

        // Multi-take rotation never repeats the same clip back-to-back for every event & pack
        for (pack in KaiVoicePack.entries) {
            for (event in KaiVoiceEvent.entries) {
                var prev = KairoVoiceLinesCatalog.clipForEvent(event, pack, subjectName = "Physics", random = rng).clipId
                repeat(12) {
                    val next = KairoVoiceLinesCatalog.clipForEvent(event, pack, subjectName = "Physics", random = rng).clipId
                    assertNotEquals("Immediate repeat for $pack/$event", prev, next)
                    prev = next
                }
            }
        }

        // Chill Physics lecture jokes ONLY play for Physics subjects
        val bioCandidates = KairoVoiceLinesCatalog.candidatesForEvent(KaiVoiceEvent.LECTURE_TRACKING, KaiVoicePack.CHILL, "Biology")
        val physCandidates = KairoVoiceLinesCatalog.candidatesForEvent(KaiVoiceEvent.LECTURE_TRACKING, KaiVoicePack.CHILL, "Physics Paper I")
        assertTrue(bioCandidates.isNotEmpty())
        assertTrue(physCandidates.isNotEmpty())
        assertTrue(bioCandidates.none { it.contextGuard.equals("physics", ignoreCase = true) })
        assertTrue(physCandidates.all { it.contextGuard.equals("physics", ignoreCase = true) })
    }

    @Test
    fun reactionsAndSituationalLines_coverExpressionsAndRareEasterEggs() {
        KairoVoiceLinesCatalog.resetRotationHistory()
        val rng = Random(7)

        for (tap in KaiTapReaction.entries) {
            val line = KairoVoiceLinesCatalog.nextReactionLine(tap, rareChance = 0f, random = rng)
            assertFalse(line.rare)
            assertTrue(line.clipId.endsWith(".ogg"))
        }

        val rareLine = KairoVoiceLinesCatalog.nextReactionLine(KaiTapReaction.HI, rareChance = 1f, random = rng)
        assertTrue(rareLine.rare)
        assertTrue(rareLine.expression in setOf(KaiExpression.WINK, KaiExpression.SARCASTIC, KaiExpression.CELEBRATING))

        assertEquals(25, KairoVoiceLinesCatalog.standardReactionLines.size)
        assertEquals(9, KairoVoiceLinesCatalog.rareReactionLines.size)

        for (sit in KaiSituationalEvent.entries) {
            val calm = KairoVoiceLinesCatalog.situationalLine(sit, KaiVoicePack.CALM, rng)
            val chill = KairoVoiceLinesCatalog.situationalLine(sit, KaiVoicePack.CHILL, rng)
            assertTrue(calm.clipId.endsWith(".ogg"))
            assertTrue(chill.clipId.endsWith(".ogg"))
        }
    }

    @Test
    fun bundledVoiceAssets_contain228OpenModelOggClipsAndZeroLegacyMp3s() {
        val assetRoot = listOf(
            File("src/main/assets/voice"),
            File("app/src/main/assets/voice")
        ).firstOrNull { it.exists() }
        if (assetRoot != null) {
            val oggFiles = assetRoot.walkTopDown().filter { it.isFile && it.extension.equals("ogg", ignoreCase = true) }.toList()
            val mp3Files = assetRoot.walkTopDown().filter { it.isFile && it.extension.equals("mp3", ignoreCase = true) }.toList()
            assertEquals(0, mp3Files.size)
            assertEquals(228, oggFiles.size)
            assertEquals(228, KairoVoiceLinesCatalog.allLines.size)

            val uniqueClipIds = KairoVoiceLinesCatalog.allLines.map { it.clipId }.toSet()
            assertEquals(228, uniqueClipIds.size)

            KairoVoiceLinesCatalog.allLines.forEach { line ->
                val f = File(assetRoot, line.clipId)
                assertTrue("Missing clip ${line.clipId}", f.isFile && f.length() > 0L)
            }

            val manifestText = File(assetRoot, "manifest.json").readText(Charsets.UTF_8)
            assertTrue(manifestText.contains("\"license\": \"Apache-2.0\""))
            assertTrue(manifestText.contains("\"review_required_count\": 0"))
            assertTrue(manifestText.contains("\"envelope\""))
            assertFalse(File(assetRoot, "manifest.csv").exists())
        }
    }
}
