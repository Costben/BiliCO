package erl.bilico.feature.space

import erl.bilico.data.repository.SpaceLastPlayedVideo
import erl.bilico.data.repository.upsertSpaceLastPlayed
import erl.bilico.data.settings.SpaceLastPlayedCapsuleStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SpaceLastPlayedLogicTest {

    @Test
    fun capsuleStyleFromCodeResolvesStyle2AndStyle3WithSafeFallback() {
        assertEquals(SpaceLastPlayedCapsuleStyle.FLUID_CAPSULE, SpaceLastPlayedCapsuleStyle.fromCode(0))
        assertEquals(SpaceLastPlayedCapsuleStyle.CIRCULAR_FAB, SpaceLastPlayedCapsuleStyle.fromCode(1))
        assertEquals(SpaceLastPlayedCapsuleStyle.FLUID_CAPSULE, SpaceLastPlayedCapsuleStyle.fromCode(99))
    }

    @Test
    fun upsertSpaceLastPlayedDeduplicatesOrdersAndCapsLru() {
        val initial = listOf(
            SpaceLastPlayedVideo(mid = 1L, bvid = "BV1", title = "A", progressSec = 10, playedAtMs = 100L),
            SpaceLastPlayedVideo(mid = 2L, bvid = "BV2", title = "B", progressSec = 20, playedAtMs = 200L),
        )
        val updated = upsertSpaceLastPlayed(
            records = initial,
            entry = SpaceLastPlayedVideo(mid = 1L, bvid = "BV1_NEW", title = "A2", progressSec = 42, playedAtMs = 300L),
            maxEntries = 2,
        )
        assertEquals(listOf(1L, 2L), updated.map { it.mid })
        assertEquals("BV1_NEW", updated.first().bvid)
        assertEquals(42, updated.first().progressSec)

        val capped = upsertSpaceLastPlayed(
            records = updated,
            entry = SpaceLastPlayedVideo(mid = 3L, bvid = "BV3", title = "C", progressSec = 5, playedAtMs = 400L),
            maxEntries = 2,
        )
        assertEquals(listOf(3L, 1L), capped.map { it.mid })

        val ignored = upsertSpaceLastPlayed(
            records = capped,
            entry = SpaceLastPlayedVideo(mid = 0L, bvid = "BV_BAD", playedAtMs = 500L),
            maxEntries = 2,
        )
        assertEquals(capped, ignored)
    }

    @Test
    fun capsuleVisibilityAutoHidesWhenDisabledOrTargetOnScreen() {
        assertFalse(
            shouldShowSpaceLastPlayedCapsule(
                enabled = false,
                selectedTab = SpaceTab.VIDEOS,
                searchKeyword = "",
                hasLastPlayed = true,
                dismissed = false,
                isInitialVideosLoading = false,
                isLocating = false,
                targetVideoIndex = -1,
                visibleItemIndices = setOf(0, 1, 2, 3),
            ),
        )
        assertTrue(
            shouldShowSpaceLastPlayedCapsule(
                enabled = true,
                selectedTab = SpaceTab.VIDEOS,
                searchKeyword = "",
                hasLastPlayed = true,
                dismissed = false,
                isInitialVideosLoading = false,
                isLocating = false,
                targetVideoIndex = -1,
                visibleItemIndices = setOf(0, 1, 2, 3),
            ),
        )
        // Video index 7 corresponds to list item index 8 (header spacer at 0).
        assertTrue(
            shouldShowSpaceLastPlayedCapsule(
                enabled = true,
                selectedTab = SpaceTab.VIDEOS,
                searchKeyword = "",
                hasLastPlayed = true,
                dismissed = false,
                isInitialVideosLoading = false,
                isLocating = false,
                targetVideoIndex = 7,
                visibleItemIndices = setOf(0, 1, 2, 3),
            ),
        )
        assertFalse(
            shouldShowSpaceLastPlayedCapsule(
                enabled = true,
                selectedTab = SpaceTab.VIDEOS,
                searchKeyword = "",
                hasLastPlayed = true,
                dismissed = false,
                isInitialVideosLoading = false,
                isLocating = false,
                targetVideoIndex = 7,
                visibleItemIndices = setOf(6, 7, 8, 9),
            ),
        )
    }

    @Test
    fun capsuleHidesOnOtherTabsSearchDismissOrInitialLoading() {
        assertFalse(
            shouldShowSpaceLastPlayedCapsule(
                enabled = true,
                selectedTab = SpaceTab.DYNAMICS,
                searchKeyword = "",
                hasLastPlayed = true,
                dismissed = false,
                isInitialVideosLoading = false,
                isLocating = false,
                targetVideoIndex = -1,
                visibleItemIndices = emptySet(),
            ),
        )
        assertFalse(
            shouldShowSpaceLastPlayedCapsule(
                enabled = true,
                selectedTab = SpaceTab.VIDEOS,
                searchKeyword = "4K",
                hasLastPlayed = true,
                dismissed = false,
                isInitialVideosLoading = false,
                isLocating = false,
                targetVideoIndex = -1,
                visibleItemIndices = emptySet(),
            ),
        )
        assertFalse(
            shouldShowSpaceLastPlayedCapsule(
                enabled = true,
                selectedTab = SpaceTab.VIDEOS,
                searchKeyword = "",
                hasLastPlayed = true,
                dismissed = true,
                isInitialVideosLoading = false,
                isLocating = false,
                targetVideoIndex = -1,
                visibleItemIndices = emptySet(),
            ),
        )
        assertFalse(
            shouldShowSpaceLastPlayedCapsule(
                enabled = true,
                selectedTab = SpaceTab.VIDEOS,
                searchKeyword = "",
                hasLastPlayed = true,
                dismissed = false,
                isInitialVideosLoading = true,
                isLocating = false,
                targetVideoIndex = -1,
                visibleItemIndices = emptySet(),
            ),
        )
    }
}
