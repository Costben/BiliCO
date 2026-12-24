package erl.bilico.data

import erl.bilico.data.model.Dash
import erl.bilico.data.model.DashTrack
import erl.bilico.data.model.FormatItem
import erl.bilico.data.model.PlayUrlData
import erl.bilico.data.model.QualityOption
import erl.bilico.data.model.isHdr
import erl.bilico.data.repository.toPlaybackSource
import erl.bilico.data.settings.DefaultQuality
import erl.bilico.feature.download.mergeQualityOptions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DefaultQualityAndPlaybackTest {

    private fun track(id: Int, codecs: String = "hev1.1.6.L150.90"): DashTrack = DashTrack(
        id = id,
        baseUrl = "https://example.com/$id-$codecs.m4s",
        codecs = codecs,
        width = 3840,
        height = 2160,
    )

    private fun format(quality: Int, label: String, needVip: Boolean = false): FormatItem = FormatItem(
        quality = quality,
        newDescription = label,
        needVip = needVip,
    )

    @Test
    fun defaultQualityEntriesContainHdrAndDolbyInDescendingOrder() {
        assertEquals(
            listOf(129, 126, 125, 120, 116, 80, 64, 32, 16),
            DefaultQuality.entries.map { it.id },
        )
        assertTrue(DefaultQuality.HDR_VIVID.needVip)
        assertTrue(DefaultQuality.DOLBY_VISION.needVip)
        assertTrue(DefaultQuality.HDR.needVip)
        assertTrue(DefaultQuality.P2160.needVip)
        assertTrue(DefaultQuality.P1080_60.needVip)
        assertFalse(DefaultQuality.P1080.needVip)
        assertFalse(DefaultQuality.P720.needVip)
        assertFalse(DefaultQuality.P480.needVip)
        assertFalse(DefaultQuality.P360.needVip)
    }

    @Test
    fun fromIdResolvesNewQualitiesAndFallsBackTo1080P() {
        assertEquals(DefaultQuality.HDR_VIVID, DefaultQuality.fromId(129))
        assertEquals(DefaultQuality.DOLBY_VISION, DefaultQuality.fromId(126))
        assertEquals(DefaultQuality.HDR, DefaultQuality.fromId(125))
        assertEquals(DefaultQuality.P2160, DefaultQuality.fromId(120))
        assertEquals(DefaultQuality.P1080_60, DefaultQuality.fromId(116))
        assertEquals(DefaultQuality.P1080, DefaultQuality.fromId(80))
        assertEquals(DefaultQuality.P1080, DefaultQuality.fromId(0))
        assertEquals(DefaultQuality.P1080, DefaultQuality.fromId(-1))
        assertEquals(DefaultQuality.P1080, DefaultQuality.fromId(127))
        assertEquals(DefaultQuality.P1080, DefaultQuality.fromId(999))
    }

    @Test
    fun selectsExactHdrQualitiesWhenTracksExist() {
        val data = PlayUrlData(
            timelength = 60_000L,
            supportFormats = listOf(
                format(129, "HDR Vivid", needVip = true),
                format(126, "杜比视界", needVip = true),
                format(125, "HDR 真彩", needVip = true),
                format(120, "4K 超清", needVip = true),
                format(80, "1080P 高清"),
            ),
            dash = Dash(
                video = listOf(
                    track(129, "hev1.2.4.L153.B0"),
                    track(126, "dvh1.05.06"),
                    track(125, "hev1.2.4.L153.B0"),
                    track(120, "avc1.640033"),
                    track(80, "avc1.640028"),
                ),
            ),
        )

        val vivid = data.toPlaybackSource(129, vipAccount = true, supportsDolbyVision = true)
        assertEquals(129, vivid.quality)
        assertTrue(vivid.isHdr)

        val dv = data.toPlaybackSource(126, vipAccount = true, supportsDolbyVision = true)
        assertEquals(126, dv.quality)
        assertTrue(dv.isHdr)

        val hdr = data.toPlaybackSource(125, vipAccount = true, supportsDolbyVision = true)
        assertEquals(125, hdr.quality)
        assertTrue(hdr.isHdr)
    }

    @Test
    fun downgradesHdrVividRespectingDolbyVisionCapability() {
        val data = PlayUrlData(
            dash = Dash(
                video = listOf(
                    track(126, "dvhe.05.06"),
                    track(125, "hev1.2.4.L153.B0"),
                    track(120, "avc1.640033"),
                ),
            ),
        )

        val withDv = data.toPlaybackSource(129, supportsDolbyVision = true)
        assertEquals(126, withDv.quality)
        assertTrue(withDv.isHdr)

        val withoutDv = data.toPlaybackSource(129, supportsDolbyVision = false)
        assertEquals(125, withoutDv.quality)
        assertTrue(withoutDv.isHdr)
    }

    @Test
    fun filtersDolbyVisionProfile5OnlyWhenUnsupported() {
        val profile5Data = PlayUrlData(
            dash = Dash(
                video = listOf(
                    track(126, "dvh1.05.06"),
                    track(120, "avc1.640033"),
                ),
            ),
        )
        val fallback = profile5Data.toPlaybackSource(126, supportsDolbyVision = false)
        assertEquals(120, fallback.quality)
        assertFalse(fallback.isHdr)

        val profile8Data = PlayUrlData(
            dash = Dash(
                video = listOf(
                    track(126, "dvh1.08.06"),
                    track(120, "avc1.640033"),
                ),
            ),
        )
        val hdr10Fallback = profile8Data.toPlaybackSource(126, supportsDolbyVision = false)
        assertEquals(126, hdr10Fallback.quality)
        assertTrue(hdr10Fallback.isHdr)

        val onlyProfile5 = PlayUrlData(dash = Dash(video = listOf(track(126, "dvh1.05.06"))))
        val lastResort = onlyProfile5.toPlaybackSource(126, supportsDolbyVision = false)
        assertEquals(126, lastResort.quality)
    }

    @Test
    fun hdrTargetDoesNotJumpUpToDolbyVisionAndHandlesNonVipDowngrade() {
        val dvAnd4k = PlayUrlData(
            dash = Dash(
                video = listOf(
                    track(126, "dvh1.08.06"),
                    track(120, "avc1.640033"),
                    track(80, "avc1.640028"),
                ),
            ),
        )
        assertEquals(120, dvAnd4k.toPlaybackSource(125, supportsDolbyVision = true).quality)

        val nonVipData = PlayUrlData(
            supportFormats = listOf(
                format(129, "HDR Vivid", needVip = true),
                format(126, "杜比视界", needVip = true),
                format(125, "HDR 真彩", needVip = true),
                format(80, "1080P 高清"),
                format(64, "720P 高清"),
            ),
            dash = Dash(
                video = listOf(
                    track(80, "avc1.640028"),
                    track(64, "avc1.64001f"),
                ),
            ),
        )
        val nonVipSource = nonVipData.toPlaybackSource(129, vipAccount = false, supportsDolbyVision = true)
        assertEquals(80, nonVipSource.quality)
        assertFalse(nonVipSource.isHdr)
        assertEquals(listOf(80, 64), nonVipSource.qualities.map { it.quality })

        val vipMissingTracks = nonVipData.toPlaybackSource(129, vipAccount = true, supportsDolbyVision = true)
        assertEquals(80, vipMissingTracks.quality)
        assertEquals(listOf(129, 126, 125, 80, 64), vipMissingTracks.qualities.map { it.quality })
    }

    @Test
    fun downgradesToHighestAvailableBelowTarget() {
        val lowRes = PlayUrlData(
            dash = Dash(
                video = listOf(
                    track(64, "avc1.64001f"),
                    track(32, "avc1.64001e"),
                ),
            ),
        )
        val source = lowRes.toPlaybackSource(125, supportsDolbyVision = false)
        assertEquals(64, source.quality)
        assertFalse(source.isHdr)
    }

    @Test
    fun mergeQualityOptionsIncludesDefaultsAndKeepsServerLabels() {
        val defaultsOnly = mergeQualityOptions(emptyList())
        assertEquals(
            listOf(129, 126, 125, 120, 116, 80, 64, 32, 16),
            defaultsOnly.map { it.quality },
        )

        val merged = mergeQualityOptions(
            listOf(
                QualityOption(127, "8K 超高清", needVip = true),
                QualityOption(125, "HDR 真彩色", needVip = true),
            ),
        )
        assertEquals(
            listOf(129, 127, 126, 125, 120, 116, 80, 64, 32, 16),
            merged.map { it.quality },
        )
        assertEquals("HDR 真彩色", merged.first { it.quality == 125 }.label)
    }
}
