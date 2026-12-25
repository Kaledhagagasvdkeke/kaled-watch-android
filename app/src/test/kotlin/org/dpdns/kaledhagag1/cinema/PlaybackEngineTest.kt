package org.dpdns.kaledhagag1.cinema

import org.dpdns.kaledhagag1.cinema.player.AvSyncMonitor
import org.dpdns.kaledhagag1.cinema.player.ChunkedRangeDataSource
import org.dpdns.kaledhagag1.cinema.player.DecoderMode
import org.dpdns.kaledhagag1.cinema.player.SyncAction
import org.dpdns.kaledhagag1.cinema.player.SyncOffsetVideoRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@androidx.media3.common.util.UnstableApi
class PlaybackEngineTest {

  @Test
  fun codecHelpers_detectHighLevel51AndSoftwareDecoders() {
    assertTrue(AvSyncMonitor.isHighLevel51Avc("avc1.640033")) // High@L5.1 (0x33 = 51)
    assertTrue(AvSyncMonitor.isHighLevel51Avc("avc1.640034")) // High@L5.2 (0x34 = 52)
    assertFalse(AvSyncMonitor.isHighLevel51Avc("avc1.64001f")) // High@L3.1 (0x1f = 31)
    assertFalse(AvSyncMonitor.isHighLevel51Avc("avc1.64002a")) // High@L4.2 (0x2a = 42)
    assertFalse(AvSyncMonitor.isHighLevel51Avc(null))

    assertTrue(AvSyncMonitor.isSoftwareCodecName("c2.android.avc.decoder"))
    assertTrue(AvSyncMonitor.isSoftwareCodecName("OMX.google.h264.decoder"))
    assertFalse(AvSyncMonitor.isSoftwareCodecName("c2.qti.avc.decoder"))
    assertFalse(AvSyncMonitor.isSoftwareCodecName("c2.mtk.avc.decoder"))
  }

  @Test
  fun avSyncMonitor_ignoresHealthyPlaybackAndGracePeriod() {
    val mon = AvSyncMonitor()
    mon.resetForNewMedia(nowElapsedMs = 1_000L)

    // Still inside 2.6s grace window even if drift appears.
    mon.injectTelemetryForTest(videoPtsMs = 2_000L, frameElapsedMs = 2_500L, frames = 40, decoderName = "c2.mtk.avc.decoder")
    assertEquals(
      SyncAction.NONE,
      mon.evaluate(audioPosMs = 3_000L, isPlaying = true, isReady = true, decoderMode = DecoderMode.AUTO, alreadySwitchedThisMedia = false, nowElapsedMs = 2_500L),
    )

    // After grace window with healthy alignment (video slightly ahead/aligned with audio).
    mon.injectTelemetryForTest(videoPtsMs = 5_010L, frameElapsedMs = 6_000L, frames = 120, decoderName = "c2.mtk.avc.decoder")
    assertEquals(
      SyncAction.NONE,
      mon.evaluate(audioPosMs = 5_000L, isPlaying = true, isReady = true, decoderMode = DecoderMode.AUTO, alreadySwitchedThisMedia = false, nowElapsedMs = 6_000L),
    )
  }

  @Test
  fun avSyncMonitor_proactivelySwitchesHighLevel51ToSoftwareAndFallsBackIfSlow() {
    val mon = AvSyncMonitor()
    mon.resetForNewMedia(nowElapsedMs = 0L)

    // H.264 High@L5.1 (16-ref DPB) on vendor HW decoder switches immediately at start in AUTO mode.
    mon.injectTelemetryForTest(videoPtsMs = 200L, frameElapsedMs = 300L, frames = 5, decoderName = "c2.mtk.avc.decoder", codecs = "avc1.640033")
    assertEquals(
      SyncAction.SWITCH_TO_SOFTWARE,
      mon.evaluate(audioPosMs = 200L, isPlaying = true, isReady = true, decoderMode = DecoderMode.AUTO, alreadySwitchedThisMedia = false, nowElapsedMs = 300L),
    )

    // If software decoder on a very slow CPU drops >= 20 frames in 4s, falls back safely to HW.
    mon.resetForNewMedia(nowElapsedMs = 1_000L)
    mon.injectTelemetryForTest(videoPtsMs = 9_500L, frameElapsedMs = 10_000L, frames = 150, decoderName = "c2.android.avc.decoder", codecs = "avc1.640033", dropped = 24, dropElapsedMs = 9_800L)
    assertEquals(
      SyncAction.SWITCH_TO_HARDWARE,
      mon.evaluate(audioPosMs = 10_000L, isPlaying = true, isReady = true, decoderMode = DecoderMode.AUTO, alreadySwitchedThisMedia = true, nowElapsedMs = 10_000L),
    )
  }

  @Test
  fun avSyncMonitor_microResyncsThenEscalatesHardwareToSoftwareOnStandardProfile() {
    val mon = AvSyncMonitor()
    mon.resetForNewMedia(nowElapsedMs = 0L)

    // First sustained moderate drift (+350ms video lag behind audio) on High@L3.1: strike 1 -> NONE, strike 2 -> MICRO_RESYNC.
    mon.injectTelemetryForTest(videoPtsMs = 9_650L, frameElapsedMs = 10_000L, frames = 200, decoderName = "c2.mtk.avc.decoder", codecs = "avc1.64001f")
    assertEquals(
      SyncAction.NONE,
      mon.evaluate(audioPosMs = 10_000L, isPlaying = true, isReady = true, decoderMode = DecoderMode.AUTO, alreadySwitchedThisMedia = false, nowElapsedMs = 10_000L),
    )
    mon.injectTelemetryForTest(videoPtsMs = 10_000L, frameElapsedMs = 10_350L, frames = 208, decoderName = "c2.mtk.avc.decoder", codecs = "avc1.64001f")
    assertEquals(
      SyncAction.MICRO_RESYNC,
      mon.evaluate(audioPosMs = 10_360L, isPlaying = true, isReady = true, decoderMode = DecoderMode.AUTO, alreadySwitchedThisMedia = false, nowElapsedMs = 10_350L),
    )

    // Second drift within 50s on HW decoder -> automatically escalates to SOFTWARE decoder.
    mon.injectTelemetryForTest(videoPtsMs = 16_000L, frameElapsedMs = 17_000L, frames = 300, decoderName = "c2.mtk.avc.decoder", codecs = "avc1.64001f")
    assertEquals(
      SyncAction.SWITCH_TO_SOFTWARE,
      mon.evaluate(audioPosMs = 16_800L, isPlaying = true, isReady = true, decoderMode = DecoderMode.AUTO, alreadySwitchedThisMedia = false, nowElapsedMs = 17_000L),
    )
  }

  @Test
  fun avSyncMonitor_detectsFrozenPictureWhileAudioAdvances() {
    val mon = AvSyncMonitor()
    mon.resetForNewMedia(nowElapsedMs = 0L)

    // Prime previous audio pos at t=10s on standard profile.
    mon.injectTelemetryForTest(videoPtsMs = 10_000L, frameElapsedMs = 10_000L, frames = 250, decoderName = "c2.qti.avc.decoder", codecs = "avc1.64001f")
    assertEquals(
      SyncAction.NONE,
      mon.evaluate(audioPosMs = 10_000L, isPlaying = true, isReady = true, decoderMode = DecoderMode.AUTO, alreadySwitchedThisMedia = false, nowElapsedMs = 10_000L),
    )

    // 1.4s later: audio advanced to 11.4s while picture froze at 10_000L -> immediate micro-resync!
    assertEquals(
      SyncAction.MICRO_RESYNC,
      mon.evaluate(audioPosMs = 11_400L, isPlaying = true, isReady = true, decoderMode = DecoderMode.AUTO, alreadySwitchedThisMedia = false, nowElapsedMs = 11_400L),
    )
  }

  @Test
  fun chunkedDataSource_headerLookupIsCaseInsensitive() {
    val headers = mapOf("content-range" to listOf("bytes 0-25165823/1692103619"))
    assertEquals("bytes 0-25165823/1692103619", ChunkedRangeDataSource.findHeaderIgnoreCase(headers, "Content-Range"))
  }

  @Test
  fun syncOffsetVideoRenderer_computesClampedAdjustedPositionsAndLabels() {
    // Positive offset delays audio relative to video (video plays ahead by +1.5s to match early audio).
    assertEquals(11_500_000L, SyncOffsetVideoRenderer.computeAdjustedVideoPositionUs(10_000_000L, 1_500_000L))
    // Negative offset advances audio relative to video (video waits by 1.5s), clamped safely at 0.
    assertEquals(8_500_000L, SyncOffsetVideoRenderer.computeAdjustedVideoPositionUs(10_000_000L, -1_500_000L))
    assertEquals(0L, SyncOffsetVideoRenderer.computeAdjustedVideoPositionUs(500_000L, -2_000_000L))
    assertEquals(10_000L, SyncOffsetVideoRenderer.clampOffsetMs(25_000L))
    assertEquals(-10_000L, SyncOffsetVideoRenderer.clampOffsetMs(-25_000L))
    assertEquals("0.0 ث", SyncOffsetVideoRenderer.formatOffsetArabic(0L))
    assertEquals("+1.5 ث", SyncOffsetVideoRenderer.formatOffsetArabic(1_500L))
    assertEquals("-0.5 ث", SyncOffsetVideoRenderer.formatOffsetArabic(-500L))
  }

  @Test
  fun avSyncMonitor_respectsUserPerSeriesAudioOffset() {
    val mon = AvSyncMonitor()
    mon.resetForNewMedia(nowElapsedMs = 0L)

    // User delayed audio by +1500ms -> video intentionally plays at audioPos + 1500ms (11.5s while audio is 10.0s).
    mon.injectTelemetryForTest(videoPtsMs = 11_500L, frameElapsedMs = 10_000L, frames = 240, decoderName = "c2.android.avc.decoder", codecs = "avc1.640033")
    assertEquals(
      SyncAction.NONE,
      mon.evaluate(
        audioPosMs = 10_000L,
        isPlaying = true,
        isReady = true,
        decoderMode = DecoderMode.AUTO,
        alreadySwitchedThisMedia = true,
        userAudioDelayMs = 1_500L,
        nowElapsedMs = 10_000L,
      ),
    )

    // If video still lags 900ms behind the user's target offset (10.6s instead of 11.5s), micro-resync triggers!
    mon.injectTelemetryForTest(videoPtsMs = 10_600L, frameElapsedMs = 10_500L, frames = 250, decoderName = "c2.android.avc.decoder", codecs = "avc1.640033")
    assertEquals(
      SyncAction.MICRO_RESYNC,
      mon.evaluate(
        audioPosMs = 10_000L,
        isPlaying = true,
        isReady = true,
        decoderMode = DecoderMode.AUTO,
        alreadySwitchedThisMedia = true,
        userAudioDelayMs = 1_500L,
        nowElapsedMs = 10_500L,
      ),
    )
  }
}
