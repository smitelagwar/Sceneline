package com.example.core.design

import com.example.core.design.components.LaunchIntroChoreography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchIntroChoreographyTest {

    @Test
    fun motionTokens_useCrisp1850msCinematicLaunchAndCollapseForReducedMotion() {
        val standard = SceneMotionTokens(reducedMotion = false)
        assertEquals(1850, standard.launchIntroTotalMs)
        assertEquals(0.70f, standard.launchIntroDissolveStartFraction, 0.0001f)
        assertEquals(55, standard.tapFeedbackMs)
        assertEquals(75, standard.cueHighlightMs)
        assertEquals(105, standard.hudEnterMs)
        assertEquals(130, standard.hudExitMs)
        assertEquals(160, standard.screenTransitionMs)
        assertEquals(150, standard.sceneSwitchMs)
        assertEquals(175, standard.sheetTransitionMs)

        val reduced = SceneMotionTokens(reducedMotion = true)
        assertEquals(200, reduced.launchIntroTotalMs)
        assertEquals(0.35f, reduced.launchIntroDissolveStartFraction, 0.0001f)
        assertEquals(0, reduced.tapFeedbackMs)
        assertEquals(0, reduced.cueHighlightMs)
        assertEquals(0, reduced.hudEnterMs)
        assertEquals(0, reduced.hudExitMs)
        assertEquals(0, reduced.screenTransitionMs)
        assertEquals(0, reduced.sceneSwitchMs)
        assertEquals(0, reduced.sheetTransitionMs)
    }

    @Test
    fun startFrame_isCleanDarkStageHoldingUnderlyingContent() {
        val frame = LaunchIntroChoreography.evaluate(rawProgress = 0f, reducedMotion = false)

        assertEquals(1f, frame.backdropAlpha, 0.0001f)
        assertEquals(0f, frame.haloAlpha, 0.0001f)
        assertEquals(0f, frame.upperBarProgress, 0.0001f)
        assertEquals(0f, frame.lowerBarProgress, 0.0001f)
        assertEquals(0f, frame.sparkProgress, 0.0001f)
        assertEquals(0f, frame.wordmarkAlpha, 0.0001f)
        assertEquals(14f, frame.wordmarkOffsetDp, 0.001f)
        assertEquals(4.5f, frame.wordmarkLetterSpacingSp, 0.001f)
        assertEquals(1.0f, frame.brandScale, 0.0001f)
        assertEquals(0.95f, frame.contentScale, 0.0001f)
        assertEquals(0f, frame.contentAlpha, 0.0001f)
        assertFalse(frame.isDissolving)
    }

    @Test
    fun barAssembly_staggersLowerBarBehindUpperBarAndLocksCleanly() {
        val midGlide = LaunchIntroChoreography.evaluate(rawProgress = 0.14f, reducedMotion = false)
        assertTrue(midGlide.upperBarProgress > 0.20f)
        assertTrue(midGlide.lowerBarProgress > 0f)
        assertTrue(
            "Upper teal bar should lead lower ivory bar during calm staggered entry",
            midGlide.upperBarProgress > midGlide.lowerBarProgress,
        )
        assertEquals(0f, midGlide.sparkProgress, 0.0001f)

        val settled = LaunchIntroChoreography.evaluate(rawProgress = 0.48f, reducedMotion = false)
        assertEquals(1f, settled.upperBarProgress, 0.001f)
        assertEquals(1f, settled.lowerBarProgress, 0.001f)
        assertTrue(settled.sparkProgress > 0.95f)
        assertTrue(settled.sheenProgress in 0f..1f)
    }

    @Test
    fun wordmarkAndPoisedHold_settleFullySoViewerClearlySeesLogoBeforeZoom() {
        val midWordmark = LaunchIntroChoreography.evaluate(rawProgress = 0.43f, reducedMotion = false)
        assertTrue(midWordmark.wordmarkAlpha in 0.2f..0.95f)
        assertTrue(midWordmark.wordmarkOffsetDp in 0.5f..13.5f)
        assertTrue(midWordmark.wordmarkLetterSpacingSp in 0.9f..4.2f)

        val poise = LaunchIntroChoreography.evaluate(rawProgress = 0.64f, reducedMotion = false)
        assertEquals(1f, poise.upperBarProgress, 0.0001f)
        assertEquals(1f, poise.lowerBarProgress, 0.0001f)
        assertEquals(1f, poise.sparkProgress, 0.0001f)
        assertEquals(1f, poise.sparkScale, 0.0001f)
        assertEquals(1f, poise.wordmarkAlpha, 0.0001f)
        assertEquals(0f, poise.wordmarkOffsetDp, 0.0001f)
        assertEquals(0.8f, poise.wordmarkLetterSpacingSp, 0.001f)
        assertTrue(poise.sheenProgress < 0f)
        assertEquals(1.0f, poise.brandScale, 0.0001f)
        assertEquals(1.0f, poise.brandAlpha, 0.0001f)
        assertFalse(poise.isDissolving)
    }

    @Test
    fun zoomTowardViewerFinale_growsLogoDramaticallyPastCameraWhileWarmAppArrives() {
        // Early push-in: logo is already noticeably growing toward viewer while staying bold & legible
        val earlyZoom = LaunchIntroChoreography.evaluate(rawProgress = 0.76f, reducedMotion = false)
        assertTrue(earlyZoom.isDissolving)
        assertTrue("Logo should start growing toward viewer immediately", earlyZoom.brandScale > 1.15f)
        assertEquals("Hero logo stays opaque during initial push-in", 1.0f, earlyZoom.brandAlpha, 0.01f)
        assertTrue("Wordmark begins softening ahead of emblem", earlyZoom.wordmarkAlpha < earlyZoom.brandAlpha)

        // Mid zoom-through: dramatic scale growth while backdrop melts and warm app glides forward
        val midZoom = LaunchIntroChoreography.evaluate(rawProgress = 0.85f, reducedMotion = false)
        assertTrue(midZoom.isDissolving)
        assertTrue("Mid-zoom brandScale should be clearly approaching viewer", midZoom.brandScale in 1.45f..2.35f)
        assertTrue(midZoom.brandAlpha in 0.08f..0.95f)
        assertTrue(midZoom.backdropAlpha in 0.08f..0.95f)
        assertTrue(midZoom.contentScale > 0.95f && midZoom.contentScale < 1.0f)
        assertTrue(midZoom.contentAlpha > 0.1f && midZoom.contentAlpha < 1.0f)

        // Final frame: logo reaches 2.45x and cleanly disappears, app sits at 1.0x / 1.0 alpha
        val endFrame = LaunchIntroChoreography.evaluate(rawProgress = 1.0f, reducedMotion = false)
        assertTrue(endFrame.isDissolving)
        assertEquals(LaunchIntroChoreography.ZOOM_THROUGH_MAX_SCALE, endFrame.brandScale, 0.001f)
        assertEquals(0f, endFrame.brandAlpha, 0.0001f)
        assertEquals(0f, endFrame.backdropAlpha, 0.0001f)
        assertEquals(0f, endFrame.haloAlpha, 0.0001f)
        assertEquals(1.0f, endFrame.contentScale, 0.0001f)
        assertEquals(1.0f, endFrame.contentAlpha, 0.0001f)
    }

    @Test
    fun reducedMotion_disablesScaleAndTranslationUsingCleanCrossfadeOnly() {
        val early = LaunchIntroChoreography.evaluate(rawProgress = 0.10f, reducedMotion = true)
        assertEquals(1f, early.upperBarProgress, 0.0001f)
        assertEquals(1f, early.lowerBarProgress, 0.0001f)
        assertEquals(1f, early.sparkProgress, 0.0001f)
        assertEquals(1f, early.wordmarkAlpha, 0.0001f)
        assertEquals(0f, early.wordmarkOffsetDp, 0.0001f)
        assertEquals(1.0f, early.brandScale, 0.0001f)
        assertEquals(1.0f, early.contentScale, 0.0001f)
        assertFalse(early.isDissolving)

        val midFade = LaunchIntroChoreography.evaluate(rawProgress = 0.675f, reducedMotion = true)
        assertTrue(midFade.isDissolving)
        assertEquals(1.0f, midFade.brandScale, 0.0001f)
        assertEquals(1.0f, midFade.contentScale, 0.0001f)
        assertEquals(0.5f, midFade.backdropAlpha, 0.02f)
        assertEquals(0.5f, midFade.contentAlpha, 0.02f)

        val end = LaunchIntroChoreography.evaluate(rawProgress = 1.0f, reducedMotion = true)
        assertEquals(0f, end.backdropAlpha, 0.0001f)
        assertEquals(0f, end.brandAlpha, 0.0001f)
        assertEquals(1f, end.contentAlpha, 0.0001f)
    }
}
