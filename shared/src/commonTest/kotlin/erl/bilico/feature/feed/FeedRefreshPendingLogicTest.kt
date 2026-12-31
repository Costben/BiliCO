package erl.bilico.feature.feed

import erl.bilico.data.model.FeedVideo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FeedRefreshPendingLogicTest {

    private fun video(bvid: String, aid: Long = bvid.hashCode().toLong()): FeedVideo = FeedVideo(
        bvid = bvid,
        aid = aid,
        title = "Title $bvid",
        cover = "https://example.com/$bvid.jpg",
        upName = "UP $bvid",
        upMid = 100L,
        playCount = 1000L,
        durationSec = 120,
        playCountText = "1000",
        durationText = "02:00",
    )

    @Test
    fun silentRefreshWithCacheStagesFreshItemsWithoutMutatingFeed() {
        val cached = listOf(video("BV1"), video("BV2"))
        val initial = FeedUiState(
            items = cached,
            isInitialLoading = false,
            isRefreshing = false,
            refreshInsertedCount = 1,
            refreshSerial = 3,
            isEnd = true,
        )
        val fetched = listOf(video("BV2"), video("BV3"), video("BV4"), video("BV3"))

        val outcome = reduceFeedRefreshSuccess(initial, fetched, silent = true)

        assertEquals(cached, outcome.state.items)
        assertEquals(listOf("BV3", "BV4"), outcome.state.pendingFreshItems.map { it.bvid })
        assertEquals(3, outcome.state.refreshSerial)
        assertEquals(1, outcome.state.refreshInsertedCount)
        assertTrue(outcome.state.isEnd)
        assertFalse(outcome.state.isInitialLoading)
        assertFalse(outcome.state.isRefreshing)
        assertFalse(outcome.shouldPersist)
        assertTrue(outcome.videosToEnrich.isEmpty())
    }

    @Test
    fun silentRefreshWithNoFreshItemsLeavesPendingEmpty() {
        val cached = listOf(video("BV1"), video("BV2"))
        val initial = FeedUiState(
            items = cached,
            isInitialLoading = false,
            refreshSerial = 2,
        )

        val duplicateOutcome = reduceFeedRefreshSuccess(initial, listOf(video("BV1"), video("BV2")), silent = true)
        assertEquals(cached, duplicateOutcome.state.items)
        assertTrue(duplicateOutcome.state.pendingFreshItems.isEmpty())
        assertEquals(2, duplicateOutcome.state.refreshSerial)
        assertFalse(duplicateOutcome.shouldPersist)
        assertTrue(duplicateOutcome.videosToEnrich.isEmpty())

        val emptyOutcome = reduceFeedRefreshSuccess(initial, emptyList(), silent = true)
        assertEquals(cached, emptyOutcome.state.items)
        assertTrue(emptyOutcome.state.pendingFreshItems.isEmpty())
        assertEquals(2, emptyOutcome.state.refreshSerial)
        assertFalse(emptyOutcome.shouldPersist)
        assertTrue(emptyOutcome.videosToEnrich.isEmpty())
    }

    @Test
    fun applyPendingFreshPrependsDeduplicatesAndRequestsPersistAndEnrich() {
        val cached = listOf(video("BV1"), video("BV2"))
        val pending = listOf(video("BV3"), video("BV2"), video("BV4"), video("BV3"))
        val initial = FeedUiState(
            items = cached,
            pendingFreshItems = pending,
            isInitialLoading = false,
            isEnd = true,
            refreshInsertedCount = 0,
            refreshSerial = 1,
        )

        val outcome = reduceApplyPendingFresh(initial)

        assertEquals(listOf("BV3", "BV4", "BV1", "BV2"), outcome.state.items.map { it.bvid })
        assertTrue(outcome.state.pendingFreshItems.isEmpty())
        assertEquals(2, outcome.state.refreshInsertedCount)
        assertEquals(2, outcome.state.refreshSerial)
        assertFalse(outcome.state.isEnd)
        assertFalse(outcome.state.isInitialLoading)
        assertFalse(outcome.state.isRefreshing)
        assertTrue(outcome.shouldPersist)
        assertEquals(listOf("BV3", "BV4"), outcome.videosToEnrich.map { it.bvid })
    }

    @Test
    fun applyPendingFreshNoOpsWhenEmptyOrAlreadyInItems() {
        val cached = listOf(video("BV1"), video("BV2"))
        val emptyPending = FeedUiState(items = cached, isInitialLoading = false, refreshSerial = 4)
        val emptyOutcome = reduceApplyPendingFresh(emptyPending)
        assertEquals(emptyPending, emptyOutcome.state)
        assertFalse(emptyOutcome.shouldPersist)
        assertTrue(emptyOutcome.videosToEnrich.isEmpty())

        val duplicatePending = FeedUiState(
            items = cached,
            pendingFreshItems = listOf(video("BV1"), video("BV2")),
            isInitialLoading = false,
            refreshInsertedCount = 1,
            refreshSerial = 4,
        )
        val duplicateOutcome = reduceApplyPendingFresh(duplicatePending)
        assertEquals(cached, duplicateOutcome.state.items)
        assertTrue(duplicateOutcome.state.pendingFreshItems.isEmpty())
        assertEquals(4, duplicateOutcome.state.refreshSerial)
        assertEquals(1, duplicateOutcome.state.refreshInsertedCount)
        assertFalse(duplicateOutcome.shouldPersist)
        assertTrue(duplicateOutcome.videosToEnrich.isEmpty())
    }

    @Test
    fun manualRefreshAppliesImmediatelyAndClearsPendingFresh() {
        val cached = listOf(video("BV1"), video("BV2"))
        val initial = FeedUiState(
            items = cached,
            pendingFreshItems = listOf(video("BV9")),
            isInitialLoading = false,
            isRefreshing = true,
            isEnd = true,
            refreshSerial = 1,
        )
        val fetched = listOf(video("BV2"), video("BV5"), video("BV6"))

        val outcome = reduceFeedRefreshSuccess(initial, fetched, silent = false)

        assertEquals(listOf("BV5", "BV6", "BV1", "BV2"), outcome.state.items.map { it.bvid })
        assertTrue(outcome.state.pendingFreshItems.isEmpty())
        assertEquals(2, outcome.state.refreshInsertedCount)
        assertEquals(2, outcome.state.refreshSerial)
        assertFalse(outcome.state.isRefreshing)
        assertFalse(outcome.state.isEnd)
        assertTrue(outcome.shouldPersist)
        assertEquals(fetched, outcome.videosToEnrich)
    }

    @Test
    fun emptyCacheLoadsImmediatelyEvenWhenSilent() {
        val initial = FeedUiState(
            items = emptyList(),
            pendingFreshItems = listOf(video("BV9")),
            isInitialLoading = true,
            refreshSerial = 0,
        )
        val fetched = listOf(video("BV1"), video("BV2"))

        val outcome = reduceFeedRefreshSuccess(initial, fetched, silent = true)

        assertEquals(fetched, outcome.state.items)
        assertTrue(outcome.state.pendingFreshItems.isEmpty())
        assertEquals(0, outcome.state.refreshInsertedCount)
        assertEquals(1, outcome.state.refreshSerial)
        assertFalse(outcome.state.isInitialLoading)
        assertFalse(outcome.state.isRefreshing)
        assertFalse(outcome.state.isEnd)
        assertTrue(outcome.shouldPersist)
        assertEquals(fetched, outcome.videosToEnrich)
    }
}
