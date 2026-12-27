package org.dpdns.kaledhagag1.cinema.player

import android.content.Context
import android.media.MediaFormat
import android.net.Uri
import android.os.Handler
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.HttpUtil
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.ForwardingRenderer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.VideoFrameMetadataListener
import androidx.media3.exoplayer.video.VideoRendererEventListener
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegAudioRenderer
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegLibrary
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegVideoRenderer
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.ForwardingTrackOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.mp4.Mp4Extractor
import okhttp3.OkHttpClient
import org.dpdns.kaledhagag1.cinema.data.CinemaApi
import java.io.IOException
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

enum class DecoderMode(val code: String, val label: String, val shortLabel: String) {
  AUTO("auto", "تلقائي (FFmpeg)", "تلقائي"),
  FFMPEG("ffmpeg", "FFmpeg دقيق", "FFmpeg"),
  HARDWARE("hw", "هاردوير (HW)", "HW"),
  ;

  companion object {
    fun fromCode(code: String?): DecoderMode = when (code?.lowercase(Locale.US)) {
      "ffmpeg", "sw" -> FFMPEG
      "hw" -> HARDWARE
      else -> AUTO
    }
  }
}

enum class SessionDecoderOverride {
  NONE,
  FORCE_FFMPEG,
  FORCE_HARDWARE,
}

enum class SyncAction {
  NONE,
  ADJUST_AUTO_LEAD,
  MICRO_RESYNC,
  SWITCH_TO_FFMPEG,
  SWITCH_TO_HARDWARE,
}

data class SyncEvaluation(
  val action: SyncAction = SyncAction.NONE,
  val autoLeadDeltaMs: Long = 0L,
)

data class SyncDiagnostics(
  val decoderName: String = "",
  val isFfmpegDecoder: Boolean = false,
  val isSoftwareDecoder: Boolean = false,
  val videoCodecs: String = "",
  val isHighLevel50Plus: Boolean = false,
  val lastDriftMs: Long = 0L,
  val autoLeadMs: Long = 0L,
  val autoResyncCount: Int = 0,
  val sanitizedTimestampFixes: Int = 0,
)

/**
 * Seamlessly chains bounded HTTP 206 Partial Content chunks (e.g. Cloudflare Worker's 24 MiB cap
 * on open-ended `Range: bytes=START-` requests) into a single continuous full-length stream, with
 * automatic transient retry and origin failover.
 */
@UnstableApi
class ChunkedRangeDataSource(
  private val upstreamFactory: DataSource.Factory,
  private val maxRetriesPerChunk: Int = 3,
  private val retryDelayMs: Long = 350L,
) : DataSource {

  class Factory(
    private val upstreamFactory: DataSource.Factory,
  ) : DataSource.Factory {
    override fun createDataSource(): DataSource = ChunkedRangeDataSource(upstreamFactory)
  }

  private val listeners = mutableListOf<TransferListener>()
  private var upstream: DataSource? = null
  private var rootSpec: DataSpec? = null
  private var activeUri: Uri? = null
  private var currentOffset: Long = 0L
  private var targetEndExclusive: Long = C.LENGTH_UNSET.toLong()
  private var opened: Boolean = false
  private var lastHeaders: Map<String, List<String>> = emptyMap()

  override fun addTransferListener(transferListener: TransferListener) {
    listeners.add(transferListener)
    upstream?.addTransferListener(transferListener)
  }

  override fun open(dataSpec: DataSpec): Long {
    close()
    rootSpec = dataSpec
    activeUri = dataSpec.uri
    currentOffset = dataSpec.position

    val chunkBytes = openChunkWithRetry(dataSpec)
    opened = true

    val contentRange = findHeaderIgnoreCase(lastHeaders, "Content-Range")
    val docSize = if (!contentRange.isNullOrBlank()) HttpUtil.getDocumentSize(contentRange) else C.LENGTH_UNSET.toLong()

    targetEndExclusive = when {
      dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.position + dataSpec.length
      docSize != C.LENGTH_UNSET.toLong() && docSize > dataSpec.position -> docSize
      else -> C.LENGTH_UNSET.toLong()
    }

    return when {
      dataSpec.length != C.LENGTH_UNSET.toLong() -> {
        if (docSize != C.LENGTH_UNSET.toLong()) {
          minOf(dataSpec.length, (docSize - dataSpec.position).coerceAtLeast(0L))
        } else {
          chunkBytes
        }
      }
      docSize != C.LENGTH_UNSET.toLong() && docSize > dataSpec.position -> docSize - dataSpec.position
      else -> chunkBytes
    }
  }

  override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
    if (length == 0) return 0
    if (!opened) return C.RESULT_END_OF_INPUT
    if (targetEndExclusive != C.LENGTH_UNSET.toLong() && currentOffset >= targetEndExclusive) {
      return C.RESULT_END_OF_INPUT
    }

    var attempts = 0
    while (attempts <= maxRetriesPerChunk) {
      val src = upstream ?: return C.RESULT_END_OF_INPUT
      val readBytes = try {
        src.read(buffer, offset, length)
      } catch (io: IOException) {
        if (attempts >= maxRetriesPerChunk) throw io
        attempts++
        reopenAtCurrentOffset(swapOrigin = attempts == maxRetriesPerChunk)
        continue
      }

      if (readBytes != C.RESULT_END_OF_INPUT) {
        currentOffset += readBytes
        return readBytes
      }

      // Current 24 MiB chunk finished — transparently open next chunk if full file hasn't ended.
      if (targetEndExclusive == C.LENGTH_UNSET.toLong() || currentOffset >= targetEndExclusive) {
        return C.RESULT_END_OF_INPUT
      }

      reopenAtCurrentOffset(swapOrigin = false)
      attempts++
    }
    return C.RESULT_END_OF_INPUT
  }

  private fun reopenAtCurrentOffset(swapOrigin: Boolean) {
    closeUpstreamQuietly()
    val base = rootSpec ?: throw IOException("Missing root DataSpec")
    val remaining = if (base.length != C.LENGTH_UNSET.toLong()) {
      (targetEndExclusive - currentOffset).coerceAtLeast(0L)
    } else {
      C.LENGTH_UNSET.toLong()
    }
    val nextUri = if (swapOrigin) alternateOriginUri(activeUri ?: base.uri) else (activeUri ?: base.uri)
    val nextSpec = base.buildUpon()
      .setUri(nextUri)
      .setPosition(currentOffset)
      .setLength(remaining)
      .build()
    openChunkWithRetry(nextSpec)
  }

  private fun openChunkWithRetry(spec: DataSpec): Long {
    var lastError: IOException? = null
    var attemptSpec = ensureInitialVideoRangeSpec(spec)
    for (attempt in 0 until maxRetriesPerChunk) {
      val candidate = upstreamFactory.createDataSource()
      for (listener in listeners) candidate.addTransferListener(listener)
      try {
        val len = candidate.open(attemptSpec)
        upstream = candidate
        activeUri = candidate.uri ?: attemptSpec.uri
        lastHeaders = candidate.responseHeaders
        return len
      } catch (io: IOException) {
        lastError = io
        runCatching { candidate.close() }
        // Fail fast on HTTP 429 (Google Drive quota exceeded) or 404 — retrying wastes bandwidth & delays fallback.
        if (isNonRetryableHttpError(io)) {
          throw io
        }
        if (attempt + 1 < maxRetriesPerChunk) {
          if (attempt == maxRetriesPerChunk - 2) {
            val alt = alternateOriginUri(attemptSpec.uri)
            if (alt != attemptSpec.uri) {
              attemptSpec = attemptSpec.buildUpon().setUri(alt).build()
            }
          }
          if (retryDelayMs > 0L) {
            try {
              Thread.sleep(retryDelayMs * (attempt + 1))
            } catch (_: InterruptedException) {
              Thread.currentThread().interrupt()
              throw io
            }
          }
        }
      }
    }
    throw lastError ?: IOException("Unable to open media chunk at offset $currentOffset")
  }

  override fun getUri(): Uri? = activeUri ?: rootSpec?.uri

  override fun getResponseHeaders(): Map<String, List<String>> = lastHeaders

  override fun close() {
    opened = false
    rootSpec = null
    activeUri = null
    targetEndExclusive = C.LENGTH_UNSET.toLong()
    lastHeaders = emptyMap()
    closeUpstreamQuietly()
  }

  private fun closeUpstreamQuietly() {
    val cur = upstream
    upstream = null
    if (cur != null) {
      runCatching { cur.close() }
    }
  }

  companion object {
    internal fun ensureInitialVideoRangeSpec(spec: DataSpec): DataSpec {
      if (spec.position != 0L || spec.length != C.LENGTH_UNSET.toLong()) return spec
      val path = spec.uri.path ?: return spec
      if (!path.contains("/api/video/")) return spec
      if (spec.httpRequestHeaders.keys.any { it.equals("Range", ignoreCase = true) }) return spec
      val headers = LinkedHashMap<String, String>(spec.httpRequestHeaders.size + 1)
      headers.putAll(spec.httpRequestHeaders)
      headers["Range"] = "bytes=0-"
      return spec.buildUpon().setHttpRequestHeaders(headers).build()
    }

    internal fun findHeaderIgnoreCase(headers: Map<String, List<String>>, name: String): String? {
      headers[name]?.firstOrNull()?.let { return it }
      for ((k, v) in headers) {
        if (k.equals(name, ignoreCase = true)) return v.firstOrNull()
      }
      return null
    }

    internal fun isNonRetryableResponseCode(responseCode: Int): Boolean =
      responseCode == 429 || responseCode == 404 || responseCode == 403

    internal fun isDriveQuotaResponse(responseCode: Int, headers: Map<String, List<String>>): Boolean {
      if (responseCode == 429) return true
      val driveErr = findHeaderIgnoreCase(headers, "X-Drive-Error")
      return driveErr?.contains("quota", ignoreCase = true) == true
    }

    internal fun isNonRetryableHttpError(error: Throwable?): Boolean {
      var cur = error
      var depth = 0
      while (cur != null && depth < 12) {
        if (cur is HttpDataSource.InvalidResponseCodeException) {
          return isNonRetryableResponseCode(cur.responseCode)
        }
        cur = cur.cause
        depth++
      }
      return false
    }

    internal fun isDriveQuotaHttpError(error: Throwable?): Boolean {
      var cur = error
      var depth = 0
      while (cur != null && depth < 12) {
        if (cur is HttpDataSource.InvalidResponseCodeException) {
          if (isDriveQuotaResponse(cur.responseCode, cur.headerFields)) return true
        }
        cur = cur.cause
        depth++
      }
      return false
    }

    internal fun alternateOriginUri(uri: Uri): Uri {
      val s = uri.toString()
      return when {
        s.startsWith(CinemaApi.PRIMARY_ORIGIN) ->
          Uri.parse(CinemaApi.FALLBACK_ORIGIN + s.removePrefix(CinemaApi.PRIMARY_ORIGIN))
        s.startsWith(CinemaApi.FALLBACK_ORIGIN) ->
          Uri.parse(CinemaApi.PRIMARY_ORIGIN + s.removePrefix(CinemaApi.FALLBACK_ORIGIN))
        else -> uri
      }
    }
  }
}

/**
 * Pure, stateful MP4 sample timestamp sanitizer shared by [AutoSyncExtractorsFactory].
 *
 * Automatically repairs two container-level timestamp bugs observed in concatenated drama MP4s:
 * 1. Collapsed AAC audio `stts` durations (`+21us` instead of `+21,333us`) that cause audio clock
 *    drift across episode joins while AudioTrack renders real 1024-sample PCM frames.
 * 2. Corrupted video `stts` duration spikes (e.g. a single frame jumping `+1,300s` into the future)
 *    that freeze the picture while audio continues playing.
 */
class StreamTimestampSanitizer(
  private val onFixApplied: () -> Unit = {},
) {
  private var nominalAudioFrameUs: Long = 21_333L
  private var lastRawAudioUs: Long = C.TIME_UNSET
  private var audioShiftUs: Long = 0L
  private var latestSanitizedAudioUs: Long = C.TIME_UNSET

  private var lastRawVideoUs: Long = C.TIME_UNSET
  private var videoShiftUs: Long = 0L

  fun onAudioFormat(sampleRate: Int) {
    if (sampleRate > 0) {
      nominalAudioFrameUs = (1024L * 1_000_000L) / sampleRate
    }
  }

  fun resetOnSeek() {
    lastRawAudioUs = C.TIME_UNSET
    audioShiftUs = 0L
    latestSanitizedAudioUs = C.TIME_UNSET
    lastRawVideoUs = C.TIME_UNSET
    videoShiftUs = 0L
  }

  fun sanitizeAudioSampleUs(rawTimeUs: Long): Long {
    if (rawTimeUs == C.TIME_UNSET) return rawTimeUs
    if (lastRawAudioUs != C.TIME_UNSET) {
      val rawDelta = rawTimeUs - lastRawAudioUs
      // Corrupted 1-tick AAC durations (e.g. 21us at 48kHz) instead of nominal ~21.3ms frame step.
      if (rawDelta in 1L..1_500L) {
        audioShiftUs += (nominalAudioFrameUs - rawDelta)
        onFixApplied()
      }
    }
    lastRawAudioUs = rawTimeUs
    val sanitized = (rawTimeUs + audioShiftUs).coerceAtLeast(0L)
    latestSanitizedAudioUs = sanitized
    return sanitized
  }

  fun sanitizeVideoSampleUs(rawTimeUs: Long): Long {
    if (rawTimeUs == C.TIME_UNSET) return rawTimeUs
    val candidate = rawTimeUs + videoShiftUs
    if (lastRawVideoUs != C.TIME_UNSET && latestSanitizedAudioUs != C.TIME_UNSET) {
      val rawDelta = rawTimeUs - lastRawVideoUs
      val audioGap = candidate - latestSanitizedAudioUs
      // Repair impossible >8s single-frame stts jumps (while normal B-frame reorder is <= 0.9s).
      if (rawDelta > 8_000_000L && audioGap > 8_000_000L) {
        val targetVideoUs = (latestSanitizedAudioUs + 40_000L).coerceAtLeast(0L)
        videoShiftUs = targetVideoUs - rawTimeUs
        onFixApplied()
      }
    }
    lastRawVideoUs = rawTimeUs
    return (rawTimeUs + videoShiftUs).coerceAtLeast(0L)
  }
}

@UnstableApi
private class SanitizingMp4Extractor(
  private val delegate: Extractor,
  private val onFixApplied: () -> Unit,
) : Extractor {
  private val sanitizer = StreamTimestampSanitizer(onFixApplied)

  override fun sniff(input: ExtractorInput): Boolean = delegate.sniff(input)

  override fun init(output: ExtractorOutput) {
    delegate.init(
      object : ExtractorOutput {
        override fun track(id: Int, type: Int): TrackOutput {
          val rawTrack = output.track(id, type)
          return when (type) {
            C.TRACK_TYPE_AUDIO -> object : ForwardingTrackOutput(rawTrack) {
              override fun format(format: Format) {
                sanitizer.onAudioFormat(format.sampleRate)
                super.format(format)
              }

              override fun sampleMetadata(
                timeUs: Long,
                flags: Int,
                size: Int,
                offset: Int,
                cryptoData: TrackOutput.CryptoData?,
              ) {
                super.sampleMetadata(sanitizer.sanitizeAudioSampleUs(timeUs), flags, size, offset, cryptoData)
              }
            }

            C.TRACK_TYPE_VIDEO -> object : ForwardingTrackOutput(rawTrack) {
              override fun sampleMetadata(
                timeUs: Long,
                flags: Int,
                size: Int,
                offset: Int,
                cryptoData: TrackOutput.CryptoData?,
              ) {
                super.sampleMetadata(sanitizer.sanitizeVideoSampleUs(timeUs), flags, size, offset, cryptoData)
              }
            }

            else -> rawTrack
          }
        }

        override fun endTracks() = output.endTracks()
        override fun seekMap(seekMap: SeekMap) = output.seekMap(seekMap)
      },
    )
  }

  override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int = delegate.read(input, seekPosition)

  override fun seek(position: Long, timeUs: Long) {
    sanitizer.resetOnSeek()
    delegate.seek(position, timeUs)
  }

  override fun release() = delegate.release()
}

@UnstableApi
private class AutoSyncExtractorsFactory(
  private val onFixApplied: () -> Unit,
) : ExtractorsFactory {
  private val base = DefaultExtractorsFactory()

  override fun createExtractors(): Array<Extractor> = wrap(base.createExtractors())

  override fun createExtractors(
    uri: Uri,
    responseHeaders: MutableMap<String, MutableList<String>>,
  ): Array<Extractor> = wrap(base.createExtractors(uri, responseHeaders))

  private fun wrap(extractors: Array<Extractor>): Array<Extractor> {
    return Array(extractors.size) { idx ->
      val ex = extractors[idx]
      if (ex is Mp4Extractor) SanitizingMp4Extractor(ex, onFixApplied) else ex
    }
  }
}

/**
 * Tracks real-time video frame render timestamps against the audio master clock, dropped frames,
 * and H.264 High@L5.0/L5.1 (16-ref DPB) streams, driving a continuous automatic phase-locked loop
 * (`autoLeadMs`) plus emergency freeze recovery with zero manual user effort.
 */
@UnstableApi
class AvSyncMonitor : VideoFrameMetadataListener, AnalyticsListener {

  private val lastVideoPtsUs = AtomicLong(C.TIME_UNSET)
  private val lastFrameElapsedMs = AtomicLong(0L)
  private val renderedFrameCount = AtomicLong(0L)
  private val recentDroppedFrames = AtomicInteger(0)
  private val lastDropElapsedMs = AtomicLong(0L)
  private val lastProcessingEarlyUs = AtomicLong(0L)
  private val lastSeekElapsedMs = AtomicLong(0L)
  private val lastResyncElapsedMs = AtomicLong(0L)
  private val lastPhaseAdjustElapsedMs = AtomicLong(0L)
  private val activeDecoderName = AtomicReference("")
  private val activeVideoCodecs = AtomicReference("")
  private val lastCheckAudioPosMs = AtomicLong(-1L)
  private val consecutiveLagTicks = AtomicInteger(0)
  private val consecutiveLeadTicks = AtomicInteger(0)
  private val resyncCountInWindow = AtomicInteger(0)
  private val resyncWindowStartMs = AtomicLong(0L)
  private val totalAutoResyncs = AtomicInteger(0)
  private val sanitizedFixes = AtomicInteger(0)

  fun recordSanitizedTimestampFix() {
    sanitizedFixes.incrementAndGet()
  }

  fun resetForNewMedia(nowElapsedMs: Long = SystemClock.elapsedRealtime()) {
    lastVideoPtsUs.set(C.TIME_UNSET)
    lastFrameElapsedMs.set(nowElapsedMs)
    renderedFrameCount.set(0L)
    recentDroppedFrames.set(0)
    lastDropElapsedMs.set(0L)
    lastProcessingEarlyUs.set(0L)
    lastSeekElapsedMs.set(nowElapsedMs)
    lastPhaseAdjustElapsedMs.set(nowElapsedMs)
    lastCheckAudioPosMs.set(-1L)
    consecutiveLagTicks.set(0)
    consecutiveLeadTicks.set(0)
    resyncCountInWindow.set(0)
    resyncWindowStartMs.set(0L)
    activeVideoCodecs.set("")
  }

  fun markSeekOrTransition(nowElapsedMs: Long = SystemClock.elapsedRealtime()) {
    lastSeekElapsedMs.set(nowElapsedMs)
    lastVideoPtsUs.set(C.TIME_UNSET)
    lastFrameElapsedMs.set(nowElapsedMs)
    lastCheckAudioPosMs.set(-1L)
    consecutiveLagTicks.set(0)
    consecutiveLeadTicks.set(0)
    recentDroppedFrames.set(0)
  }

  fun diagnostics(currentAudioPosMs: Long, autoLeadMs: Long = 0L): SyncDiagnostics {
    val dec = activeDecoderName.get().orEmpty()
    val codecs = activeVideoCodecs.get().orEmpty()
    val vUs = lastVideoPtsUs.get()
    val drift = if (vUs != C.TIME_UNSET && currentAudioPosMs > 0L) {
      currentAudioPosMs - (vUs / 1000L)
    } else {
      0L
    }
    return SyncDiagnostics(
      decoderName = dec,
      isFfmpegDecoder = isFfmpegCodecName(dec),
      isSoftwareDecoder = isSoftwareCodecName(dec),
      videoCodecs = codecs,
      isHighLevel50Plus = isHighLevel50PlusAvc(codecs),
      lastDriftMs = drift,
      autoLeadMs = autoLeadMs,
      autoResyncCount = totalAutoResyncs.get(),
      sanitizedTimestampFixes = sanitizedFixes.get(),
    )
  }

  override fun onVideoFrameAboutToBeRendered(
    presentationTimeUs: Long,
    releaseTimeNs: Long,
    format: Format,
    mediaFormat: MediaFormat?,
  ) {
    lastVideoPtsUs.set(presentationTimeUs)
    lastFrameElapsedMs.set(SystemClock.elapsedRealtime())
    renderedFrameCount.incrementAndGet()
    val c = format.codecs
    if (!c.isNullOrBlank()) activeVideoCodecs.set(c)
  }

  override fun onVideoDecoderInitialized(
    eventTime: AnalyticsListener.EventTime,
    decoderName: String,
    initializedTimestampMs: Long,
    initializationDurationMs: Long,
  ) {
    activeDecoderName.set(decoderName)
  }

  override fun onVideoInputFormatChanged(
    eventTime: AnalyticsListener.EventTime,
    format: Format,
    decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?,
  ) {
    val c = format.codecs
    if (!c.isNullOrBlank()) activeVideoCodecs.set(c)
  }

  override fun onDroppedVideoFrames(
    eventTime: AnalyticsListener.EventTime,
    droppedFrames: Int,
    elapsedMs: Long,
  ) {
    val now = SystemClock.elapsedRealtime()
    val prev = lastDropElapsedMs.getAndSet(now)
    if (now - prev > 4_000L) {
      recentDroppedFrames.set(droppedFrames)
    } else {
      recentDroppedFrames.addAndGet(droppedFrames)
    }
  }

  override fun onVideoFrameProcessingOffset(
    eventTime: AnalyticsListener.EventTime,
    totalProcessingOffsetUs: Long,
    frameCount: Int,
  ) {
    if (frameCount > 0) {
      lastProcessingEarlyUs.set(totalProcessingOffsetUs / frameCount)
    }
  }

  /**
   * Evaluates live A/V alignment on the UI ticker (~300ms):
   * - Gently adjusts automatic lead compensation ([SyncAction.ADJUST_AUTO_LEAD]) when video lags
   *   90ms..649ms behind audio so lip-sync stays locked smoothly with zero seek stutter.
   * - Performs fast codec flush ([SyncAction.MICRO_RESYNC]) or decoder switch on severe freeze/lag.
   */
  fun evaluate(
    audioPosMs: Long,
    isPlaying: Boolean,
    isReady: Boolean,
    decoderMode: DecoderMode,
    alreadySwitchedThisMedia: Boolean,
    userAudioDelayMs: Long = 0L,
    currentAutoLeadMs: Long = 0L,
    nowElapsedMs: Long = SystemClock.elapsedRealtime(),
  ): SyncEvaluation {
    if (!isPlaying || !isReady || audioPosMs < 1_200L) {
      consecutiveLagTicks.set(0)
      consecutiveLeadTicks.set(0)
      lastCheckAudioPosMs.set(audioPosMs)
      return SyncEvaluation()
    }

    // Grace period after seeks/starts/resyncs so B-frame pyramid settles cleanly.
    if (nowElapsedMs - lastSeekElapsedMs.get() < 2_200L || nowElapsedMs - lastResyncElapsedMs.get() < 4_000L) {
      lastCheckAudioPosMs.set(audioPosMs)
      return SyncEvaluation()
    }

    val prevAudio = lastCheckAudioPosMs.getAndSet(audioPosMs)
    val audioAdvancedMs = if (prevAudio >= 0L) audioPosMs - prevAudio else 0L
    val videoUs = lastVideoPtsUs.get()
    val frames = renderedFrameCount.get()
    val frameAgeMs = nowElapsedMs - lastFrameElapsedMs.get()
    val drops = if (nowElapsedMs - lastDropElapsedMs.get() <= 4_000L) recentDroppedFrames.get() else 0
    val processingLagMs = (-lastProcessingEarlyUs.get() / 1000L).coerceAtLeast(0L)
    val decName = activeDecoderName.get().orEmpty()
    val currentlyFfmpeg = isFfmpegCodecName(decName)
    val currentlySoftware = isSoftwareCodecName(decName)
    val currentlyHardware = !currentlySoftware
    val highLevel50Plus = isHighLevel50PlusAvc(activeVideoCodecs.get())

    // Safety valve: if FFmpeg/SW drops >= 35 frames in 4s on a very weak CPU for a non-L5 stream, fall back to HW.
    // Never downgrade High@L5.0/L5.1 (16-ref DPB) to vendor hardware decoders that are known to stall/desync.
    if (decoderMode == DecoderMode.AUTO && currentlySoftware && !alreadySwitchedThisMedia && !highLevel50Plus && drops >= 35) {
      recentDroppedFrames.set(0)
      lastResyncElapsedMs.set(nowElapsedMs)
      return SyncEvaluation(SyncAction.SWITCH_TO_HARDWARE)
    }

    // 1. Live video-behind-audio drift relative to combined target offset (positive = audio ahead of picture).
    val targetVideoMs = (audioPosMs + userAudioDelayMs + currentAutoLeadMs).coerceAtLeast(0L)
    val clockDriftMs = if (videoUs != C.TIME_UNSET && frames >= 6L) {
      targetVideoMs - (videoUs / 1000L)
    } else {
      0L
    }
    val effectiveLagMs = maxOf(clockDriftMs, processingLagMs)

    // 2. Picture completely frozen while audio continues advancing.
    val videoFrozenWhileAudioPlays = if (currentlyFfmpeg) {
      frames >= 6L && frameAgeMs >= 1_800L && audioAdvancedMs >= 400L
    } else {
      frames >= 6L && frameAgeMs >= 1_050L && audioAdvancedMs >= 220L
    }

    // 3. Severe desync -> flush codec immediately (or switch HW -> FFmpeg on repeated strikes).
    // FFmpeg naturally recovers from isolated CPU hiccups without seeking, so only resync on hard freeze / huge drift.
    val severeTrigger = if (currentlyFfmpeg) {
      clockDriftMs >= 1_200L || videoFrozenWhileAudioPlays
    } else {
      clockDriftMs >= 650L || videoFrozenWhileAudioPlays || drops >= 14
    }

    if (severeTrigger) {
      consecutiveLagTicks.set(0)
      consecutiveLeadTicks.set(0)
      recentDroppedFrames.set(0)
      lastResyncElapsedMs.set(nowElapsedMs)
      totalAutoResyncs.incrementAndGet()

      val winStart = resyncWindowStartMs.get()
      val strikesInWindow = if (winStart == 0L || nowElapsedMs - winStart > 50_000L) {
        resyncWindowStartMs.set(nowElapsedMs)
        resyncCountInWindow.set(1)
        1
      } else {
        resyncCountInWindow.incrementAndGet()
      }

      val escalateToFfmpeg = decoderMode == DecoderMode.AUTO &&
        !alreadySwitchedThisMedia &&
        currentlyHardware &&
        strikesInWindow >= 2

      return SyncEvaluation(if (escalateToFfmpeg) SyncAction.SWITCH_TO_FFMPEG else SyncAction.MICRO_RESYNC)
    }

    // 4. Smooth continuous automatic phase-lock for persistent 90ms..649ms video lag (ZERO seek stutter!).
    if (effectiveLagMs >= 90L && frames >= 8L) {
      consecutiveLeadTicks.set(0)
      val ticks = consecutiveLagTicks.incrementAndGet()
      if (ticks >= 3 && nowElapsedMs - lastPhaseAdjustElapsedMs.get() >= 1_200L && currentAutoLeadMs < MAX_AUTO_LEAD_MS) {
        consecutiveLagTicks.set(0)
        lastPhaseAdjustElapsedMs.set(nowElapsedMs)
        val step = (effectiveLagMs / 2L).coerceIn(50L, 150L)
        val clampedDelta = minOf(step, MAX_AUTO_LEAD_MS - currentAutoLeadMs)
        if (clampedDelta > 0L) {
          return SyncEvaluation(SyncAction.ADJUST_AUTO_LEAD, autoLeadDeltaMs = clampedDelta)
        }
      }
      return SyncEvaluation()
    }

    // 5. Gentle decay if autoLeadMs slightly overshot (video now > 70ms ahead of audio).
    if (clockDriftMs <= -70L && currentAutoLeadMs > 0L && frames >= 8L) {
      consecutiveLagTicks.set(0)
      val ticks = consecutiveLeadTicks.incrementAndGet()
      if (ticks >= 3 && nowElapsedMs - lastPhaseAdjustElapsedMs.get() >= 1_200L) {
        consecutiveLeadTicks.set(0)
        lastPhaseAdjustElapsedMs.set(nowElapsedMs)
        val decay = minOf(maxOf(40L, abs(clockDriftMs) / 2L), currentAutoLeadMs)
        return SyncEvaluation(SyncAction.ADJUST_AUTO_LEAD, autoLeadDeltaMs = -decay)
      }
      return SyncEvaluation()
    }

    consecutiveLagTicks.set(0)
    consecutiveLeadTicks.set(0)
    return SyncEvaluation()
  }

  /** Helper for unit tests to feed deterministic frame & codec telemetry. */
  internal fun injectTelemetryForTest(
    videoPtsMs: Long,
    frameElapsedMs: Long,
    frames: Long,
    decoderName: String,
    codecs: String = "",
    dropped: Int = 0,
    dropElapsedMs: Long = frameElapsedMs,
    earlyUs: Long = 0L,
  ) {
    lastVideoPtsUs.set(videoPtsMs * 1000L)
    lastFrameElapsedMs.set(frameElapsedMs)
    renderedFrameCount.set(frames)
    activeDecoderName.set(decoderName)
    activeVideoCodecs.set(codecs)
    recentDroppedFrames.set(dropped)
    lastDropElapsedMs.set(dropElapsedMs)
    lastProcessingEarlyUs.set(earlyUs)
  }

  companion object {
    const val MAX_AUTO_LEAD_MS = 1_500L

    fun isFfmpegCodecName(name: String): Boolean = name.lowercase(Locale.US).contains("ffmpeg")

    fun isSoftwareCodecName(name: String): Boolean {
      val n = name.lowercase(Locale.US)
      return n.startsWith("c2.android.") ||
        n.startsWith("omx.google.") ||
        n.contains(".sw.") ||
        n.contains("ffmpeg")
    }

    /**
     * Detects H.264 AVC Level 5.0+ (`avc1.PPCCLL` where hex level byte `LL >= 0x32` = 50,
     * covering High@L5.0 and High@L5.1 16-reference-frame streams that stall vendor HW decoders).
     */
    fun isHighLevel50PlusAvc(codecs: String?): Boolean {
      if (codecs.isNullOrBlank()) return false
      val match = Regex("avc[13]\\.[0-9a-fA-F]{4}([0-9a-fA-F]{2})").find(codecs) ?: return false
      val level = match.groupValues[1].toIntOrNull(16) ?: return false
      return level >= 50
    }
  }
}

/**
 * Wraps multi-threaded ARM64 NEON [FfmpegVideoRenderer] via [ForwardingRenderer] to:
 * 1. Selectively claim video formats according to [DecoderMode] and [SessionDecoderOverride]
 *    (handling all `<=1080p` H.264 and all `High@L5.0+` 16-ref B-pyramid streams directly in FFmpeg).
 * 2. Apply live automatic phase-lock lead + optional per-series audio offset with zero pause/stutter.
 */
@UnstableApi
private class SyncOffsetFfmpegVideoRenderer(
  private val delegate: Renderer,
  private val shouldHandleFormat: (Format) -> Boolean,
  private val audioDelayUsProvider: () -> Long,
) : ForwardingRenderer(delegate) {

  private val selectiveCapabilities = object : RendererCapabilities by delegate.capabilities {
    override fun supportsFormat(format: Format): Int {
      if (!shouldHandleFormat(format)) {
        return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_TYPE)
      }
      return delegate.capabilities.supportsFormat(format)
    }
  }

  override fun getCapabilities(): RendererCapabilities = selectiveCapabilities

  override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
    val adjusted = SyncOffsetVideoRenderer.computeAdjustedVideoPositionUs(positionUs, audioDelayUsProvider())
    super.render(adjusted, elapsedRealtimeUs)
  }
}

/**
 * Hardware [MediaCodecVideoRenderer] fallback/option with live automatic phase-lock lead
 * and optional per-series audio offset support.
 */
@UnstableApi
@Suppress("DEPRECATION")
class SyncOffsetVideoRenderer(
  context: Context,
  codecAdapterFactory: MediaCodecAdapter.Factory,
  mediaCodecSelector: MediaCodecSelector,
  allowedJoiningTimeMs: Long,
  enableDecoderFallback: Boolean,
  eventHandler: Handler,
  eventListener: VideoRendererEventListener,
  maxDroppedFramesToNotify: Int,
  private val audioDelayUsProvider: () -> Long,
) : MediaCodecVideoRenderer(
  context,
  codecAdapterFactory,
  mediaCodecSelector,
  allowedJoiningTimeMs,
  enableDecoderFallback,
  eventHandler,
  eventListener,
  maxDroppedFramesToNotify,
) {
  override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
    val adjusted = computeAdjustedVideoPositionUs(positionUs, audioDelayUsProvider())
    super.render(adjusted, elapsedRealtimeUs)
  }

  companion object {
    const val MIN_OFFSET_MS = -10_000L
    const val MAX_OFFSET_MS = 10_000L

    fun clampOffsetMs(offsetMs: Long): Long = offsetMs.coerceIn(MIN_OFFSET_MS, MAX_OFFSET_MS)

    fun computeAdjustedVideoPositionUs(positionUs: Long, audioDelayUs: Long): Long {
      if (audioDelayUs == 0L) return positionUs
      return (positionUs + audioDelayUs).coerceAtLeast(0L)
    }

    fun formatOffsetArabic(offsetMs: Long): String {
      val clamped = clampOffsetMs(offsetMs)
      if (clamped == 0L) return "0.0 ث"
      val sec = clamped / 1000.0
      val sign = if (clamped > 0L) "+" else ""
      return String.format(Locale.US, "%s%.1f ث", sign, sec)
    }
  }
}

@UnstableApi
private class CinemaRenderersFactory(
  context: Context,
  private val decoderMode: DecoderMode,
  private val sessionOverride: SessionDecoderOverride,
  private val audioDelayUsProvider: () -> Long,
) : DefaultRenderersFactory(context) {

  override fun buildVideoRenderers(
    context: Context,
    extensionRendererMode: Int,
    mediaCodecSelector: MediaCodecSelector,
    enableDecoderFallback: Boolean,
    eventHandler: Handler,
    eventListener: VideoRendererEventListener,
    allowedVideoJoiningTimeMs: Long,
    out: ArrayList<Renderer>,
  ) {
    // Index 0: Multi-threaded ARM64 NEON FFmpeg video renderer (spec-compliant 16-ref H.264 DPB).
    if (decoderMode != DecoderMode.HARDWARE && sessionOverride != SessionDecoderOverride.FORCE_HARDWARE) {
      runCatching {
        if (FfmpegLibrary.isAvailable()) {
          val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)
          val ffmpegRenderer = FfmpegVideoRenderer(
            allowedVideoJoiningTimeMs,
            eventHandler,
            eventListener,
            MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY,
            threads,
            /* numInputBuffers = */ 8,
            /* numOutputBuffers = */ 6,
          )
          out.add(
            SyncOffsetFfmpegVideoRenderer(
              delegate = ffmpegRenderer,
              shouldHandleFormat = { format ->
                CinemaExoPlayerFactory.shouldUseFfmpegForVideo(
                  mimeType = format.sampleMimeType,
                  codecs = format.codecs,
                  width = format.width,
                  height = format.height,
                  frameRate = format.frameRate,
                  mode = decoderMode,
                  override = sessionOverride,
                )
              },
              audioDelayUsProvider = audioDelayUsProvider,
            ),
          )
        }
      }
    }

    // Index 1: Hardware MediaCodec video renderer (for >1080p HEVC/AV1 or explicit HW mode / fallback).
    out.add(
      SyncOffsetVideoRenderer(
        context = context,
        codecAdapterFactory = codecAdapterFactory,
        mediaCodecSelector = mediaCodecSelector,
        allowedJoiningTimeMs = allowedVideoJoiningTimeMs,
        enableDecoderFallback = enableDecoderFallback,
        eventHandler = eventHandler,
        eventListener = eventListener,
        maxDroppedFramesToNotify = MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY,
        audioDelayUsProvider = audioDelayUsProvider,
      ),
    )
  }

  override fun buildAudioRenderers(
    context: Context,
    extensionRendererMode: Int,
    mediaCodecSelector: MediaCodecSelector,
    enableDecoderFallback: Boolean,
    audioSink: AudioSink,
    eventHandler: Handler,
    eventListener: AudioRendererEventListener,
    out: ArrayList<Renderer>,
  ) {
    // Keep zero-overhead Android MediaCodec AAC audio first, with FFmpeg audio fallback for AC-3/DTS/EAC-3/etc.
    super.buildAudioRenderers(
      context,
      extensionRendererMode,
      mediaCodecSelector,
      enableDecoderFallback,
      audioSink,
      eventHandler,
      eventListener,
      out,
    )
    runCatching {
      if (FfmpegLibrary.isAvailable()) {
        out.add(FfmpegAudioRenderer(eventHandler, eventListener, audioSink))
      }
    }
  }
}

@UnstableApi
object CinemaExoPlayerFactory {

  /**
   * Session-wide memory: if hardware mode ever fails A/V sync during a session,
   * subsequent opens in AUTO mode stay locked on multi-threaded NEON FFmpeg.
   */
  @Volatile
  var sessionPreferFfmpeg: Boolean = false

  fun shouldUseFfmpegForVideo(
    mimeType: String?,
    codecs: String?,
    width: Int,
    height: Int,
    frameRate: Float,
    mode: DecoderMode,
    override: SessionDecoderOverride = SessionDecoderOverride.NONE,
    preferFfmpegInSession: Boolean = sessionPreferFfmpeg,
  ): Boolean {
    if (mimeType.isNullOrBlank() || !mimeType.startsWith("video/", ignoreCase = true)) return false
    return when (mode) {
      DecoderMode.HARDWARE -> false
      DecoderMode.FFMPEG -> true
      DecoderMode.AUTO -> when (override) {
        SessionDecoderOverride.FORCE_HARDWARE -> false
        SessionDecoderOverride.FORCE_FFMPEG -> true
        SessionDecoderOverride.NONE -> {
          if (preferFfmpegInSession) return true
          if (!mimeType.equals(MimeTypes.VIDEO_H264, ignoreCase = true)) return false
          // Always decode H.264 High@L5.0/L5.1+ (16-ref B-pyramid streams like "الآنسة قدر") with FFmpeg NEON.
          if (AvSyncMonitor.isHighLevel50PlusAvc(codecs)) return true
          // Also decode all <=1080p <=35fps H.264 series with FFmpeg NEON for guaranteed lip-sync on every SoC.
          val longEdge = maxOf(width, height)
          val reasonableResolution = longEdge <= 0 || longEdge <= 1920
          val reasonableFps = frameRate <= 0f || frameRate <= 35f
          reasonableResolution && reasonableFps
        }
      }
    }
  }

  fun create(
    context: Context,
    okHttp: OkHttpClient,
    mode: DecoderMode,
    sessionOverride: SessionDecoderOverride = SessionDecoderOverride.NONE,
    audioDelayUsProvider: () -> Long = { 0L },
    onTimestampSanitized: () -> Unit = {},
  ): ExoPlayer {
    val renderersFactory = CinemaRenderersFactory(
      context = context,
      decoderMode = mode,
      sessionOverride = sessionOverride,
      audioDelayUsProvider = audioDelayUsProvider,
    )
      .forceEnableMediaCodecAsynchronousQueueing()
      .setEnableDecoderFallback(true)
      .setAllowedVideoJoiningTimeMs(5_000L)

    val okHttpFactory = OkHttpDataSource.Factory(okHttp)
      .setUserAgent("KaledCinemaAndroid/2.0")
    val chunkedDataSourceFactory = ChunkedRangeDataSource.Factory(okHttpFactory)
    val sanitizingExtractors = AutoSyncExtractorsFactory(onTimestampSanitized)

    val loadControl = DefaultLoadControl.Builder()
      .setBufferDurationsMs(
        /* minBufferMs = */ 20_000,
        /* maxBufferMs = */ 60_000,
        /* bufferForPlaybackMs = */ 2_500,
        /* bufferForPlaybackAfterRebufferMs = */ 4_000,
      )
      .setPrioritizeTimeOverSizeThresholds(true)
      .build()

    return ExoPlayer.Builder(context, renderersFactory)
      .setMediaSourceFactory(DefaultMediaSourceFactory(chunkedDataSourceFactory, sanitizingExtractors))
      .setLoadControl(loadControl)
      .setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(C.USAGE_MEDIA)
          .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
          .build(),
        /* handleAudioFocus = */ true,
      )
      .setHandleAudioBecomingNoisy(true)
      .build()
      .apply {
        playWhenReady = true
        repeatMode = Player.REPEAT_MODE_OFF
        setSeekParameters(SeekParameters.EXACT)
        setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)
      }
  }
}
