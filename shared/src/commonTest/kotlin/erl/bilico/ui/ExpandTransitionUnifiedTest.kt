package erl.bilico.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Density
import kotlin.math.abs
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
                tallOriginCard = true,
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
                tallOriginCard = true,
            ),
            0.0001f,
        )
        // Normal card whose coverY crosses 1.0 slightly due to status bar inset must stay continuous at 1f, never jump to coverX.
        assertEquals(
            1f,
            computeExpandScale(
                frameWidth = 1500f,
                frameHeight = 1660f,
                visibleWidth = 2388f,
                visibleHeight = 1644f,
                cropDetailCard = false,
                minimizingToOrb = false,
                tallOriginCard = false,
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
    fun landscapeTallerCardExitShrinksHeightLinearlyAndScalesContinuouslyWithoutCliff() {
        val density = Density(2f)
        val stageW = 2388f
        val stageH = 1668f
        val statusBarTop = 52f
        val bounds = Rect(44f, 446f, 44f + 554f, 446f + 676f)

        var prevHeight = stageH + 1f
        var prevScale = 1.01f
        val steps = 200
        for (i in 0..steps) {
            val p = 1f - i.toFloat() / steps
            val frame = with(density) {
                computeExpandFrame(
                    bounds = bounds,
                    stageWidth = stageW,
                    stageHeight = stageH,
                    dragOffset = Offset.Zero,
                    p = p,
                    exiting = true,
                    minimizingToOrb = false,
                )
            }
            val crop = computeDetailExpandCrop(
                enabled = false,
                leftInsetPx = 0f,
                rightInsetPx = 0f,
                topInsetPx = statusBarTop,
                p = p,
                exiting = true,
            )
            val scale = computeExpandScale(
                frameWidth = frame.width,
                frameHeight = frame.height,
                visibleWidth = stageW,
                visibleHeight = (stageH - crop.top).coerceAtLeast(1f),
                cropDetailCard = false,
                minimizingToOrb = false,
                tallOriginCard = bounds.height > stageH,
            )
            assertEquals(
                bounds.height + (stageH - bounds.height) * p,
                frame.height,
                0.01f,
                "height should linearly converge at p=$p",
            )
            assertTrue(frame.height <= prevHeight + 0.001f, "height must decrease monotonically at p=$p")
            assertTrue(scale <= prevScale + 0.001f, "scale must decrease monotonically at p=$p")
            if (i > 0) {
                assertTrue(
                    abs(scale - prevScale) < 0.02f,
                    "scale must not jump discontinuously at p=$p: $prevScale -> $scale",
                )
            }
            prevHeight = frame.height
            prevScale = scale
        }
    }

    @Test
    fun portraitWiderCardExitKeepsAcceleratedHeightCollapse() {
        val density = Density(3f)
        val stageW = 1080f
        val stageH = 2340f
        val bounds = Rect(28f, 760f, 528f, 1180f) // 500x420 wide video card on portrait phone

        val midFrame = with(density) {
            computeExpandFrame(
                bounds = bounds,
                stageWidth = stageW,
                stageHeight = stageH,
                dragOffset = Offset.Zero,
                p = 0.5f,
                exiting = true,
                minimizingToOrb = false,
            )
        }
        val linearMidHeight = (bounds.height + stageH) * 0.5f
        assertTrue(
            midFrame.height < linearMidHeight - 300f,
            "portrait wide card should keep faster collapse than linear ($midFrame.height vs $linearMidHeight)",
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
