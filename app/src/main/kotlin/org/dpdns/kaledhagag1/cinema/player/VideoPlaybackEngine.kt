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
import androidx.media3.datasource.HttpUtil
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.VideoFrameMetadataListener
import androidx.media3.exoplayer.video.VideoRendererEventListener
import okhttp3.OkHttpClient
import org.dpdns.kaledhagag1.cinema.data.CinemaApi
import java.io.IOException
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

enum class DecoderMode(val code: String, val label: String, val shortLabel: String) {
  AUTO("auto", "تلقائي ذكي", "تلقائي"),
  SOFTWARE("sw", "دقيق (SW)", "SW"),
  HARDWARE("hw", "سريع (HW)", "HW"),
  ;

  companion object {
    fun fromCode(code: String?): DecoderMode = entries.firstOrNull { it.code == code } ?: AUTO
  }
}

enum class SyncAction {
  NONE,
  MICRO_RESYNC,
  SWITCH_TO_SOFTWARE,
  SWITCH_TO_HARDWARE,
}

data class SyncDiagnostics(
  val decoderName: String = "",
  val isSoftwareDecoder: Boolean = false,
  val videoCodecs: String = "",
  val isHighLevel51: Boolean = false,
  val lastDriftMs: Long = 0L,
  val autoResyncCount: Int = 0,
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
    var attemptSpec = spec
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
    internal fun findHeaderIgnoreCase(headers: Map<String, List<String>>, name: String): String? {
      headers[name]?.firstOrNull()?.let { return it }
      for ((k, v) in headers) {
        if (k.equals(name, ignoreCase = true)) return v.firstOrNull()
      }
      return null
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
 * Tracks real-time video frame render timestamps against the audio master clock, dropped frames,
 * and H.264 High@L5.1 (16-ref DPB) streams so playback auto-recovers from A/V drift immediately.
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
  private val activeDecoderName = AtomicReference("")
  private val activeVideoCodecs = AtomicReference("")
  private val lastCheckAudioPosMs = AtomicLong(-1L)
  private val consecutiveDriftStrikes = AtomicInteger(0)
  private val resyncCountInWindow = AtomicInteger(0)
  private val resyncWindowStartMs = AtomicLong(0L)
  private val totalAutoResyncs = AtomicInteger(0)

  fun resetForNewMedia(nowElapsedMs: Long = SystemClock.elapsedRealtime()) {
    lastVideoPtsUs.set(C.TIME_UNSET)
    lastFrameElapsedMs.set(nowElapsedMs)
    renderedFrameCount.set(0L)
    recentDroppedFrames.set(0)
    lastDropElapsedMs.set(0L)
    lastProcessingEarlyUs.set(0L)
    lastSeekElapsedMs.set(nowElapsedMs)
    lastCheckAudioPosMs.set(-1L)
    consecutiveDriftStrikes.set(0)
    resyncCountInWindow.set(0)
    resyncWindowStartMs.set(0L)
    activeVideoCodecs.set("")
  }

  fun markSeekOrTransition(nowElapsedMs: Long = SystemClock.elapsedRealtime()) {
    lastSeekElapsedMs.set(nowElapsedMs)
    lastVideoPtsUs.set(C.TIME_UNSET)
    lastFrameElapsedMs.set(nowElapsedMs)
    lastCheckAudioPosMs.set(-1L)
    consecutiveDriftStrikes.set(0)
    recentDroppedFrames.set(0)
  }

  fun diagnostics(currentAudioPosMs: Long): SyncDiagnostics {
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
      isSoftwareDecoder = isSoftwareCodecName(dec),
      videoCodecs = codecs,
      isHighLevel51 = isHighLevel51Avc(codecs),
      lastDriftMs = drift,
      autoResyncCount = totalAutoResyncs.get(),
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
   * Evaluates live A/V alignment on the UI ticker (~350ms). Returns [SyncAction.MICRO_RESYNC]
   * when video falls behind audio, or [SyncAction.SWITCH_TO_SOFTWARE] when hardware decoding
   * repeatedly drifts on high-ref-frame H.264 streams.
   */
  fun evaluate(
    audioPosMs: Long,
    isPlaying: Boolean,
    isReady: Boolean,
    decoderMode: DecoderMode,
    alreadySwitchedThisMedia: Boolean,
    userAudioDelayMs: Long = 0L,
    nowElapsedMs: Long = SystemClock.elapsedRealtime(),
  ): SyncAction {
    if (!isPlaying || !isReady) {
      consecutiveDriftStrikes.set(0)
      lastCheckAudioPosMs.set(audioPosMs)
      return SyncAction.NONE
    }

    val currentlyHardware = !isSoftwareCodecName(activeDecoderName.get().orEmpty())
    val isHighL51 = isHighLevel51Avc(activeVideoCodecs.get().orEmpty())

    // Proactively use compliant software AVC decoder for H.264 High@L5.1 (16-ref DPB) streams in AUTO mode,
    // preventing silent vendor hardware DPB reorder lag right from start of playback.
    if (decoderMode == DecoderMode.AUTO &&
      !alreadySwitchedThisMedia &&
      currentlyHardware &&
      activeDecoderName.get().isNotBlank() &&
      isHighL51
    ) {
      return SyncAction.SWITCH_TO_SOFTWARE
    }

    if (audioPosMs < 1_500L) {
      consecutiveDriftStrikes.set(0)
      lastCheckAudioPosMs.set(audioPosMs)
      return SyncAction.NONE
    }

    // Grace period after seeks/starts/resyncs so B-frame pyramid settles cleanly.
    if (nowElapsedMs - lastSeekElapsedMs.get() < 2_600L || nowElapsedMs - lastResyncElapsedMs.get() < 4_500L) {
      lastCheckAudioPosMs.set(audioPosMs)
      return SyncAction.NONE
    }

    val prevAudio = lastCheckAudioPosMs.getAndSet(audioPosMs)
    val audioAdvancedMs = if (prevAudio >= 0L) audioPosMs - prevAudio else 0L
    val videoUs = lastVideoPtsUs.get()
    val frames = renderedFrameCount.get()
    val frameAgeMs = nowElapsedMs - lastFrameElapsedMs.get()
    val drops = if (nowElapsedMs - lastDropElapsedMs.get() <= 4_000L) recentDroppedFrames.get() else 0
    val earlyUs = lastProcessingEarlyUs.get()

    // Safety valve: if software decoder on a slow CPU drops heavily, fall back cleanly to HW + micro-resync.
    if (decoderMode == DecoderMode.AUTO && !currentlyHardware && drops >= 20) {
      recentDroppedFrames.set(0)
      lastResyncElapsedMs.set(nowElapsedMs)
      return SyncAction.SWITCH_TO_HARDWARE
    }

    // 1. Live video-behind-audio clock drift relative to user's target offset (positive = audio ahead of picture).
    val expectedVideoMs = (audioPosMs + userAudioDelayMs).coerceAtLeast(0L)
    val driftMs = if (videoUs != C.TIME_UNSET && frames >= 8L) {
      expectedVideoMs - (videoUs / 1000L)
    } else {
      0L
    }

    // 2. Picture completely frozen while audio continues advancing.
    val videoFrozenWhileAudioPlays = frames >= 8L && frameAgeMs >= 1_150L && audioAdvancedMs >= 250L

    // 3. Severe single-tick desync or sustained 2-tick lag / decoder frame drops.
    val severeDesync = driftMs >= 700L || videoFrozenWhileAudioPlays || drops >= 14
    val moderateDesync = driftMs >= 260L || (earlyUs <= -140_000L && drops >= 5)

    val trigger = when {
      severeDesync -> true
      moderateDesync -> consecutiveDriftStrikes.incrementAndGet() >= 2
      else -> {
        consecutiveDriftStrikes.set(0)
        false
      }
    }

    if (!trigger) return SyncAction.NONE

    consecutiveDriftStrikes.set(0)
    recentDroppedFrames.set(0)
    lastResyncElapsedMs.set(nowElapsedMs)
    totalAutoResyncs.incrementAndGet()

    // Track repeated strikes within a 50-second rolling window.
    val winStart = resyncWindowStartMs.get()
    val strikesInWindow = if (winStart == 0L || nowElapsedMs - winStart > 50_000L) {
      resyncWindowStartMs.set(nowElapsedMs)
      resyncCountInWindow.set(1)
      1
    } else {
      resyncCountInWindow.incrementAndGet()
    }

    val shouldEscalateToSoftware = decoderMode == DecoderMode.AUTO &&
      !alreadySwitchedThisMedia &&
      currentlyHardware &&
      (strikesInWindow >= 2 || (isHighL51 && (videoFrozenWhileAudioPlays || driftMs >= 900L)))

    return if (shouldEscalateToSoftware) {
      SyncAction.SWITCH_TO_SOFTWARE
    } else {
      SyncAction.MICRO_RESYNC
    }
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
    fun isSoftwareCodecName(name: String): Boolean {
      val n = name.lowercase()
      return n.startsWith("c2.android.") ||
        n.startsWith("omx.google.") ||
        n.contains(".sw.") ||
        n.contains("ffmpeg")
    }

    /**
     * Detects H.264 AVC Level 5.1+ (`avc1.PPCCLL` where hex level byte `LL >= 0x33` = 51).
     * Many mobile hardware decoders struggle with Level 5.1 streams encoded with 16 reference frames.
     */
    fun isHighLevel51Avc(codecs: String?): Boolean {
      if (codecs.isNullOrBlank()) return false
      val match = Regex("avc[13]\\.[0-9a-fA-F]{4}([0-9a-fA-F]{2})").find(codecs) ?: return false
      val level = match.groupValues[1].toIntOrNull(16) ?: return false
      return level >= 51
    }
  }
}

/**
 * Custom [MediaCodecVideoRenderer] supporting instant, zero-glitch live Audio/Video sync shifting.
 *
 * Positive [audioDelayUsProvider] values delay audio relative to video (advancing video rendering
 * to fix streams where audio plays ahead of picture); negative values advance audio relative to video.
 */
@UnstableApi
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
private class SyncOffsetRenderersFactory(
  context: Context,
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
}

@UnstableApi
object CinemaExoPlayerFactory {

  /**
   * Session-wide memory: once the device's hardware decoder proves unable to keep A/V sync on
   * H.264 High@L5.1 16-ref streams, subsequent opens in AUTO mode start straight on software AVC
   * so the user never experiences drift again.
   */
  @Volatile
  var sessionPreferSoftware: Boolean = false

  fun create(
    context: Context,
    okHttp: OkHttpClient,
    mode: DecoderMode,
    forceSoftware: Boolean = false,
    audioDelayUsProvider: () -> Long = { 0L },
  ): ExoPlayer {
    val useSoftwareVideo = forceSoftware ||
      mode == DecoderMode.SOFTWARE ||
      (mode == DecoderMode.AUTO && sessionPreferSoftware)

    val codecSelector = MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
      val all = MediaCodecSelector.DEFAULT.getDecoderInfos(
        mimeType,
        requiresSecureDecoder,
        requiresTunnelingDecoder,
      )
      if (useSoftwareVideo && mimeType.equals(MimeTypes.VIDEO_H264, ignoreCase = true)) {
        // Put Google's compliant software AVC decoder (full 16-ref DPB support) ahead of vendor HW decoders.
        val sw = all.filter { it.softwareOnly || AvSyncMonitor.isSoftwareCodecName(it.name) }
        val hw = all.filterNot { it.softwareOnly || AvSyncMonitor.isSoftwareCodecName(it.name) }
        sw + hw
      } else if (mode == DecoderMode.HARDWARE && mimeType.equals(MimeTypes.VIDEO_H264, ignoreCase = true)) {
        val hw = all.filter { it.hardwareAccelerated && !it.softwareOnly }
        val rest = all.filterNot { it.hardwareAccelerated && !it.softwareOnly }
        hw + rest
      } else {
        all
      }
    }

    val renderersFactory = SyncOffsetRenderersFactory(context, audioDelayUsProvider)
      .forceEnableMediaCodecAsynchronousQueueing()
      .setEnableDecoderFallback(true)
      .setAllowedVideoJoiningTimeMs(5_000L)
      .setMediaCodecSelector(codecSelector)

    val okHttpFactory = OkHttpDataSource.Factory(okHttp)
      .setUserAgent("KaledCinemaAndroid/1.1")
    val chunkedDataSourceFactory = ChunkedRangeDataSource.Factory(okHttpFactory)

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
      .setMediaSourceFactory(DefaultMediaSourceFactory(chunkedDataSourceFactory))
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
