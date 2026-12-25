package erl.bilico.feature.video

import erl.bilico.player.VideoResizeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FullscreenAndResizeLogicTest {

    @Test
    fun resolveEffectiveAllowLandscapeRespectsFoldableOuterScreen() {
        assertFalse(resolveEffectiveAllowLandscape(rawAllowLandscape = false, foldableMode = false, isWideScreen = true))
        assertTrue(resolveEffectiveAllowLandscape(rawAllowLandscape = true, foldableMode = false, isWideScreen = false))
        assertFalse(resolveEffectiveAllowLandscape(rawAllowLandscape = true, foldableMode = true, isWideScreen = false))
        assertTrue(resolveEffectiveAllowLandscape(rawAllowLandscape = true, foldableMode = true, isWideScreen = true))
    }

    @Test
    fun tabletWithoutAllowLandscapeEntersFullscreenSynchronouslyOnLandscapeRotation() {
        assertTrue(
            shouldAutoEnterFullscreenOnWindowLandscape(
                wasWindowLandscape = false,
                nowWindowLandscape = true,
                fullscreen = false,
                effectiveAllowLandscape = false,
                landscapeAutoFullscreen = false,
                allowAutoLandscape = true,
                inPipMode = false,
                orientationEnabled = true,
            ),
        )
    }

    @Test
    fun tabletWithAllowLandscapeAndAutoFullscreenOffStaysInSplitLayout() {
        assertFalse(
            shouldAutoEnterFullscreenOnWindowLandscape(
                wasWindowLandscape = false,
                nowWindowLandscape = true,
                fullscreen = false,
                effectiveAllowLandscape = true,
                landscapeAutoFullscreen = false,
                allowAutoLandscape = true,
                inPipMode = false,
                orientationEnabled = true,
            ),
        )
    }

    @Test
    fun tabletWithAllowLandscapeAndAutoFullscreenOnEntersFullscreenSynchronously() {
        assertTrue(
            shouldAutoEnterFullscreenOnWindowLandscape(
                wasWindowLandscape = false,
                nowWindowLandscape = true,
                fullscreen = false,
                effectiveAllowLandscape = true,
                landscapeAutoFullscreen = true,
                allowAutoLandscape = true,
                inPipMode = false,
                orientationEnabled = true,
            ),
        )
    }

    @Test
    fun synchronousAutoEnterSkipsPortraitVideosPipAndAlreadyLandscape() {
        assertFalse(
            shouldAutoEnterFullscreenOnWindowLandscape(
                wasWindowLandscape = false,
                nowWindowLandscape = true,
                fullscreen = false,
                effectiveAllowLandscape = false,
                landscapeAutoFullscreen = false,
                allowAutoLandscape = false,
                inPipMode = false,
                orientationEnabled = true,
            ),
        )
        assertFalse(
            shouldAutoEnterFullscreenOnWindowLandscape(
                wasWindowLandscape = true,
                nowWindowLandscape = true,
                fullscreen = false,
                effectiveAllowLandscape = false,
                landscapeAutoFullscreen = false,
                allowAutoLandscape = true,
                inPipMode = false,
                orientationEnabled = true,
            ),
        )
        assertFalse(
            shouldAutoEnterFullscreenOnWindowLandscape(
                wasWindowLandscape = false,
                nowWindowLandscape = true,
                fullscreen = false,
                effectiveAllowLandscape = false,
                landscapeAutoFullscreen = false,
                allowAutoLandscape = true,
                inPipMode = true,
                orientationEnabled = true,
            ),
        )
    }

    @Test
    fun autoEnteredFullscreenExitsSynchronouslyWhenWindowReturnsToPortrait() {
        assertTrue(
            shouldAutoExitFullscreenOnWindowPortrait(
                wasWindowLandscape = true,
                nowWindowLandscape = false,
                fullscreen = true,
                isManualFS = false,
                effectiveAllowLandscape = false,
                landscapeAutoFullscreen = false,
                allowAutoLandscape = true,
                inPipMode = false,
                orientationEnabled = true,
            ),
        )
        assertFalse(
            shouldAutoExitFullscreenOnWindowPortrait(
                wasWindowLandscape = true,
                nowWindowLandscape = false,
                fullscreen = true,
                isManualFS = true,
                effectiveAllowLandscape = false,
                landscapeAutoFullscreen = false,
                allowAutoLandscape = true,
                inPipMode = false,
                orientationEnabled = true,
            ),
        )
    }

    @Test
    fun portraitFullscreenSwitchKeepsAllVideosInPortraitWhenWindowIsPortrait() {
        assertTrue(
            resolvePortraitStage(
                videoAspect = 16f / 9f,
                inLandscapeFullscreen = false,
                portraitFullscreenOnly = true,
                windowLandscape = false,
            ),
        )
        assertTrue(
            resolvePortraitStage(
                videoAspect = 21f / 9f,
                inLandscapeFullscreen = true,
                portraitFullscreenOnly = true,
                windowLandscape = false,
            ),
        )
        assertFalse(
            resolvePortraitStage(
                videoAspect = 16f / 9f,
                inLandscapeFullscreen = true,
                portraitFullscreenOnly = true,
                windowLandscape = true,
            ),
        )
    }

    @Test
    fun portraitFullscreenOffAdaptsByVideoAspectRatio() {
        assertFalse(
            resolvePortraitStage(
                videoAspect = 16f / 9f,
                inLandscapeFullscreen = true,
                portraitFullscreenOnly = false,
                windowLandscape = false,
            ),
        )
        assertTrue(
            resolvePortraitStage(
                videoAspect = 9f / 16f,
                inLandscapeFullscreen = false,
                portraitFullscreenOnly = false,
                windowLandscape = false,
            ),
        )
    }

    @Test
    fun resizeModeLabelsAndSurfaceFitUnlockMatchExpectations() {
        assertEquals(listOf("自动", "裁剪", "拉伸"), VideoResizeMode.entries.map { it.label })
        assertTrue(shouldUseFitVideoSurfaceAspect(VideoResizeMode.FIT))
        assertFalse(shouldUseFitVideoSurfaceAspect(VideoResizeMode.ZOOM))
        assertFalse(shouldUseFitVideoSurfaceAspect(VideoResizeMode.FILL))
    }
}
