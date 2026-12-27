package org.dpdns.kaledhagag1.cinema.ui.player

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ClosedCaptionDisabled
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.dpdns.kaledhagag1.cinema.CinemaApp
import org.dpdns.kaledhagag1.cinema.data.ArabicTextUtils
import org.dpdns.kaledhagag1.cinema.data.CinemaApi
import org.dpdns.kaledhagag1.cinema.data.EpisodeSlot
import org.dpdns.kaledhagag1.cinema.data.SeriesItem
import org.dpdns.kaledhagag1.cinema.player.AvSyncMonitor
import org.dpdns.kaledhagag1.cinema.player.ChunkedRangeDataSource
import org.dpdns.kaledhagag1.cinema.player.CinemaExoPlayerFactory
import org.dpdns.kaledhagag1.cinema.player.DecoderMode
import org.dpdns.kaledhagag1.cinema.player.SessionDecoderOverride
import org.dpdns.kaledhagag1.cinema.player.SyncAction
import org.dpdns.kaledhagag1.cinema.player.SyncDiagnostics
import org.dpdns.kaledhagag1.cinema.player.SyncOffsetVideoRenderer
import org.dpdns.kaledhagag1.cinema.ui.CinemaViewModel
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToLong
import org.dpdns.kaledhagag1.cinema.ui.home.BadgePill
import org.dpdns.kaledhagag1.cinema.ui.theme.BorderGold
import org.dpdns.kaledhagag1.cinema.ui.theme.BorderSubtle
import org.dpdns.kaledhagag1.cinema.ui.theme.DubRed
import org.dpdns.kaledhagag1.cinema.ui.theme.GoldInk
import org.dpdns.kaledhagag1.cinema.ui.theme.GoldPrimary
import org.dpdns.kaledhagag1.cinema.ui.theme.GoldStrong
import org.dpdns.kaledhagag1.cinema.ui.theme.ObsidianElevated
import org.dpdns.kaledhagag1.cinema.ui.theme.ObsidianSurface
import org.dpdns.kaledhagag1.cinema.ui.theme.ObsidianSurfaceHigh
import org.dpdns.kaledhagag1.cinema.ui.theme.SubTeal
import org.dpdns.kaledhagag1.cinema.ui.theme.TextMuted
import org.dpdns.kaledhagag1.cinema.ui.theme.TextPrimary

private val SPEED_STEPS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShortsPlayerScreen(
  initialSeriesId: String,
  viewModel: CinemaViewModel,
  onClose: () -> Unit,
) {
  val context = LocalContext.current
  val app = context.applicationContext as CinemaApp
  val lifecycleOwner = LocalLifecycleOwner.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val scope = rememberCoroutineScope()

  val (playlist, startIndex) = remember(initialSeriesId) {
    viewModel.getShortsPlaylist(initialSeriesId)
  }

  if (playlist.isEmpty()) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color.Black),
      contentAlignment = Alignment.Center,
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("تعذر فتح المسلسل", color = TextPrimary)
        Button(onClick = onClose) { Text("عودة") }
      }
    }
    return
  }

  val pagerState = rememberPagerState(initialPage = startIndex, pageCount = { playlist.size })
  val currentItem = playlist[pagerState.settledPage.coerceIn(playlist.indices)]

  val syncMonitor = remember { AvSyncMonitor() }
  val audioDelayUsAtom = remember { AtomicLong(0L) }
  var autoLeadMs by remember { mutableLongStateOf(0L) }
  var sessionDecoderOverride by remember { mutableStateOf(SessionDecoderOverride.NONE) }
  var alreadySwitchedThisMedia by remember { mutableStateOf(false) }
  var pendingSeekAfterReloadMs by remember { mutableLongStateOf(0L) }
  var syncDiagnostics by remember { mutableStateOf(SyncDiagnostics()) }
  var showSyncBar by remember { mutableStateOf(false) }

  val savedOffsetMs = uiState.audioOffsetsMs[currentItem.id] ?: 0L
  var localAudioOffsetMs by remember(currentItem.id) { mutableLongStateOf(savedOffsetMs) }

  fun pushCombinedOffset(userMs: Long, leadMs: Long) {
    val totalMs = SyncOffsetVideoRenderer.clampOffsetMs(userMs + leadMs)
    audioDelayUsAtom.set(totalMs * 1000L)
  }

  LaunchedEffect(currentItem.id, savedOffsetMs) {
    localAudioOffsetMs = savedOffsetMs
    autoLeadMs = 0L
    pushCombinedOffset(savedOffsetMs, 0L)
  }

  // Recreates cleanly if the user switches decoder mode or auto-sync switches FFmpeg <-> HW.
  val exoPlayer = remember(context, uiState.decoderMode, sessionDecoderOverride) {
    CinemaExoPlayerFactory.create(
      context = context,
      okHttp = app.api.okHttp,
      mode = uiState.decoderMode,
      sessionOverride = if (uiState.decoderMode == DecoderMode.AUTO) {
        sessionDecoderOverride
      } else {
        SessionDecoderOverride.NONE
      },
      audioDelayUsProvider = { audioDelayUsAtom.get() },
      onTimestampSanitized = { syncMonitor.recordSanitizedTimestampFix() },
    )
  }

  var isPlaying by remember { mutableStateOf(true) }
  var isBuffering by remember { mutableStateOf(true) }
  var scrubbing by remember { mutableStateOf(false) }
  var scrubFraction by remember { mutableFloatStateOf(0f) }
  var playerError by remember { mutableStateOf<String?>(null) }
  var positionMs by remember { mutableLongStateOf(0L) }
  var durationMs by remember { mutableLongStateOf(0L) }
  var isMuted by remember { mutableStateOf(false) }
  var fillScreen by remember { mutableStateOf(false) }
  var isLocked by remember { mutableStateOf(false) }
  var captionsEnabled by remember { mutableStateOf(true) }
  var speedIndex by remember { mutableIntStateOf(1) }
  var isHoldingTurbo by remember { mutableStateOf(false) }
  var seekToastText by remember { mutableStateOf<String?>(null) }
  var seekToastNonce by remember { mutableIntStateOf(0) }
  var showResumePromptMs by remember { mutableLongStateOf(0L) }
  var showEpisodesSheet by remember { mutableStateOf(false) }
  var showMoreSheet by remember { mutableStateOf(false) }
  var showUnlockPill by remember { mutableStateOf(true) }
  var retryTrigger by remember { mutableIntStateOf(0) }
  var useFallbackOrigin by remember { mutableStateOf(false) }
  var useDrivePreviewFallback by remember(currentItem.id) { mutableStateOf(false) }
  var allowAutoDriveFallback by remember(currentItem.id) { mutableStateOf(true) }

  val currentSpeed = if (isHoldingTurbo) 2.0f else SPEED_STEPS[speedIndex]

  // Player listener, A/V sync telemetry hooks, and lifecycle cleanup.
  DisposableEffect(exoPlayer) {
    val listener = object : Player.Listener {
      override fun onIsPlayingChanged(playing: Boolean) {
        isPlaying = playing
      }

      override fun onPlaybackStateChanged(playbackState: Int) {
        isBuffering = playbackState == Player.STATE_BUFFERING
        if (playbackState == Player.STATE_READY) {
          playerError = null
          durationMs = exoPlayer.duration.coerceAtLeast(0L)
        }
      }

      override fun onPlayerError(error: PlaybackException) {
        val isDriveQuota = ChunkedRangeDataSource.isDriveQuotaHttpError(error)
        if (isDriveQuota && allowAutoDriveFallback) {
          // Google Drive daily raw-download quota exceeded -> switch immediately with zero clicks!
          isBuffering = false
          playerError = null
          exoPlayer.stop()
          useDrivePreviewFallback = true
          seekToastText = "تم التحويل تلقائياً لمشغّل Drive الاحتياطي"
          seekToastNonce++
          return
        }
        if (!useFallbackOrigin && !isDriveQuota) {
          // Automatic transparent fallback to pages.dev origin on network hiccup.
          pendingSeekAfterReloadMs = exoPlayer.currentPosition.coerceAtLeast(0L)
          useFallbackOrigin = true
          retryTrigger++
        } else if (allowAutoDriveFallback) {
          // Both direct origins failed -> seamless automatic fallback to built-in Drive Preview player!
          isBuffering = false
          playerError = null
          exoPlayer.stop()
          useDrivePreviewFallback = true
          seekToastText = "تم التشغيل تلقائياً عبر مشغّل Drive الاحتياطي"
          seekToastNonce++
        } else {
          isBuffering = false
          playerError = if (isDriveQuota) {
            "وصل ملف Google Drive للحد اليومي مؤقتاً. اضغط للتشغيل بمشغّل Drive الاحتياطي."
          } else {
            "تعذر البث المباشر الآن (${error.errorCodeName}). يمكنك المحاولة مجدداً أو استخدام مشغّل Drive الاحتياطي."
          }
        }
      }
    }
    exoPlayer.addListener(listener)
    exoPlayer.addAnalyticsListener(syncMonitor)
    exoPlayer.setVideoFrameMetadataListener(syncMonitor)
    onDispose {
      val pos = exoPlayer.currentPosition
      val dur = exoPlayer.duration
      if (pos > 5_000L && dur > 0L) {
        viewModel.saveProgress(currentItem.id, pos, dur)
      }
      exoPlayer.clearVideoFrameMetadataListener(syncMonitor)
      exoPlayer.removeAnalyticsListener(syncMonitor)
      exoPlayer.removeListener(listener)
      exoPlayer.release()
    }
  }

  // Pause automatically when app goes to background.
  DisposableEffect(lifecycleOwner, exoPlayer) {
    val obs = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_PAUSE) {
        exoPlayer.pause()
        val pos = exoPlayer.currentPosition
        val dur = exoPlayer.duration
        if (pos > 5_000L && dur > 0L) {
          viewModel.saveProgress(currentItem.id, pos, dur)
        }
      }
    }
    lifecycleOwner.lifecycle.addObserver(obs)
    onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
  }

  LaunchedEffect(currentItem.id) {
    alreadySwitchedThisMedia = false
    if (sessionDecoderOverride == SessionDecoderOverride.FORCE_HARDWARE) {
      sessionDecoderOverride = SessionDecoderOverride.NONE
    }
  }

  // Load new media whenever the settled pager page, player instance (decoder switch), or retry changes.
  LaunchedEffect(exoPlayer, currentItem.id, retryTrigger, useDrivePreviewFallback) {
    if (useDrivePreviewFallback) {
      exoPlayer.stop()
      isBuffering = false
      playerError = null
      return@LaunchedEffect
    }
    playerError = null
    isBuffering = true
    val resumeAtMs = pendingSeekAfterReloadMs.coerceAtLeast(0L)
    pendingSeekAfterReloadMs = 0L
    positionMs = resumeAtMs
    if (resumeAtMs == 0L) durationMs = 0L
    syncMonitor.resetForNewMedia()

    val origin = if (useFallbackOrigin) CinemaApi.FALLBACK_ORIGIN else CinemaApi.PRIMARY_ORIGIN
    val builder = MediaItem.Builder()
      .setMediaId(currentItem.id)
      .setUri(Uri.parse(CinemaApi.videoUrl(currentItem.id, origin)))

    val subId = currentItem.subtitleId
    if (!subId.isNullOrBlank()) {
      val subConfig = MediaItem.SubtitleConfiguration.Builder(
        Uri.parse(CinemaApi.subtitleUrl(subId, origin)),
      )
        .setMimeType(MimeTypes.TEXT_VTT)
        .setLanguage("ar")
        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
        .build()
      builder.setSubtitleConfigurations(listOf(subConfig))
    }

    if (resumeAtMs > 0L) {
      exoPlayer.setMediaItem(builder.build(), resumeAtMs)
    } else {
      exoPlayer.setMediaItem(builder.build())
    }
    exoPlayer.volume = if (isMuted) 0f else 1f
    exoPlayer.playbackParameters = PlaybackParameters(SPEED_STEPS[speedIndex])
    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
      .buildUpon()
      .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !captionsEnabled)
      .build()
    exoPlayer.prepare()
    exoPlayer.playWhenReady = true

    if (resumeAtMs > 0L) {
      showResumePromptMs = 0L
    } else {
      val saved = uiState.history[currentItem.id]
      showResumePromptMs = if (saved != null && saved.positionMs > 15_000L &&
        (saved.durationMs <= 0L || saved.positionMs < saved.durationMs - 20_000L)
      ) {
        saved.positionMs
      } else {
        0L
      }
    }
  }

  // Apply speed & mute updates reactively.
  LaunchedEffect(exoPlayer, currentSpeed) {
    exoPlayer.playbackParameters = PlaybackParameters(currentSpeed)
    syncMonitor.markSeekOrTransition()
  }
  LaunchedEffect(exoPlayer, isMuted) {
    exoPlayer.volume = if (isMuted) 0f else 1f
  }
  LaunchedEffect(exoPlayer, captionsEnabled) {
    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
      .buildUpon()
      .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !captionsEnabled)
      .build()
  }

  fun showToast(text: String) {
    seekToastText = text
    seekToastNonce++
  }

  fun resyncAudioVideoNow(silent: Boolean = false) {
    val cur = exoPlayer.currentPosition.coerceAtLeast(0L)
    val target = (cur - 80L).coerceAtLeast(0L)
    syncMonitor.markSeekOrTransition()
    exoPlayer.seekTo(target)
    if (!silent) showToast("تمت مزامنة الصوت والصورة")
  }

  fun updateSeriesAudioOffset(nextMs: Long, persist: Boolean = true) {
    // Round cleanly to 100ms steps and clamp to [-10s, +10s].
    val rounded = ((nextMs / 100.0).roundToLong() * 100L)
    val clamped = SyncOffsetVideoRenderer.clampOffsetMs(rounded)
    localAudioOffsetMs = clamped
    pushCombinedOffset(clamped, autoLeadMs)
    syncMonitor.markSeekOrTransition()
    if (persist) {
      viewModel.setAudioOffsetMs(currentItem.id, clamped)
    }
  }

  // Periodic position poll, continuous automatic phase-lock (300ms), and watch history persistence (~5s).
  LaunchedEffect(exoPlayer, currentItem.id, uiState.decoderMode) {
    var ticks = 0
    while (true) {
      val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
      val dur = exoPlayer.duration.coerceAtLeast(0L)
      positionMs = pos
      if (dur > 0L) durationMs = dur

      syncDiagnostics = syncMonitor.diagnostics(pos, autoLeadMs)

      if (!scrubbing && playerError == null) {
        val eval = syncMonitor.evaluate(
          audioPosMs = pos,
          isPlaying = exoPlayer.isPlaying,
          isReady = exoPlayer.playbackState == Player.STATE_READY,
          decoderMode = uiState.decoderMode,
          alreadySwitchedThisMedia = alreadySwitchedThisMedia,
          userAudioDelayMs = localAudioOffsetMs,
          currentAutoLeadMs = autoLeadMs,
        )
        when (eval.action) {
          SyncAction.ADJUST_AUTO_LEAD -> {
            // Completely silent, smooth automatic phase-lock without seeking or interrupting playback!
            val nextLead = (autoLeadMs + eval.autoLeadDeltaMs).coerceIn(0L, AvSyncMonitor.MAX_AUTO_LEAD_MS)
            autoLeadMs = nextLead
            pushCombinedOffset(localAudioOffsetMs, nextLead)
          }
          SyncAction.MICRO_RESYNC -> {
            resyncAudioVideoNow(silent = true)
            showToast("تم ضبط تزامن الصورة تلقائياً")
          }
          SyncAction.SWITCH_TO_FFMPEG -> {
            alreadySwitchedThisMedia = true
            CinemaExoPlayerFactory.sessionPreferFfmpeg = true
            pendingSeekAfterReloadMs = pos
            sessionDecoderOverride = SessionDecoderOverride.FORCE_FFMPEG
            showToast("تم تفعيل محرك FFmpeg الدقيق تلقائياً")
          }
          SyncAction.SWITCH_TO_HARDWARE -> {
            alreadySwitchedThisMedia = true
            CinemaExoPlayerFactory.sessionPreferFfmpeg = false
            pendingSeekAfterReloadMs = pos
            sessionDecoderOverride = SessionDecoderOverride.FORCE_HARDWARE
            showToast("تم التبديل لمعالج الهاردوير (HW)")
          }
          SyncAction.NONE -> Unit
        }
      }

      ticks++
      if (ticks % 16 == 0 && pos > 5_000L && dur > 0L) {
        viewModel.saveProgress(currentItem.id, pos, dur)
      }
      delay(300L)
    }
  }

  // Auto-hide toast (longer duration for sync status messages).
  LaunchedEffect(seekToastNonce) {
    val msg = seekToastText
    if (msg != null) {
      delay(if (msg.length > 14) 2_100L else 900L)
      seekToastText = null
    }
  }

  fun seekRelative(deltaMs: Long) {
    val dur = exoPlayer.duration.coerceAtLeast(0L)
    val next = (exoPlayer.currentPosition + deltaMs).coerceIn(0L, if (dur > 0L) dur else Long.MAX_VALUE)
    syncMonitor.markSeekOrTransition()
    exoPlayer.seekTo(next)
    positionMs = next
    val sec = deltaMs / 1000L
    showToast(if (sec > 0) "+${sec} ثانية" else "${sec} ثانية")
  }

  val epOverride = uiState.episodeOverrides[currentItem.id]
  val (epCount, epExact) = remember(currentItem.id, durationMs, epOverride) {
    ArabicTextUtils.resolveEpisodeCount(currentItem, durationMs, epOverride)
  }
  val episodes = remember(epCount, durationMs) {
    ArabicTextUtils.buildEpisodes(epCount, durationMs)
  }
  val activeEpisode = remember(episodes, positionMs) {
    ArabicTextUtils.episodeForPosition(episodes, positionMs)
  }
  val isFavorite = currentItem.id in uiState.favorites

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black),
  ) {
    VerticalPager(
      state = pagerState,
      userScrollEnabled = !isLocked,
      modifier = Modifier.fillMaxSize(),
    ) { page ->
      val pageItem = playlist[page]
      val isSettledPage = page == pagerState.settledPage

      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color.Black),
      ) {
        // Neighboring pages show crisp full-bleed poster preview for instant smooth swiping.
        AsyncImage(
          model = CinemaApi.posterUrl(pageItem.id, 640),
          contentDescription = pageItem.title,
          contentScale = if (fillScreen) ContentScale.Crop else ContentScale.Fit,
          modifier = Modifier.fillMaxSize(),
        )

        if (isSettledPage && !useDrivePreviewFallback) {
          // Key by exoPlayer so switching FFmpeg <-> HW gets a brand-new SurfaceView with zero ANativeWindow collision.
          key(exoPlayer) {
            AndroidView(
              factory = { ctx ->
                PlayerView(ctx).apply {
                  useController = false
                  keepScreenOn = true
                  layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                  )
                  subtitleView?.apply {
                    setStyle(
                      CaptionStyleCompat(
                        AndroidColor.WHITE,
                        AndroidColor.argb(215, 9, 11, 16),
                        AndroidColor.TRANSPARENT,
                        CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
                        AndroidColor.BLACK,
                        null,
                      ),
                    )
                    setBottomPaddingFraction(0.24f)
                  }
                }
              },
              update = { view ->
                if (view.player !== exoPlayer) view.player = exoPlayer
                view.resizeMode = if (fillScreen) {
                  AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                } else {
                  AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
                view.keepScreenOn = isPlaying
              },
              onRelease = { view ->
                view.player = null
              },
              modifier = Modifier.fillMaxSize(),
            )
          }

          // Gesture layer: tap play/pause, double-tap ±10s, long-press 2× turbo speed.
          Box(
            modifier = Modifier
              .fillMaxSize()
              .pointerInput(isLocked) {
                detectTapGestures(
                  onTap = {
                    if (isLocked) {
                      showUnlockPill = !showUnlockPill
                    } else {
                      if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                    }
                  },
                  onDoubleTap = { offset ->
                    if (!isLocked) {
                      val isRightHalf = offset.x > size.width / 2f
                      seekRelative(if (isRightHalf) 10_000L else -10_000L)
                    }
                  },
                  onLongPress = {
                    if (!isLocked && exoPlayer.isPlaying) {
                      isHoldingTurbo = true
                    }
                  },
                  onPress = {
                    tryAwaitRelease()
                    if (isHoldingTurbo) isHoldingTurbo = false
                  },
                )
              },
          )
        }
      }
    }

    // When direct Drive download hits Google's daily quota, seamlessly display official Drive preview inside the app!
    if (useDrivePreviewFallback) {
      DrivePreviewFallbackOverlay(
        item = currentItem,
        isFavorite = isFavorite,
        hasMultiple = playlist.size > 1,
        onClose = onClose,
        onRetryDirect = {
          allowAutoDriveFallback = false
          useFallbackOrigin = false
          useDrivePreviewFallback = false
          retryTrigger++
        },
        onPrev = {
          val prev = (pagerState.currentPage - 1 + playlist.size) % playlist.size
          scope.launch { pagerState.animateScrollToPage(prev) }
        },
        onNext = {
          val next = (pagerState.currentPage + 1) % playlist.size
          scope.launch { pagerState.animateScrollToPage(next) }
        },
        onToggleFavorite = { viewModel.toggleFavorite(currentItem.id) },
        onShare = {
          val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, currentItem.title)
            putExtra(Intent.EXTRA_TEXT, "شاهد «${currentItem.title}» على سينما خالد:\n${CinemaApi.shareUrl(currentItem.id)}")
          }
          context.startActivity(Intent.createChooser(intent, "مشاركة المسلسل"))
        },
      )
    }

    // Bottom dark gradient for crisp readability over video.
    if (!useDrivePreviewFallback) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(270.dp)
        .align(Alignment.BottomCenter)
        .background(
          Brush.verticalGradient(listOf(Color.Transparent, Color(0x9906080D), Color(0xF005070B))),
        ),
    )

    // Top HUD (Back, Episode pill, Mute, Fit/Fill, Lock).
    if (!isLocked) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(Brush.verticalGradient(listOf(Color(0xD605070B), Color.Transparent)))
          .statusBarsPadding()
          .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          IconButton(
            onClick = onClose,
            modifier = Modifier
              .size(40.dp)
              .clip(CircleShape)
              .background(Color(0x990A0D14)),
          ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "رجوع", tint = Color.White)
          }
          Surface(
            color = Color(0x38E6B84C),
            border = BorderStroke(1.dp, BorderGold),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.clickable { showEpisodesSheet = true },
          ) {
            Text(
              text = "${if (epExact) "الحلقة" else "الجزء"} $activeEpisode / $epCount",
              color = GoldStrong,
              fontSize = 12.sp,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
          HudChipButton(
            icon = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
            label = null,
            onClick = { isMuted = !isMuted },
          )
          HudChipButton(
            icon = Icons.Rounded.AspectRatio,
            label = if (fillScreen) "ملء" else "ملائمة",
            onClick = { fillScreen = !fillScreen },
          )
          HudChipButton(
            icon = Icons.Rounded.Lock,
            label = null,
            onClick = {
              isLocked = true
              showUnlockPill = true
            },
          )
        }
      }
    } else if (showUnlockPill) {
      Surface(
        onClick = { isLocked = false },
        color = Color(0xE60C0F16),
        border = BorderStroke(1.dp, BorderGold),
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier
          .align(Alignment.TopCenter)
          .statusBarsPadding()
          .padding(top = 14.dp),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(Icons.Rounded.LockOpen, contentDescription = null, tint = GoldStrong, modifier = Modifier.size(18.dp))
          Text("اضغط لفك القفل", color = GoldStrong, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
        }
      }
    }

    // Turbo 2× pill while long-pressing.
    if (isHoldingTurbo) {
      Surface(
        color = GoldPrimary,
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier
          .align(Alignment.TopCenter)
          .statusBarsPadding()
          .padding(top = 60.dp),
      ) {
        Text(
          text = "⚡ سرعة 2×",
          color = GoldInk,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 13.sp,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
        )
      }
    }

    // Resume prompt pill.
    if (!isLocked && showResumePromptMs > 0L) {
      Surface(
        color = Color(0xEB0C0F16),
        border = BorderStroke(1.dp, BorderGold),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
          .align(Alignment.TopCenter)
          .statusBarsPadding()
          .padding(top = 62.dp, start = 14.dp, end = 14.dp),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = "توقفت عند ${ArabicTextUtils.formatTimeMs(showResumePromptMs)}",
            color = TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
          )
          Surface(
            onClick = {
              syncMonitor.markSeekOrTransition()
              exoPlayer.seekTo(showResumePromptMs)
              exoPlayer.play()
              showResumePromptMs = 0L
            },
            color = GoldPrimary,
            shape = RoundedCornerShape(999.dp),
          ) {
            Text(
              "متابعة",
              color = GoldInk,
              fontSize = 11.sp,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
          Surface(
            onClick = {
              syncMonitor.markSeekOrTransition()
              exoPlayer.seekTo(0L)
              showResumePromptMs = 0L
            },
            color = Color(0x1FFFFFFF),
            shape = RoundedCornerShape(999.dp),
          ) {
            Text(
              "من البداية",
              color = TextPrimary,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
        }
      }
    }

    // Center Play/Pause + ±10s cluster when paused, or spinner when buffering.
    if (playerError != null) {
      Surface(
        color = Color(0xF0090B10),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier
          .align(Alignment.Center)
          .padding(24.dp),
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(playerError!!, color = TextPrimary, textAlign = TextAlign.Center)
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
              onClick = {
                playerError = null
                useDrivePreviewFallback = true
              },
              colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = GoldInk),
            ) {
              Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(4.dp))
              Text("مشغّل Drive الاحتياطي")
            }
            OutlinedButton(
              onClick = {
                pendingSeekAfterReloadMs = positionMs
                useFallbackOrigin = !useFallbackOrigin
                retryTrigger++
              },
              border = BorderStroke(1.dp, BorderGold),
            ) {
              Icon(Icons.Rounded.Refresh, contentDescription = null, tint = GoldStrong, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(4.dp))
              Text("إعادة", color = GoldStrong)
            }
          }
        }
      }
    } else if (isBuffering) {
      CircularProgressIndicator(
        color = GoldStrong,
        modifier = Modifier
          .align(Alignment.Center)
          .size(46.dp),
      )
    } else if (!isLocked && !isPlaying) {
      Row(
        modifier = Modifier.align(Alignment.Center),
        horizontalArrangement = Arrangement.spacedBy(22.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = { seekRelative(-10_000L) },
          modifier = Modifier
            .size(50.dp)
            .clip(CircleShape)
            .background(Color(0xB80C0F16)),
        ) {
          Icon(Icons.Rounded.Replay10, contentDescription = "ترجيع 10 ثوانٍ", tint = Color.White, modifier = Modifier.size(28.dp))
        }
        IconButton(
          onClick = { exoPlayer.play() },
          modifier = Modifier
            .size(74.dp)
            .clip(CircleShape)
            .background(GoldPrimary),
        ) {
          Icon(Icons.Rounded.PlayArrow, contentDescription = "تشغيل", tint = GoldInk, modifier = Modifier.size(40.dp))
        }
        IconButton(
          onClick = { seekRelative(10_000L) },
          modifier = Modifier
            .size(50.dp)
            .clip(CircleShape)
            .background(Color(0xB80C0F16)),
        ) {
          Icon(Icons.Rounded.Forward10, contentDescription = "تقديم 10 ثوانٍ", tint = Color.White, modifier = Modifier.size(28.dp))
        }
      }
    }

    // Double-tap seek feedback toast.
    if (seekToastText != null) {
      Surface(
        color = Color(0xD9090B10),
        border = BorderStroke(1.dp, BorderGold),
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier.align(Alignment.Center),
      ) {
        Text(
          text = seekToastText!!,
          color = GoldStrong,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 15.sp,
          modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
        )
      }
    }

    // Vertical Shorts Action Rail on the end edge (left edge in RTL).
    if (!isLocked) {
      Column(
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .navigationBarsPadding()
          .padding(end = 10.dp, bottom = 92.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (playlist.size > 1) {
          ShortsRailButton(
            icon = Icons.Rounded.KeyboardArrowUp,
            label = "السابق",
            onClick = {
              val prev = (pagerState.currentPage - 1 + playlist.size) % playlist.size
              scope.launch { pagerState.animateScrollToPage(prev) }
            },
          )
          ShortsRailButton(
            icon = Icons.Rounded.KeyboardArrowDown,
            label = "التالي",
            onClick = {
              val next = (pagerState.currentPage + 1) % playlist.size
              scope.launch { pagerState.animateScrollToPage(next) }
            },
          )
        }
        ShortsRailButton(
          icon = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
          label = if (isFavorite) "في المفضلة" else "مفضلة",
          activeTint = if (isFavorite) DubRed else null,
          onClick = { viewModel.toggleFavorite(currentItem.id) },
        )
        ShortsRailButton(
          icon = Icons.Rounded.GridView,
          label = "$activeEpisode/$epCount",
          onClick = { showEpisodesSheet = true },
        )
        if (currentItem.hasSubtitle) {
          ShortsRailButton(
            icon = if (captionsEnabled) Icons.Rounded.ClosedCaption else Icons.Rounded.ClosedCaptionDisabled,
            label = "ترجمة",
            activeTint = if (captionsEnabled) GoldPrimary else null,
            iconTintWhenActive = GoldInk,
            onClick = { captionsEnabled = !captionsEnabled },
          )
        }
        ShortsRailButton(
          icon = Icons.Rounded.Speed,
          label = "${SPEED_STEPS[speedIndex]}x",
          onClick = { speedIndex = (speedIndex + 1) % SPEED_STEPS.size },
        )
        ShortsRailButton(
          icon = Icons.Rounded.Share,
          label = "مشاركة",
          onClick = {
            val intent = Intent(Intent.ACTION_SEND).apply {
              type = "text/plain"
              putExtra(Intent.EXTRA_SUBJECT, currentItem.title)
              putExtra(Intent.EXTRA_TEXT, "شاهد «${currentItem.title}» على سينما خالد:\n${CinemaApi.shareUrl(currentItem.id)}")
            }
            context.startActivity(Intent.createChooser(intent, "مشاركة المسلسل"))
          },
        )
        ShortsRailButton(
          icon = Icons.Rounded.MoreHoriz,
          label = "المزيد",
          onClick = { showMoreSheet = true },
        )
      }

      // Bottom info + quick controls + Shorts scrubber.
      Column(
        modifier = Modifier
          .align(Alignment.BottomStart)
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(start = 14.dp, end = 14.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(end = 62.dp),
          verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BadgePill(
              text = if (currentItem.isSubbed) "مترجم للعربية" else "مدبلج بالعربية",
              bg = if (currentItem.isSubbed) SubTeal else DubRed,
              fg = Color.White,
            )
            currentItem.episodes?.let { BadgePill("$it حلقة", Color(0xAA0C0F16), TextPrimary) }
            if (currentItem.hasSubtitle) BadgePill("ترجمة نصية", Color(0x382EC4B6), SubTeal)
          }
          Text(
            text = currentItem.title,
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clickable { showEpisodesSheet = true },
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            QuickChip("-10ث") { seekRelative(-10_000L) }
            QuickChip(if (isPlaying) "إيقاف" else "تشغيل") {
              if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
            }
            QuickChip("+10ث") { seekRelative(10_000L) }
            QuickChip(
              label = if (localAudioOffsetMs != 0L) {
                "تزامن ${SyncOffsetVideoRenderer.formatOffsetArabic(localAudioOffsetMs)}"
              } else {
                "مزامنة"
              },
              highlighted = showSyncBar || localAudioOffsetMs != 0L,
            ) {
              showSyncBar = !showSyncBar
            }
            Spacer(Modifier.weight(1f))
            Text(
              text = "${ArabicTextUtils.formatTimeMs(positionMs)} / ${ArabicTextUtils.formatTimeMs(durationMs)}",
              color = Color(0xE6F3F5FA),
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
            )
          }
        }

        // Live non-blocking Audio/Video Sync Offset panel (automatic sync is always active by default).
        if (showSyncBar) {
          LiveAudioSyncCard(
            offsetMs = localAudioOffsetMs,
            autoLeadMs = autoLeadMs,
            onStepMs = { delta -> updateSeriesAudioOffset(localAudioOffsetMs + delta, persist = true) },
            onSliderChange = { ms -> updateSeriesAudioOffset(ms, persist = false) },
            onSliderFinished = { viewModel.setAudioOffsetMs(currentItem.id, localAudioOffsetMs) },
            onReset = {
              autoLeadMs = 0L
              updateSeriesAudioOffset(0L, persist = true)
              showToast("تمت إعادة التوقيت إلى 0.0 ث (الوضع التلقائي)")
            },
            onResyncFlush = { resyncAudioVideoNow(silent = false) },
            onClose = { showSyncBar = false },
          )
        }

        // Razor-thin gold scrubber bar.
        val sliderVal = if (scrubbing) {
          scrubFraction
        } else if (durationMs > 0L) {
          (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
          0f
        }
        Slider(
          value = sliderVal,
          onValueChange = {
            scrubbing = true
            scrubFraction = it
          },
          onValueChangeFinished = {
            if (durationMs > 0L) {
              val target = (scrubFraction * durationMs).toLong()
              syncMonitor.markSeekOrTransition()
              exoPlayer.seekTo(target)
              positionMs = target
            }
            scrubbing = false
          },
          colors = SliderDefaults.colors(
            thumbColor = GoldStrong,
            activeTrackColor = GoldPrimary,
            inactiveTrackColor = Color(0x44FFFFFF),
          ),
          modifier = Modifier
            .fillMaxWidth()
            .height(26.dp),
        )
      }
    }
    } // end if (!useDrivePreviewFallback)
  }

  // Episodes Bottom Sheet.
  if (showEpisodesSheet) {
    ModalBottomSheet(
      onDismissRequest = { showEpisodesSheet = false },
      sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
      containerColor = ObsidianSurface,
      contentColor = TextPrimary,
    ) {
      EpisodesSheetContent(
        episodes = episodes,
        activeEpisode = activeEpisode,
        isExact = epExact,
        onSelectEpisode = { ep ->
          syncMonitor.markSeekOrTransition()
          exoPlayer.seekTo(ep.startMs)
          exoPlayer.play()
          showResumePromptMs = 0L
          showEpisodesSheet = false
        },
        onApplyCustomCount = { count ->
          viewModel.setEpisodeOverride(currentItem.id, count)
        },
      )
    }
  }

  // Related Series & Extra Options Bottom Sheet.
  if (showMoreSheet) {
    val related = remember(currentItem.id) { viewModel.getRelatedSeries(currentItem) }
    ModalBottomSheet(
      onDismissRequest = { showMoreSheet = false },
      sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
      containerColor = ObsidianSurface,
      contentColor = TextPrimary,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 8.dp)
          .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // Audio/Video Sync & Decoder Settings Panel (solves High@L5.1 16-ref hardware drift).
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = ObsidianElevated,
          border = BorderStroke(1.dp, BorderGold),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("مزامنة الصوت والصورة", style = MaterialTheme.typography.titleMedium, color = GoldStrong)
                val activeCodecLabel = when {
                  syncDiagnostics.decoderName.isBlank() -> "جارٍ تحديد المعالج…"
                  syncDiagnostics.isFfmpegDecoder -> "محرك FFmpeg NEON (${syncDiagnostics.decoderName})"
                  syncDiagnostics.isSoftwareDecoder -> "معالج برمجي (${syncDiagnostics.decoderName})"
                  else -> "هاردوير HW (${syncDiagnostics.decoderName})"
                }
                val streamHint = if (syncDiagnostics.isHighLevel50Plus) " • H.264 L5" else ""
                val autoHint = if (syncDiagnostics.autoLeadMs > 0L) {
                  " • تصحيح تلقائي ${SyncOffsetVideoRenderer.formatOffsetArabic(syncDiagnostics.autoLeadMs)}"
                } else {
                  " • مزامنة تلقائية نشطة"
                }
                Text(
                  text = "$activeCodecLabel$streamHint$autoHint",
                  color = TextMuted,
                  fontSize = 11.sp,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              OutlinedButton(
                onClick = {
                  showMoreSheet = false
                  showSyncBar = true
                },
                border = BorderStroke(1.dp, BorderGold),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
              ) {
                Text(
                  text = if (localAudioOffsetMs != 0L) {
                    "توقيت ${SyncOffsetVideoRenderer.formatOffsetArabic(localAudioOffsetMs)}"
                  } else {
                    "ضبط التوقيت"
                  },
                  color = GoldStrong,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              for (mode in DecoderMode.entries) {
                val selected = uiState.decoderMode == mode
                Surface(
                  onClick = {
                    if (!selected) {
                      pendingSeekAfterReloadMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                      sessionDecoderOverride = SessionDecoderOverride.NONE
                      if (mode == DecoderMode.HARDWARE) {
                        CinemaExoPlayerFactory.sessionPreferFfmpeg = false
                      } else if (mode == DecoderMode.FFMPEG) {
                        CinemaExoPlayerFactory.sessionPreferFfmpeg = true
                      }
                      viewModel.setDecoderMode(mode)
                      showToast("تم اختيار: ${mode.label}")
                      showMoreSheet = false
                    }
                  },
                  shape = RoundedCornerShape(10.dp),
                  color = if (selected) GoldPrimary else ObsidianSurface,
                  border = BorderStroke(1.dp, if (selected) GoldStrong else BorderSubtle),
                  modifier = Modifier.weight(1f),
                ) {
                  Text(
                    text = mode.label,
                    color = if (selected) GoldInk else TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                  )
                }
              }
            }
          }
        }

        Text("مسلسلات مشابهة", style = MaterialTheme.typography.titleMedium, color = GoldStrong)
        LazyVerticalGrid(
          columns = GridCells.Fixed(3),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 360.dp),
        ) {
          items(related, key = { it.id }, contentType = { "related_card" }) { rel ->
            Column(
              modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(ObsidianElevated)
                .clickable {
                  showMoreSheet = false
                  val idx = playlist.indexOfFirst { it.id == rel.id }
                  if (idx >= 0) {
                    scope.launch { pagerState.scrollToPage(idx) }
                  }
                },
            ) {
              AsyncImage(
                model = CinemaApi.posterUrl(rel.id, 320),
                contentDescription = rel.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                  .fillMaxWidth()
                  .aspectRatio(3f / 5f),
              )
              Text(
                text = rel.title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                modifier = Modifier.padding(6.dp),
              )
            }
          }
        }
        Spacer(Modifier.height(8.dp))
      }
    }
  }
}

@Composable
private fun EpisodesSheetContent(
  episodes: List<EpisodeSlot>,
  activeEpisode: Int,
  isExact: Boolean,
  onSelectEpisode: (EpisodeSlot) -> Unit,
  onApplyCustomCount: (Int) -> Unit,
) {
  var customCountText by remember(episodes.size) { mutableStateOf(episodes.size.toString()) }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp)
      .navigationBarsPadding(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text("اختيار الحلقة", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
        Text(
          text = if (isExact) {
            "${episodes.size} حلقة — اضغط على أي حلقة للانتقال إليها فورًا."
          } else {
            "تقسيم ذكي (${episodes.size} جزء) — يمكنك تعديل العدد أدناه."
          },
          color = TextMuted,
          fontSize = 12.sp,
        )
      }
    }

    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = customCountText,
        onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) customCountText = it },
        label = { Text("عدد الحلقات", fontSize = 12.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.width(120.dp),
      )
      OutlinedButton(
        onClick = {
          val n = customCountText.toIntOrNull()
          if (n != null && n in 1..300) onApplyCustomCount(n)
        },
        border = BorderStroke(1.dp, BorderGold),
      ) {
        Text("تطبيق", color = GoldStrong, fontWeight = FontWeight.Bold)
      }
    }

    LazyVerticalGrid(
      columns = GridCells.Adaptive(minSize = 72.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      contentPadding = PaddingValues(bottom = 18.dp),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 360.dp),
    ) {
      items(episodes, key = { it.number }, contentType = { "ep_tile" }) { ep ->
        val isActive = ep.number == activeEpisode
        val isWatched = ep.number < activeEpisode
        Surface(
          onClick = { onSelectEpisode(ep) },
          shape = RoundedCornerShape(10.dp),
          color = when {
            isActive -> GoldPrimary
            isWatched -> Color(0x1E2EC4B6)
            else -> ObsidianElevated
          },
          border = BorderStroke(
            1.dp,
            when {
              isActive -> GoldStrong
              isWatched -> Color(0x662EC4B6)
              else -> BorderSubtle
            },
          ),
        ) {
          Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = "${ep.number}",
              color = if (isActive) GoldInk else TextPrimary,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 14.sp,
            )
            Text(
              text = if (ep.endMs > 0L) ArabicTextUtils.formatTimeMs(ep.startMs) else "حلقة",
              color = if (isActive) Color(0xCC1A1304) else TextMuted,
              fontSize = 10.sp,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun HudChipButton(
  icon: ImageVector,
  label: String?,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    color = Color(0xAD0A0D14),
    border = BorderStroke(1.dp, Color(0x38FFFFFF)),
    shape = RoundedCornerShape(999.dp),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = if (label != null) 10.dp else 8.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(16.dp))
      if (label != null) {
        Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
private fun ShortsRailButton(
  icon: ImageVector,
  label: String,
  activeTint: Color? = null,
  iconTintWhenActive: Color = Color.White,
  onClick: () -> Unit,
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(3.dp),
    modifier = Modifier.clickable(onClick = onClick),
  ) {
    Box(
      modifier = Modifier
        .size(44.dp)
        .clip(CircleShape)
        .background(activeTint ?: Color(0xC4141924)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = if (activeTint != null) iconTintWhenActive else Color.White,
        modifier = Modifier.size(22.dp),
      )
    }
    Text(
      text = label,
      color = Color(0xF2F3F5FA),
      fontSize = 10.sp,
      fontWeight = FontWeight.Bold,
    )
  }
}

@Composable
private fun LiveAudioSyncCard(
  offsetMs: Long,
  autoLeadMs: Long,
  onStepMs: (Long) -> Unit,
  onSliderChange: (Long) -> Unit,
  onSliderFinished: () -> Unit,
  onReset: () -> Unit,
  onResyncFlush: () -> Unit,
  onClose: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = Color(0xE60B0E16),
    border = BorderStroke(1.dp, BorderGold),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          val autoTag = if (autoLeadMs > 0L) {
            " • تلقائي ${SyncOffsetVideoRenderer.formatOffsetArabic(autoLeadMs)}"
          } else {
            " • تلقائي نشط ✓"
          }
          Text(
            text = "تزامن الصوت (${SyncOffsetVideoRenderer.formatOffsetArabic(offsetMs)})$autoTag",
            color = GoldStrong,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
          )
          Text(
            text = "المزامنة التلقائية شغالة دائماً — ويمكنك الضبط اليدوي لو الملف نفسه فيه فرق مدمج",
            color = TextMuted,
            fontSize = 10.sp,
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          QuickChip("إنعاش") { onResyncFlush() }
          QuickChip("تم", highlighted = true) { onClose() }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        SyncStepButton("-0.5ث", Modifier.weight(1f)) { onStepMs(-500L) }
        SyncStepButton("-0.1ث", Modifier.weight(1f)) { onStepMs(-100L) }
        Surface(
          onClick = onReset,
          shape = RoundedCornerShape(9.dp),
          color = if (offsetMs == 0L) ObsidianSurfaceHigh else GoldPrimary,
          border = BorderStroke(1.dp, if (offsetMs == 0L) BorderSubtle else GoldStrong),
          modifier = Modifier.weight(1.1f),
        ) {
          Text(
            text = if (offsetMs == 0L) "0.0 ث" else "تصفير",
            color = if (offsetMs == 0L) TextMuted else GoldInk,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 7.dp),
          )
        }
        SyncStepButton("+0.1ث", Modifier.weight(1f), accent = true) { onStepMs(100L) }
        SyncStepButton("+0.5ث", Modifier.weight(1f), accent = true) { onStepMs(500L) }
      }

      Slider(
        value = offsetMs.toFloat(),
        onValueChange = { onSliderChange(it.roundToLong()) },
        onValueChangeFinished = onSliderFinished,
        valueRange = SyncOffsetVideoRenderer.MIN_OFFSET_MS.toFloat()..SyncOffsetVideoRenderer.MAX_OFFSET_MS.toFloat(),
        colors = SliderDefaults.colors(
          thumbColor = GoldStrong,
          activeTrackColor = GoldPrimary,
          inactiveTrackColor = Color(0x44FFFFFF),
        ),
        modifier = Modifier
          .fillMaxWidth()
          .height(24.dp),
      )
    }
  }
}

@Composable
private fun SyncStepButton(
  label: String,
  modifier: Modifier = Modifier,
  accent: Boolean = false,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(9.dp),
    color = if (accent) Color(0x2EE6B84C) else ObsidianElevated,
    border = BorderStroke(1.dp, if (accent) BorderGold else BorderSubtle),
    modifier = modifier,
  ) {
    Text(
      text = label,
      color = if (accent) GoldStrong else TextPrimary,
      fontSize = 11.sp,
      fontWeight = FontWeight.ExtraBold,
      textAlign = TextAlign.Center,
      modifier = Modifier.padding(vertical = 7.dp),
    )
  }
}

@Composable
private fun QuickChip(label: String, highlighted: Boolean = false, onClick: () -> Unit) {
  Surface(
    onClick = onClick,
    color = if (highlighted) GoldPrimary else Color(0xBA0C1018),
    border = BorderStroke(1.dp, if (highlighted) GoldStrong else Color(0x33FFFFFF)),
    shape = RoundedCornerShape(999.dp),
  ) {
    Text(
      text = label,
      color = if (highlighted) GoldInk else Color.White,
      fontSize = 11.sp,
      fontWeight = if (highlighted) FontWeight.ExtraBold else FontWeight.Bold,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
  }
}

private fun isAllowedDrivePreviewHost(host: String?): Boolean {
  val h = host?.lowercase() ?: return false
  return h == "drive.google.com" ||
    h == "docs.google.com" ||
    h == "youtube.googleapis.com" ||
    h == "www.youtube.com" ||
    h == "www.youtube-nocookie.com" ||
    h.endsWith(".google.com") ||
    h.endsWith(".googleusercontent.com") ||
    h.endsWith(".googlevideo.com") ||
    h.endsWith(".gstatic.com") ||
    h.endsWith(".googleapis.com")
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun DrivePreviewFallbackOverlay(
  item: SeriesItem,
  isFavorite: Boolean,
  hasMultiple: Boolean,
  onClose: () -> Unit,
  onRetryDirect: () -> Unit,
  onPrev: () -> Unit,
  onNext: () -> Unit,
  onToggleFavorite: () -> Unit,
  onShare: () -> Unit,
) {
  val lifecycleOwner = LocalLifecycleOwner.current
  val previewUrl = remember(item.id) { CinemaApi.drivePreviewUrl(item.id) }
  var webViewRef by remember(item.id) { mutableStateOf<WebView?>(null) }

  DisposableEffect(lifecycleOwner, webViewRef) {
    val obs = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_PAUSE -> webViewRef?.onPause()
        Lifecycle.Event.ON_RESUME -> webViewRef?.onResume()
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(obs)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(obs)
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black),
  ) {
    // Sleek top bar above the Drive video frame so Drive's player buttons are never occluded.
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .background(Color(0xF5090B10))
        .statusBarsPadding()
        .padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      IconButton(
        onClick = onClose,
        modifier = Modifier
          .size(38.dp)
          .clip(CircleShape)
          .background(Color(0x26FFFFFF)),
      ) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "رجوع", tint = Color.White)
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = item.title,
          color = Color.White,
          fontSize = 14.sp,
          fontWeight = FontWeight.ExtraBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "مشغّل Drive التلقائي • حد التحميل المؤقت",
          color = GoldStrong,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
        )
      }
      Surface(
        onClick = onRetryDirect,
        color = Color(0x26E6B84C),
        border = BorderStroke(1.dp, BorderGold),
        shape = RoundedCornerShape(999.dp),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(Icons.Rounded.Refresh, contentDescription = null, tint = GoldStrong, modifier = Modifier.size(14.dp))
          Text("المباشر", color = GoldStrong, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
        }
      }
    }

    // In-app Google Drive official preview player (keyed by item.id so audio always resets cleanly on swipe).
    key(item.id) {
      AndroidView(
        factory = { ctx ->
          WebView(ctx).apply {
            layoutParams = ViewGroup.LayoutParams(
              ViewGroup.LayoutParams.MATCH_PARENT,
              ViewGroup.LayoutParams.MATCH_PARENT,
            )
            setBackgroundColor(AndroidColor.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.setSupportMultipleWindows(false)
            runCatching { CookieManager.getInstance().setAcceptThirdPartyCookies(this, true) }
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
              override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val u = request?.url ?: return true
                if (u.scheme == "https" && isAllowedDrivePreviewHost(u.host)) return false
                return true
              }
            }
            webViewRef = this
            loadUrl(previewUrl)
          }
        },
        onRelease = { view ->
          if (webViewRef === view) webViewRef = null
          runCatching {
            view.onPause()
            view.stopLoading()
            view.loadUrl("about:blank")
            view.destroy()
          }
        },
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f),
      )
    }

    // Compact bottom action bar for effortless series switching, favorites, and sharing.
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .background(Color(0xF5090B10))
        .navigationBarsPadding()
        .padding(horizontal = 12.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.SpaceEvenly,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (hasMultiple) {
        QuickChip("↑ السابق") { onPrev() }
        QuickChip("↓ التالي", highlighted = true) { onNext() }
      }
      QuickChip(if (isFavorite) "♥ مفضلة" else "♡ مفضلة", highlighted = isFavorite) { onToggleFavorite() }
      QuickChip("مشاركة") { onShare() }
    }
  }
}
