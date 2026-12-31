package erl.bilico.ui

import androidx.compose.ui.geometry.Rect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ExpandTransitionUnifiedTest {
    @Test
    fun computeExpandScaleAvoidsZoomingTallCardsWhileKeepingOrbAndVideoCover() {
        // Tall dynamic card: frameHeight exceeds visibleHeight -> must stay at coverX (<= 1f), never 1.5x zoom.
        assertEquals(
            0.9f,
            computeExpandScale(
                frameWidth = 900f,
                frameHeight = 3600f,
                visibleWidth = 1000f,
                visibleHeight = 2000f,
                cropDetailCard = true,
                minimizingToOrb = false,
            ),
            0.0001f,
        )
        assertEquals(
            0.9f,
            computeExpandScale(
                frameWidth = 900f,
                frameHeight = 3600f,
                visibleWidth = 1000f,
                visibleHeight = 2000f,
                cropDetailCard = false,
                minimizingToOrb = false,
            ),
            0.0001f,
        )
        // Normal video card: coverX = 0.5, coverY = 0.25 -> cover = 0.5.
        assertEquals(
            0.5f,
            computeExpandScale(
                frameWidth = 500f,
                frameHeight = 500f,
                visibleWidth = 1000f,
                visibleHeight = 2000f,
                cropDetailCard = false,
                minimizingToOrb = false,
            ),
            0.0001f,
        )
        // Orb minimize always preserves cover.
        assertEquals(
            1.5f,
            computeExpandScale(
                frameWidth = 120f,
                frameHeight = 3000f,
                visibleWidth = 1000f,
                visibleHeight = 2000f,
                cropDetailCard = false,
                minimizingToOrb = true,
            ),
            0.0001f,
        )
    }

    @Test
    fun computeDetailExpandCropSynchronizesTopAndHorizontalInsetsOnExit() {
        val enterStart = computeDetailExpandCrop(
            enabled = true,
            leftInsetPx = 36f,
            rightInsetPx = 36f,
            topInsetPx = 180f,
            p = 0f,
            exiting = false,
        )
        assertEquals(36f, enterStart.left, 0.01f)
        assertEquals(36f, enterStart.right, 0.01f)
        assertEquals(180f, enterStart.top, 0.01f)

        val exitFolded = computeDetailExpandCrop(
            enabled = true,
            leftInsetPx = 36f,
            rightInsetPx = 36f,
            topInsetPx = 180f,
            p = 0.24f,
            exiting = true,
        )
        assertEquals(36f, exitFolded.left, 0.01f)
        assertEquals(36f, exitFolded.right, 0.01f)
        assertEquals(180f, exitFolded.top, 0.01f)

        val disabled = computeDetailExpandCrop(
            enabled = false,
            leftInsetPx = 36f,
            rightInsetPx = 36f,
            topInsetPx = 180f,
            p = 0.5f,
            exiting = true,
        )
        assertEquals(0f, disabled.left, 0.01f)
        assertEquals(0f, disabled.right, 0.01f)
        assertEquals(90f, disabled.top, 0.01f)
    }

    @Test
    fun topBarBoundsAcceptsReturningCardOnlyDuringFadeAndWhenOverlappingBottomBar() {
        val bar = TopBarBounds().apply {
            reportBottomBar(top = 2000f, height = 220f)
        }
        val overlapping = Rect(24f, 300f, 1056f, 2300f)
        val clearCard = Rect(24f, 300f, 1056f, 1950f)

        assertFalse(bar.acceptsReturningCard(overlapping, ExpandReturnFadeStart + 0.01f))
        assertTrue(bar.acceptsReturningCard(overlapping, ExpandReturnFadeStart))
        assertTrue(bar.acceptsReturningCard(overlapping, -0.015f))
        assertFalse(bar.acceptsReturningCard(clearCard, 0.1f))
    }

    @Test
    fun offscreenBackdropDrawsLiveContentWhenUnfrozenDuringReturnTail() {
        assertEquals(
            OffscreenBackdropDrawMode.LiveContentOnly,
            resolveOffscreenBackdropDrawMode(captured = true, freezeKey = false, progress = 0f),
        )
        assertEquals(
            OffscreenBackdropDrawMode.LiveContentWithBlur,
            resolveOffscreenBackdropDrawMode(captured = true, freezeKey = false, progress = 0.04f),
        )
        assertEquals(
            OffscreenBackdropDrawMode.CachedSourceOnly,
            resolveOffscreenBackdropDrawMode(captured = true, freezeKey = true, progress = 0f),
        )
        assertEquals(
            OffscreenBackdropDrawMode.CachedSourceWithBlur,
            resolveOffscreenBackdropDrawMode(captured = true, freezeKey = true, progress = 0.04f),
        )
        assertEquals(
            OffscreenBackdropDrawMode.BlurOnly,
            resolveOffscreenBackdropDrawMode(captured = true, freezeKey = false, progress = 0.5f),
        )
    }
}
