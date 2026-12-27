package org.dpdns.kaledhagag1.cinema

import androidx.media3.common.MimeTypes
import org.dpdns.kaledhagag1.cinema.player.AvSyncMonitor
import org.dpdns.kaledhagag1.cinema.player.ChunkedRangeDataSource
import org.dpdns.kaledhagag1.cinema.player.CinemaExoPlayerFactory
import org.dpdns.kaledhagag1.cinema.player.DecoderMode
import org.dpdns.kaledhagag1.cinema.player.SessionDecoderOverride
import org.dpdns.kaledhagag1.cinema.player.StreamTimestampSanitizer
import org.dpdns.kaledhagag1.cinema.player.SyncAction
import org.dpdns.kaledhagag1.cinema.player.SyncOffsetVideoRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@androidx.media3.common.util.UnstableApi
class PlaybackEngineTest {

  @Test
  fun decoderMode_migratesLegacySwPrefCleanlyToFfmpeg() {
    assertEquals(DecoderMode.AUTO, DecoderMode.fromCode(null))
    assertEquals(DecoderMode.AUTO, DecoderMode.fromCode("auto"))
    assertEquals(DecoderMode.FFMPEG, DecoderMode.fromCode("ffmpeg"))
    assertEquals(DecoderMode.FFMPEG, DecoderMode.fromCode("sw"))
    assertEquals(DecoderMode.HARDWARE, DecoderMode.fromCode("hw"))
  }

  @Test
  fun codecHelpers_detectHighLevel50PlusAndFfmpegDecoders() {
    assertTrue(AvSyncMonitor.isHighLevel50PlusAvc("avc1.640032")) // High@L5.0 (0x32 = 50)
    assertTrue(AvSyncMonitor.isHighLevel50PlusAvc("avc1.640033")) // High@L5.1 (0x33 = 51) — e.g. الآنسة قدر
    assertTrue(AvSyncMonitor.isHighLevel50PlusAvc("avc1.640034")) // High@L5.2 (0x34 = 52)
    assertFalse(AvSyncMonitor.isHighLevel50PlusAvc("avc1.64001f")) // High@L3.1 (0x1f = 31)
    assertFalse(AvSyncMonitor.isHighLevel50PlusAvc("avc1.64002a")) // High@L4.2 (0x2a = 42)
    assertFalse(AvSyncMonitor.isHighLevel50PlusAvc(null))

    assertTrue(AvSyncMonitor.isFfmpegCodecName("ffmpeg7.1-h264"))
    assertTrue(AvSyncMonitor.isSoftwareCodecName("ffmpeg7.1-h264"))
    assertTrue(AvSyncMonitor.isSoftwareCodecName("c2.android.avc.decoder"))
    assertFalse(AvSyncMonitor.isFfmpegCodecName("c2.android.avc.decoder"))
    assertFalse(AvSyncMonitor.isSoftwareCodecName("c2.qti.avc.decoder"))
    assertFalse(AvSyncMonitor.isSoftwareCodecName("c2.mtk.avc.decoder"))
  }

  @Test
  fun ffmpegRouting_routesAlAnisaQadrAndDramaH264ToFfmpegAndRespectsOverrides() {
    // "الآنسة قدر": 1080x1920, 25fps, H.264 High@L5.1 (avc1.640033, 16-ref DPB) -> MUST route to FFmpeg in AUTO!
    assertTrue(
      CinemaExoPlayerFactory.shouldUseFfmpegForVideo(
        mimeType = MimeTypes.VIDEO_H264,
        codecs = "avc1.640033",
        width = 1080,
        height = 1920,
        frameRate = 25f,
        mode = DecoderMode.AUTO,
        override = SessionDecoderOverride.NONE,
        preferFfmpegInSession = false,
      ),
    )

    // Standard 720p H.264 25fps series -> routes to FFmpeg NEON in AUTO for guaranteed lip-sync.
    assertTrue(
      CinemaExoPlayerFactory.shouldUseFfmpegForVideo(
        mimeType = MimeTypes.VIDEO_H264,
        codecs = "avc1.64001f",
        width = 720,
        height = 1280,
        frameRate = 25f,
        mode = DecoderMode.AUTO,
        override = SessionDecoderOverride.NONE,
        preferFfmpegInSession = false,
      ),
    )

    // 4K HEVC stays on hardware in AUTO mode.
    assertFalse(
      CinemaExoPlayerFactory.shouldUseFfmpegForVideo(
        mimeType = MimeTypes.VIDEO_H265,
        codecs = "hvc1.1.6.L150.90",
        width = 3840,
        height = 2160,
        frameRate = 60f,
        mode = DecoderMode.AUTO,
        override = SessionDecoderOverride.NONE,
        preferFfmpegInSession = false,
      ),
    )

    // FORCE_HARDWARE override cleanly disables FFmpeg (prevents any AUTO reload loop).
    assertFalse(
      CinemaExoPlayerFactory.shouldUseFfmpegForVideo(
        mimeType = MimeTypes.VIDEO_H264,
        codecs = "avc1.640033",
        width = 1080,
        height = 1920,
        frameRate = 25f,
        mode = DecoderMode.AUTO,
        override = SessionDecoderOverride.FORCE_HARDWARE,
        preferFfmpegInSession = false,
      ),
    )

    // Explicit HARDWARE / FFMPEG modes are always honored.
    assertFalse(
      CinemaExoPlayerFactory.shouldUseFfmpegForVideo(
        mimeType = MimeTypes.VIDEO_H264,
        codecs = "avc1.640033",
        width = 1080,
        height = 1920,
        frameRate = 25f,
        mode = DecoderMode.HARDWARE,
      ),
    )
    assertTrue(
      CinemaExoPlayerFactory.shouldUseFfmpegForVideo(
        mimeType = MimeTypes.VIDEO_H265,
        codecs = "hvc1.1.6.L150.90",
        width = 3840,
        height = 2160,
        frameRate = 60f,
        mode = DecoderMode.FFMPEG,
      ),
    )
  }

  @Test
  fun streamTimestampSanitizer_repairsCollapsedAacAndCorruptedVideoSttsSpikes() {
    var fixCount = 0
    val san = StreamTimestampSanitizer { fixCount++ }
    san.onAudioFormat(48_000) // nominal AAC frame = 21,333 us

    // Healthy first two AAC frames
    assertEquals(128_000L, san.sanitizeAudioSampleUs(128_000L))
    assertEquals(149_333L, san.sanitizeAudioSampleUs(149_333L))

    // Corrupted +21us tick (observed in concatenated Drive MP4s) -> repaired to +21,333us!
    val fixed1 = san.sanitizeAudioSampleUs(149_354L)
    assertEquals(149_333L + 21_333L, fixed1)
    val fixed2 = san.sanitizeAudioSampleUs(149_375L)
    assertEquals(fixed1 + 21_333L, fixed2)
    assertEquals(2, fixCount)

    // Healthy video frames stay untouched
    assertEquals(120_000L, san.sanitizeVideoSampleUs(120_000L))
    assertEquals(160_000L, san.sanitizeVideoSampleUs(160_000L))

    // Corrupted +1,300s single-frame video stts jump -> re-anchored cleanly onto latest audio!
    val repairedVideo = san.sanitizeVideoSampleUs(1_300_160_000L)
    assertEquals(fixed2 + 40_000L, repairedVideo)
    assertEquals(3, fixCount)

    // Reset on seek clears accumulated shift
    san.resetOnSeek()
    assertEquals(60_000_000L, san.sanitizeAudioSampleUs(60_000_000L))
    assertEquals(60_000_000L, san.sanitizeVideoSampleUs(60_000_000L))
  }

  @Test
  fun avSyncMonitor_ignoresHealthyPlaybackAndGracePeriod() {
    val mon = AvSyncMonitor()
    mon.resetForNewMedia(nowElapsedMs = 1_000L)

    // Still inside 2.2s grace window
    mon.injectTelemetryForTest(videoPtsMs = 2_000L, frameElapsedMs = 2_500L, frames = 40, decoderName = "ffmpeg7.1-h264")
    assertEquals(
      SyncAction.NONE,
      mon.evaluate(audioPosMs = 3_000L, isPlaying = true, isReady = true, decoderMode = DecoderMode.AUTO, alreadySwitchedThisMedia = false, nowElapsedMs = 2_500L).action,
    )

    // Healthy aligned playback
    mon.injectTelemetryForTest(videoPtsMs = 5_010L, frameElapsedMs = 6_000L, frames = 120, decoderName = "ffmpeg7.1-h264")
    assertEquals(
      SyncAction.NONE,
      mon.evaluate(audioPosMs = 5_000L, isPlaying = true, isReady = true, decoderMode = DecoderMode.AUTO, alreadySwitchedThisMedia = false, nowElapsedMs = 6_000L).action,
    )
  }

  @Test
  fun avSyncMonitor_autoPhaseLocksPersistentLagAndDecaysOvershootSmoothly() {
    val mon = AvSyncMonitor()
    mon.resetForNewMedia(nowElapsedMs = 0L)

    // Persistent 200ms video lag across 3 ticks -> smooth ADJUST_AUTO_LEAD (+100ms, ZERO seek!)
    mon.injectTelemetryForTest(videoPtsMs = 9_800L, frameElapsedMs = 10_000L, frames = 200, decoderName = "ffmpeg7.1-h264")
    assertEquals(SyncAction.NONE, mon.evaluate(audioPosMs = 10_000L, isPlaying = true, isReady = true, decoderMode = DecoderMode.AUTO, alreadySwitchedThisMedia = false, nowElapsedMs = 10_000L).action)
    mon.injectTelemetryForTest(videoPtsMs = 10_100L, frameElapsedMs = 10_300L, frames = 208, decoderName = "ffmpeg7.1-h264")
    assertEquals(SyncAction.NONE, mon.evaluate(audioPosMs = 10_300L, isPlaying = true, isReady = true, decoderMode = DecoderMode.AUTO, alreadySwitchedThisMedia = false, nowElapsedMs = 10_300L).action)
    mon.injectTelemetryForTest(videoPtsMs = 10_400L, frameElapsedMs = 10_600L, frames = 216, decoderName = "ffmpeg7.1-h264")
    val adj = mon.evaluate(audioPosMs = 10_600L, isPlaying = true, isReady = true, decoderMode = DecoderMode.AUTO, alreadySwitchedThisMedia = false, nowElapsedMs = 10_600L)
    assertEquals(SyncAction.ADJUST_AUTO_LEAD, adj.action)
    assertEquals(100L, adj.autoLeadDeltaMs)

    // If autoLeadMs overshoots and video becomes 100ms ahead, decays gently back down
    mon.injectTelemetryForTest(videoPtsMs = 15_200L, frameElapsedMs = 15_000L, frames = 320, decoderName = "ffmpeg7.1-h264")
    assertEquals(SyncAction.NONE, mon.evaluate(audioPosMs = 15_000L, isPlaying = true, isReady = true, decoderMode = DecoderMode.AUTO, alreadySwitchedThisMedia = false, currentAutoLeadMs = 100L, nowElapsedMs = 15_000L).action)
    mon.injectTelemetryForTest(videoPtsMs = 15_500L, frameElapsedMs = 15_300L, frames = 328, decoderName = "ffmpeg7.1-h264")
    assertEquals(SyncAction.NONE, mon.evaluate(audioPosMs = 15_300L, isPlaying = true, isReady = true, decoderMode = DecoderMode.AUTO, alreadySwitchedThisMedia = false, currentAutoLeadMs = 100L, nowElapsedMs = 15_300L).action)
    mon.injectTelemetryForTest(videoPtsMs = 15_800L, frameElapsedMs = 15_600L, frames = 336, decoderName = "ffmpeg7.1-h264")
    val decay = mon.evaluate(audioPosMs = 15_600L, isPlaying = true, isReady = true, decoderMode = DecoderMode.AUTO, alreadySwitchedThisMedia = false, currentAutoLeadMs = 100L, nowElapsedMs = 15_600L)
    assertEquals(SyncAction.ADJUST_AUTO_LEAD, decay.action)
    assertTrue(decay.autoLeadDeltaMs < 0L)
  }

  @Test
  fun avSyncMonitor_escalatesHardwareDriftToFfmpegAndNeverDowngradesHighL51() {
    val mon = AvSyncMonitor()
    mon.resetForNewMedia(nowElapsedMs = 0L)

    // Strike 1 severe drift (+800ms) on HW -> MICRO_RESYNC
    mon.injectTelemetryForTest(videoPtsMs = 9_200L, frameElapsedMs = 10_000L, frames = 200, decoderName = "c2.mtk.avc.decoder", codecs = "avc1.64001f")
    assertEquals(
      SyncAction.MICRO_RESYNC,
      mon.evaluate(audioPosMs = 10_000L, isPlaying = true, isReady = true, decoderMode = DecoderMode.AUTO, alreadySwitchedThisMedia = false, nowElapsedMs = 10_000L).action,
    )

    // Strike 2 within 50s on HW -> SWITCH_TO_FFMPEG
    mon.injectTelemetryForTest(videoPtsMs = 15_200L, frameElapsedMs = 16_000L, frames = 300, decoderName = "c2.mtk.avc.decoder", codecs = "avc1.64001f")
    assertEquals(
      SyncAction.SWITCH_TO_FFMPEG,
      mon.evaluate(audioPosMs = 16_000L, isPlaying = true, isReady = true, decoderMode = DecoderMode.AUTO, alreadySwitchedThisMedia = false, nowElapsedMs = 16_000L).action,
    )

    // On High@L5.1 (الآنسة قدر), FFmpeg must NOT be downgraded to broken HW even on frame drop spikes!
    mon.resetForNewMedia(nowElapsedMs = 20_000L)
    mon.injectTelemetryForTest(videoPtsMs = 25_450L, frameElapsedMs = 26_000L, frames = 100, decoderName = "ffmpeg7.1-h264", codecs = "avc1.640033", dropped = 40, dropElapsedMs = 25_800L)
    assertEquals(
      SyncAction.NONE,
      mon.evaluate(audioPosMs = 25_500L, isPlaying = true, isReady = true, decoderMode = DecoderMode.AUTO, alreadySwitchedThisMedia = false, nowElapsedMs = 26_000L).action,
    )

    // On normal L3.1 on a very weak CPU where FFmpeg drops >= 35 frames in 4s -> SWITCH_TO_HARDWARE
    mon.resetForNewMedia(nowElapsedMs = 30_000L)
    mon.injectTelemetryForTest(videoPtsMs = 35_450L, frameElapsedMs = 36_000L, frames = 100, decoderName = "ffmpeg7.1-h264", codecs = "avc1.64001f", dropped = 38, dropElapsedMs = 35_800L)
    assertEquals(
      SyncAction.SWITCH_TO_HARDWARE,
      mon.evaluate(audioPosMs = 35_500L, isPlaying = true, isReady = true, decoderMode = DecoderMode.AUTO, alreadySwitchedThisMedia = false, nowElapsedMs = 36_000L).action,
    )
  }

  @Test
  fun avSyncMonitor_detectsFrozenPictureWhileAudioAdvances() {
    val mon = AvSyncMonitor()
    mon.resetForNewMedia(nowElapsedMs = 0L)

    mon.injectTelemetryForTest(videoPtsMs = 10_000L, frameElapsedMs = 10_000L, frames = 250, decoderName = "c2.qti.avc.decoder", codecs = "avc1.64001f")
    assertEquals(
      SyncAction.NONE,
      mon.evaluate(audioPosMs = 10_000L, isPlaying = true, isReady = true, decoderMode = DecoderMode.AUTO, alreadySwitchedThisMedia = false, nowElapsedMs = 10_000L).action,
    )

    assertEquals(
      SyncAction.MICRO_RESYNC,
      mon.evaluate(audioPosMs = 11_400L, isPlaying = true, isReady = true, decoderMode = DecoderMode.AUTO, alreadySwitchedThisMedia = false, nowElapsedMs = 11_400L).action,
    )
  }

  @Test
  fun chunkedDataSource_headerLookupIsCaseInsensitive() {
    val headers = mapOf("content-range" to listOf("bytes 0-25165823/1692103619"))
    assertEquals("bytes 0-25165823/1692103619", ChunkedRangeDataSource.findHeaderIgnoreCase(headers, "Content-Range"))
  }

  @Test
  fun chunkedDataSource_detectsHttp429DriveQuotaAndFailsFast() {
    assertTrue(ChunkedRangeDataSource.isDriveQuotaResponse(429, emptyMap()))
    assertTrue(ChunkedRangeDataSource.isDriveQuotaResponse(502, mapOf("x-drive-error" to listOf("quota_exceeded"))))
    assertFalse(ChunkedRangeDataSource.isDriveQuotaResponse(503, emptyMap()))

    assertTrue(ChunkedRangeDataSource.isNonRetryableResponseCode(429))
    assertTrue(ChunkedRangeDataSource.isNonRetryableResponseCode(404))
    assertTrue(ChunkedRangeDataSource.isNonRetryableResponseCode(403))
    assertFalse(ChunkedRangeDataSource.isNonRetryableResponseCode(503))
    assertFalse(ChunkedRangeDataSource.isNonRetryableResponseCode(500))
  }

  @Test
  fun syncOffsetVideoRenderer_computesClampedAdjustedPositionsAndLabels() {
    assertEquals(11_500_000L, SyncOffsetVideoRenderer.computeAdjustedVideoPositionUs(10_000_000L, 1_500_000L))
    assertEquals(8_500_000L, SyncOffsetVideoRenderer.computeAdjustedVideoPositionUs(10_000_000L, -1_500_000L))
    assertEquals(0L, SyncOffsetVideoRenderer.computeAdjustedVideoPositionUs(500_000L, -2_000_000L))
    assertEquals(10_000L, SyncOffsetVideoRenderer.clampOffsetMs(25_000L))
    assertEquals(-10_000L, SyncOffsetVideoRenderer.clampOffsetMs(-25_000L))
    assertEquals("0.0 ث", SyncOffsetVideoRenderer.formatOffsetArabic(0L))
    assertEquals("+1.5 ث", SyncOffsetVideoRenderer.formatOffsetArabic(1_500L))
    assertEquals("-0.5 ث", SyncOffsetVideoRenderer.formatOffsetArabic(-500L))
  }

  @Test
  fun avSyncMonitor_respectsCombinedUserAndAutoLeadOffsets() {
    val mon = AvSyncMonitor()
    mon.resetForNewMedia(nowElapsedMs = 0L)

    mon.injectTelemetryForTest(videoPtsMs = 11_700L, frameElapsedMs = 10_000L, frames = 240, decoderName = "ffmpeg7.1-h264")
    assertEquals(
      SyncAction.NONE,
      mon.evaluate(
        audioPosMs = 10_000L,
        isPlaying = true,
        isReady = true,
        decoderMode = DecoderMode.AUTO,
        alreadySwitchedThisMedia = true,
        userAudioDelayMs = 1_500L,
        currentAutoLeadMs = 200L,
        nowElapsedMs = 10_000L,
      ).action,
    )
  }
}
