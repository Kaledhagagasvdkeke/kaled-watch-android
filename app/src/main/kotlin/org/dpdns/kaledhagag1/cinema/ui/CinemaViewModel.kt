package org.dpdns.kaledhagag1.cinema.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.dpdns.kaledhagag1.cinema.data.ArabicTextUtils
import org.dpdns.kaledhagag1.cinema.data.CatalogCounts
import org.dpdns.kaledhagag1.cinema.data.CategoryTab
import org.dpdns.kaledhagag1.cinema.data.CinemaApi
import org.dpdns.kaledhagag1.cinema.data.GenreFilter
import org.dpdns.kaledhagag1.cinema.data.SeriesItem
import org.dpdns.kaledhagag1.cinema.data.SortOption
import org.dpdns.kaledhagag1.cinema.data.UserPrefsRepository
import org.dpdns.kaledhagag1.cinema.data.WatchProgress
import org.dpdns.kaledhagag1.cinema.player.DecoderMode

data class CinemaUiState(
  val isLoading: Boolean = true,
  val isRefreshing: Boolean = false,
  val errorMessage: String? = null,
  val allItems: List<SeriesItem> = emptyList(),
  val filteredItems: List<SeriesItem> = emptyList(),
  val continueWatching: List<SeriesItem> = emptyList(),
  val heroItem: SeriesItem? = null,
  val counts: CatalogCounts = CatalogCounts(),
  val selectedTab: CategoryTab = CategoryTab.ALL,
  val selectedGenre: GenreFilter = GenreFilter.ALL,
  val sortOption: SortOption = SortOption.RECENT,
  val searchQuery: String = "",
  val favorites: Set<String> = emptySet(),
  val history: Map<String, WatchProgress> = emptyMap(),
  val episodeOverrides: Map<String, Int> = emptyMap(),
  val audioOffsetsMs: Map<String, Long> = emptyMap(),
  val decoderMode: DecoderMode = DecoderMode.AUTO,
  val catalogSource: String = "",
)

class CinemaViewModel(
  private val api: CinemaApi,
  private val prefs: UserPrefsRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(CinemaUiState())
  val uiState: StateFlow<CinemaUiState> = _uiState.asStateFlow()

  private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
  val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

  private var rawItems: List<SeriesItem> = emptyList()
  private var normalizedIndex: Map<String, String> = emptyMap()
  private var itemById: Map<String, SeriesItem> = emptyMap()

  init {
    observeUserPrefs()
    bootstrapCatalog()
    startAutoSyncLoop()
  }

  private fun observeUserPrefs() {
    viewModelScope.launch {
      combine(
        prefs.favorites,
        prefs.watchHistory,
        prefs.episodeOverrides,
        prefs.decoderMode,
        prefs.audioOffsetsMs,
      ) { favs, hist, eps, dec, offsets ->
        PrefsSnapshot(favs, hist, eps, dec, offsets)
      }.collect { snap ->
        _uiState.update {
          it.copy(
            favorites = snap.favs,
            history = snap.hist,
            episodeOverrides = snap.eps,
            decoderMode = snap.dec,
            audioOffsetsMs = snap.offsets,
          )
        }
        recomputeDerivedLists()
      }
    }
  }

  private data class PrefsSnapshot(
    val favs: Set<String>,
    val hist: Map<String, WatchProgress>,
    val eps: Map<String, Int>,
    val dec: DecoderMode,
    val offsets: Map<String, Long>,
  )

  private fun bootstrapCatalog() {
    viewModelScope.launch {
      // 1. Instant paint from local disk cache if available.
      val cached = api.readCachedCatalog()
      if (cached != null && cached.items.isNotEmpty()) {
        ingestItems(cached.items, cached.counts, "cache", notifyAdded = false)
      }
      // 2. Always fetch fresh live catalog from Cloudflare Worker.
      refreshCatalog(forceRefresh = false, silent = cached != null)
    }
  }

  private fun startAutoSyncLoop() {
    viewModelScope.launch {
      while (isActive) {
        delay(20_000L)
        refreshCatalog(forceRefresh = false, silent = true)
      }
    }
  }

  fun refreshCatalog(forceRefresh: Boolean = true, silent: Boolean = false) {
    viewModelScope.launch {
      if (!silent) {
        _uiState.update {
          it.copy(
            isRefreshing = rawItems.isNotEmpty(),
            isLoading = rawItems.isEmpty(),
            errorMessage = null,
          )
        }
      }
      try {
        val (catalog, source) = api.fetchCatalog(forceRefresh = forceRefresh)
        // Guard against downgrading an already-loaded live catalog to a smaller snapshot.
        if (rawItems.isNotEmpty() && (source == "snapshot" || source == "fallback") && catalog.items.size < rawItems.size) {
          _uiState.update { it.copy(isLoading = false, isRefreshing = false) }
          return@launch
        }
        val added = ingestItems(catalog.items, catalog.counts, source, notifyAdded = !silent || rawItems.isNotEmpty())
        if (!silent && forceRefresh) {
          if (added > 0) {
            _toastEvents.tryEmit("تمت إضافة $added مسلسل جديد!")
          } else {
            _toastEvents.tryEmit("المكتبة محدّثة (${catalog.items.size} مسلسل)")
          }
        }
      } catch (_: Throwable) {
        _uiState.update {
          it.copy(
            isLoading = false,
            isRefreshing = false,
            errorMessage = if (rawItems.isEmpty()) "تعذر الاتصال بالمكتبة. تحقق من الإنترنت وحاول مجددًا." else null,
          )
        }
        if (!silent && rawItems.isNotEmpty()) {
          _toastEvents.tryEmit("تعذر التحديث الآن — يتم عرض القائمة المحفوظة")
        }
      }
    }
  }

  private suspend fun ingestItems(
    items: List<SeriesItem>,
    counts: CatalogCounts,
    source: String,
    notifyAdded: Boolean,
  ): Int {
    val prevIds = itemById.keys.toSet()
    val added = if (prevIds.isNotEmpty()) items.count { it.id !in prevIds } else 0
    if (prevIds.isNotEmpty() && added == 0 && items.size == rawItems.size) {
      _uiState.update { it.copy(isLoading = false, isRefreshing = false, catalogSource = source) }
      return 0
    }
    val (normMap, byIdMap) = withContext(Dispatchers.Default) {
      items.associate { it.id to ArabicTextUtils.normalizeArabic(it.title) } to items.associateBy { it.id }
    }
    rawItems = items
    normalizedIndex = normMap
    itemById = byIdMap
    val nextHero = _uiState.value.heroItem?.takeIf { it.id in byIdMap } ?: pickHeroCandidate(items)
    _uiState.update {
      it.copy(
        isLoading = false,
        isRefreshing = false,
        errorMessage = null,
        allItems = items,
        counts = counts,
        heroItem = nextHero,
        catalogSource = source,
      )
    }
    recomputeDerivedLists()
    if (notifyAdded && added > 0 && prevIds.isNotEmpty()) {
      _toastEvents.tryEmit("تمت إضافة $added مسلسل جديد الآن!")
    }
    return added
  }

  private fun pickHeroCandidate(items: List<SeriesItem>, random: Boolean = false): SeriesItem? {
    if (items.isEmpty()) return null
    val preferred = items.filter { it.hasSubtitle || (it.episodes ?: 0) >= 30 }.ifEmpty { items }
    return if (random) preferred.random() else preferred.first()
  }

  fun pickRandomHero() {
    val currentId = _uiState.value.heroItem?.id
    val pool = rawItems.filter { it.id != currentId }.ifEmpty { rawItems }
    val next = pickHeroCandidate(pool, random = true) ?: return
    _uiState.update { it.copy(heroItem = next) }
  }

  fun selectTab(tab: CategoryTab) {
    _uiState.update { it.copy(selectedTab = tab) }
    recomputeDerivedLists()
  }

  fun selectGenre(genre: GenreFilter) {
    _uiState.update { it.copy(selectedGenre = genre) }
    recomputeDerivedLists()
  }

  fun selectSort(sort: SortOption) {
    _uiState.update { it.copy(sortOption = sort) }
    recomputeDerivedLists()
  }

  fun updateSearch(query: String) {
    _uiState.update { it.copy(searchQuery = query) }
    recomputeDerivedLists()
  }

  fun resetFilters() {
    _uiState.update {
      it.copy(
        selectedTab = CategoryTab.ALL,
        selectedGenre = GenreFilter.ALL,
        searchQuery = "",
      )
    }
    recomputeDerivedLists()
  }

  fun toggleFavorite(seriesId: String) {
    viewModelScope.launch {
      val added = prefs.toggleFavorite(seriesId)
      _toastEvents.tryEmit(if (added) "أُضيف إلى المفضلة" else "أُزيل من المفضلة")
    }
  }

  fun saveProgress(seriesId: String, positionMs: Long, durationMs: Long) {
    viewModelScope.launch {
      prefs.saveWatchProgress(seriesId, positionMs, durationMs)
    }
  }

  fun clearHistory() {
    viewModelScope.launch {
      prefs.clearWatchHistory()
      _toastEvents.tryEmit("تم مسح سجل المشاهدة")
    }
  }

  fun setEpisodeOverride(seriesId: String, count: Int) {
    viewModelScope.launch {
      prefs.setEpisodeOverride(seriesId, count)
      _toastEvents.tryEmit("تم تقسيم المسلسل إلى $count حلقة")
    }
  }

  fun setDecoderMode(mode: DecoderMode) {
    viewModelScope.launch {
      prefs.setDecoderMode(mode)
      _toastEvents.tryEmit("وضع معالجة الفيديو: ${mode.label}")
    }
  }

  fun setAudioOffsetMs(seriesId: String, offsetMs: Long) {
    viewModelScope.launch {
      prefs.setAudioOffsetMs(seriesId, offsetMs)
    }
  }

  fun getSeriesById(id: String): SeriesItem? = itemById[id]

  fun getShortsPlaylist(startId: String): Pair<List<SeriesItem>, Int> {
    val filtered = _uiState.value.filteredItems
    val pool = if (filtered.any { it.id == startId }) filtered else rawItems
    val idx = pool.indexOfFirst { it.id == startId }.coerceAtLeast(0)
    return pool to idx
  }

  fun getRelatedSeries(item: SeriesItem, limit: Int = 9): List<SeriesItem> {
    return rawItems.asSequence()
      .filter { it.id != item.id && it.category == item.category }
      .sortedByDescending { candidate ->
        var score = 0
        for (ch in item.genres) if (candidate.genres.contains(ch)) score += 2
        if (candidate.hasSubtitle && item.hasSubtitle) score += 1
        score
      }
      .take(limit)
      .toList()
  }

  private fun recomputeDerivedLists() {
    val snap = _uiState.value
    val source = rawItems
    val normMap = normalizedIndex
    viewModelScope.launch {
      val (filtered, cont) = withContext(Dispatchers.Default) {
        val normQuery = ArabicTextUtils.normalizeArabic(snap.searchQuery)
        val tokens = normQuery.split(' ').filter { it.isNotBlank() }

        val list = source.filter { item ->
          when (snap.selectedTab) {
            CategoryTab.DUB -> item.category == "dub"
            CategoryTab.SUB -> item.category == "sub"
            CategoryTab.FAV -> item.id in snap.favorites
            CategoryTab.ALL -> true
          } && when (snap.selectedGenre) {
            GenreFilter.ALL -> true
            GenreFilter.VTT -> item.hasSubtitle
            else -> item.genres.contains(snap.selectedGenre.code)
          } && (tokens.isEmpty() || run {
            val hay = normMap[item.id] ?: item.title
            tokens.all { hay.contains(it) }
          })
        }

        val sorted = when (snap.sortOption) {
          SortOption.RECENT -> list
          SortOption.ALPHA -> list.sortedBy { it.title }
          SortOption.EPISODES -> list.sortedByDescending { it.episodes ?: 0 }
          SortOption.SIZE -> list.sortedByDescending { it.sizeBytes ?: 0L }
        }

        val continueList = snap.history.entries
          .sortedByDescending { it.value.updatedAt }
          .mapNotNull { itemById[it.key] }
          .take(15)

        sorted to continueList
      }
      _uiState.update { it.copy(filteredItems = filtered, continueWatching = cont) }
    }
  }

  class Factory(
    private val api: CinemaApi,
    private val prefs: UserPrefsRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return CinemaViewModel(api, prefs) as T
    }
  }
}
