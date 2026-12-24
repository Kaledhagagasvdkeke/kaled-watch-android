package org.dpdns.kaledhagag1.cinema.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import org.dpdns.kaledhagag1.cinema.data.ArabicTextUtils
import org.dpdns.kaledhagag1.cinema.data.CategoryTab
import org.dpdns.kaledhagag1.cinema.data.CinemaApi
import org.dpdns.kaledhagag1.cinema.data.GenreFilter
import org.dpdns.kaledhagag1.cinema.data.SeriesItem
import org.dpdns.kaledhagag1.cinema.data.SortOption
import org.dpdns.kaledhagag1.cinema.data.WatchProgress
import org.dpdns.kaledhagag1.cinema.ui.CinemaUiState
import org.dpdns.kaledhagag1.cinema.ui.CinemaViewModel
import org.dpdns.kaledhagag1.cinema.ui.theme.BorderGold
import org.dpdns.kaledhagag1.cinema.ui.theme.BorderSubtle
import org.dpdns.kaledhagag1.cinema.ui.theme.DubRed
import org.dpdns.kaledhagag1.cinema.ui.theme.GoldInk
import org.dpdns.kaledhagag1.cinema.ui.theme.GoldPrimary
import org.dpdns.kaledhagag1.cinema.ui.theme.GoldStrong
import org.dpdns.kaledhagag1.cinema.ui.theme.ObsidianBg
import org.dpdns.kaledhagag1.cinema.ui.theme.ObsidianElevated
import org.dpdns.kaledhagag1.cinema.ui.theme.ObsidianSurface
import org.dpdns.kaledhagag1.cinema.ui.theme.ObsidianSurfaceHigh
import org.dpdns.kaledhagag1.cinema.ui.theme.SubTeal
import org.dpdns.kaledhagag1.cinema.ui.theme.TextMuted
import org.dpdns.kaledhagag1.cinema.ui.theme.TextPrimary

@Composable
fun HomeScreen(
  viewModel: CinemaViewModel,
  onOpenSeries: (String) -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(viewModel) {
    viewModel.toastEvents.collect { msg ->
      snackbarHostState.showSnackbar(msg)
    }
  }

  HomeScreenContent(
    state = state,
    snackbarHostState = snackbarHostState,
    onOpenSeries = onOpenSeries,
    onRefresh = { viewModel.refreshCatalog(forceRefresh = true, silent = false) },
    onSelectTab = viewModel::selectTab,
    onSelectGenre = viewModel::selectGenre,
    onSelectSort = viewModel::selectSort,
    onSearchChange = viewModel::updateSearch,
    onResetFilters = viewModel::resetFilters,
    onToggleFavorite = viewModel::toggleFavorite,
    onRandomHero = viewModel::pickRandomHero,
    onClearHistory = viewModel::clearHistory,
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreenContent(
  state: CinemaUiState,
  snackbarHostState: SnackbarHostState,
  onOpenSeries: (String) -> Unit,
  onRefresh: () -> Unit,
  onSelectTab: (CategoryTab) -> Unit,
  onSelectGenre: (GenreFilter) -> Unit,
  onSelectSort: (SortOption) -> Unit,
  onSearchChange: (String) -> Unit,
  onResetFilters: () -> Unit,
  onToggleFavorite: (String) -> Unit,
  onRandomHero: () -> Unit,
  onClearHistory: () -> Unit,
) {
  var sortMenuExpanded by remember { mutableStateOf(false) }

  Scaffold(
    containerColor = ObsidianBg,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      CinemaTopHeader(
        totalCount = state.allItems.size,
        searchQuery = state.searchQuery,
        isRefreshing = state.isRefreshing,
        onSearchChange = onSearchChange,
        onRefresh = onRefresh,
      )
    },
    bottomBar = {
      NavigationBar(
        containerColor = ObsidianElevated,
        tonalElevation = 0.dp,
        modifier = Modifier.navigationBarsPadding(),
      ) {
        for (tab in CategoryTab.entries) {
          val selected = state.selectedTab == tab
          val icon = when (tab) {
            CategoryTab.ALL -> Icons.Rounded.Home
            CategoryTab.DUB -> Icons.Rounded.Movie
            CategoryTab.SUB -> Icons.Rounded.Subtitles
            CategoryTab.FAV -> Icons.Filled.Favorite
          }
          val badgeCount = when (tab) {
            CategoryTab.ALL -> state.allItems.size
            CategoryTab.DUB -> state.counts.dub
            CategoryTab.SUB -> state.counts.sub
            CategoryTab.FAV -> state.favorites.size
          }
          NavigationBarItem(
            selected = selected,
            onClick = { onSelectTab(tab) },
            icon = { Icon(icon, contentDescription = tab.label) },
            label = {
              Text(
                text = if (badgeCount > 0) "${tab.label} ($badgeCount)" else tab.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
              )
            },
            colors = NavigationBarItemDefaults.colors(
              selectedIconColor = GoldStrong,
              selectedTextColor = GoldStrong,
              indicatorColor = Color(0x2EE6B84C),
              unselectedIconColor = TextMuted,
              unselectedTextColor = TextMuted,
            ),
          )
        }
      }
    },
  ) { innerPadding ->
    if (state.isLoading && state.allItems.isEmpty()) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
        contentAlignment = Alignment.Center,
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          CircularProgressIndicator(color = GoldPrimary)
          Text("جارٍ تحميل مكتبة سينما خالد…", color = TextMuted)
        }
      }
      return@Scaffold
    }

    if (state.errorMessage != null && state.allItems.isEmpty()) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .padding(24.dp),
        contentAlignment = Alignment.Center,
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Text(
            text = state.errorMessage,
            color = TextPrimary,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium,
          )
          Button(
            onClick = onRefresh,
            colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = GoldInk),
          ) {
            Text("إعادة المحاولة")
          }
        }
      }
      return@Scaffold
    }

    PullToRefreshBox(
      isRefreshing = state.isRefreshing,
      onRefresh = onRefresh,
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      val showHeroAndContinue =
        state.selectedTab == CategoryTab.ALL && state.searchQuery.isBlank() && state.selectedGenre == GenreFilter.ALL

      LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 152.dp),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
      ) {
        // 1. Featured Hero Spotlight
        if (showHeroAndContinue && state.heroItem != null) {
          item(key = "hero_spotlight", span = { GridItemSpan(maxLineSpan) }, contentType = "hero") {
            HeroSpotlightCard(
              item = state.heroItem,
              isFavorite = state.heroItem.id in state.favorites,
              onPlay = { onOpenSeries(state.heroItem.id) },
              onToggleFavorite = { onToggleFavorite(state.heroItem.id) },
              onRandom = onRandomHero,
            )
          }
        }

        // 2. Continue Watching horizontal row
        if (showHeroAndContinue && state.continueWatching.isNotEmpty()) {
          item(key = "continue_watching", span = { GridItemSpan(maxLineSpan) }, contentType = "continue") {
            ContinueWatchingRow(
              items = state.continueWatching,
              history = state.history,
              onOpen = onOpenSeries,
              onClear = onClearHistory,
            )
          }
        }

        // 3. Genre chips row
        item(key = "genre_chips", span = { GridItemSpan(maxLineSpan) }, contentType = "genres") {
          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 2.dp),
          ) {
            items(GenreFilter.entries, key = { it.code }, contentType = { "genre_chip" }) { genre ->
              val active = state.selectedGenre == genre
              FilterChip(
                selected = active,
                onClick = { onSelectGenre(genre) },
                label = {
                  Text(
                    text = genre.label,
                    fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                  )
                },
                colors = FilterChipDefaults.filterChipColors(
                  containerColor = ObsidianElevated,
                  labelColor = TextMuted,
                  selectedContainerColor = Color(0x28E6B84C),
                  selectedLabelColor = GoldStrong,
                ),
                border = FilterChipDefaults.filterChipBorder(
                  enabled = true,
                  selected = active,
                  borderColor = BorderSubtle,
                  selectedBorderColor = BorderGold,
                ),
              )
            }
          }
        }

        // 4. Result count + Sort dropdown
        item(key = "result_bar", span = { GridItemSpan(maxLineSpan) }, contentType = "result_bar") {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "عرض ${state.filteredItems.size} مسلسل",
              color = TextMuted,
              style = MaterialTheme.typography.bodyMedium,
            )
            Box {
              OutlinedButton(
                onClick = { sortMenuExpanded = true },
                border = BorderStroke(1.dp, BorderSubtle),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(10.dp),
              ) {
                Icon(
                  Icons.AutoMirrored.Rounded.Sort,
                  contentDescription = null,
                  tint = GoldStrong,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(state.sortOption.label, color = TextPrimary, fontSize = 12.sp)
              }
              DropdownMenu(
                expanded = sortMenuExpanded,
                onDismissRequest = { sortMenuExpanded = false },
                containerColor = ObsidianSurfaceHigh,
              ) {
                for (opt in SortOption.entries) {
                  DropdownMenuItem(
                    text = {
                      Text(
                        text = opt.label,
                        color = if (opt == state.sortOption) GoldStrong else TextPrimary,
                        fontWeight = if (opt == state.sortOption) FontWeight.Bold else FontWeight.Normal,
                      )
                    },
                    onClick = {
                      sortMenuExpanded = false
                      onSelectSort(opt)
                    },
                  )
                }
              }
            }
          }
        }

        // 5. Empty state or Series Poster Cards
        if (state.filteredItems.isEmpty()) {
          item(key = "empty_state", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = ObsidianSurface,
              border = BorderStroke(1.dp, BorderSubtle),
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            ) {
              Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Text(
                  text = if (state.selectedTab == CategoryTab.FAV) "المفضلة فارغة حالياً" else "لا توجد نتائج مطابقة",
                  style = MaterialTheme.typography.titleMedium,
                  color = TextPrimary,
                )
                Text(
                  text = if (state.selectedTab == CategoryTab.FAV) {
                    "اضغط على أيقونة القلب على أي مسلسل لحفظه هنا."
                  } else {
                    "جرّب تعديل كلمة البحث أو اختيار قسم آخر."
                  },
                  color = TextMuted,
                  textAlign = TextAlign.Center,
                )
                OutlinedButton(onClick = onResetFilters) {
                  Text("عرض كل المسلسلات", color = GoldStrong)
                }
              }
            }
          }
        } else {
          items(
            items = state.filteredItems,
            key = { it.id },
            contentType = { "series_card" },
          ) { item ->
            SeriesPosterCard(
              item = item,
              isFavorite = item.id in state.favorites,
              progress = state.history[item.id],
              onClick = { onOpenSeries(item.id) },
              onToggleFavorite = { onToggleFavorite(item.id) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun CinemaTopHeader(
  totalCount: Int,
  searchQuery: String,
  isRefreshing: Boolean,
  onSearchChange: (String) -> Unit,
  onRefresh: () -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .background(ObsidianElevated)
      .statusBarsPadding()
      .padding(horizontal = 14.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
          modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(Brush.linearGradient(listOf(GoldStrong, GoldPrimary))),
          contentAlignment = Alignment.Center,
        ) {
          Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = GoldInk, modifier = Modifier.size(24.dp))
        }
        Column {
          Text("سينما خالد", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
          Text(
            text = if (totalCount > 0) "$totalCount مسلسل • تحديث تلقائي" else "مسلسلات مدبلجة ومترجمة",
            color = TextMuted,
            fontSize = 11.sp,
          )
        }
      }
      IconButton(onClick = onRefresh, enabled = !isRefreshing) {
        if (isRefreshing) {
          CircularProgressIndicator(modifier = Modifier.size(20.dp), color = GoldPrimary, strokeWidth = 2.dp)
        } else {
          Icon(Icons.Rounded.Refresh, contentDescription = "تحديث المكتبة", tint = GoldStrong)
        }
      }
    }

    OutlinedTextField(
      value = searchQuery,
      onValueChange = onSearchChange,
      placeholder = { Text("ابحث عن أي مسلسل…", color = TextMuted, fontSize = 14.sp) },
      leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextMuted) },
      trailingIcon = {
        if (searchQuery.isNotEmpty()) {
          IconButton(onClick = { onSearchChange("") }) {
            Icon(Icons.Rounded.Close, contentDescription = "مسح البحث", tint = TextMuted)
          }
        }
      },
      singleLine = true,
      shape = RoundedCornerShape(12.dp),
      colors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = ObsidianSurface,
        unfocusedContainerColor = ObsidianSurface,
        focusedBorderColor = GoldPrimary,
        unfocusedBorderColor = BorderSubtle,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
      ),
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

@Composable
private fun HeroSpotlightCard(
  item: SeriesItem,
  isFavorite: Boolean,
  onPlay: () -> Unit,
  onToggleFavorite: () -> Unit,
  onRandom: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = ObsidianSurface,
    border = BorderStroke(1.dp, BorderGold),
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onPlay),
  ) {
    Row(
      modifier = Modifier
        .background(
          Brush.horizontalGradient(
            listOf(Color(0xFF191D2D), Color(0xFF121622), Color(0xFF1C1710)),
          ),
        )
        .padding(14.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          BadgePill("اختيار اليوم", GoldPrimary, GoldInk)
          BadgePill(
            text = if (item.isSubbed) "مترجم" else "مدبلج",
            bg = if (item.isSubbed) SubTeal else DubRed,
            fg = Color.White,
          )
        }
        Text(
          text = item.title,
          style = MaterialTheme.typography.titleLarge,
          color = TextPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        val metaParts = buildList {
          item.episodes?.let { add("$it حلقة") }
          val sz = ArabicTextUtils.formatSizeArabic(item.sizeBytes)
          if (sz.isNotEmpty()) add(sz)
          if (item.hasSubtitle) add("ترجمة عربية VTT")
        }
        if (metaParts.isNotEmpty()) {
          Text(metaParts.joinToString(" • "), color = TextMuted, fontSize = 12.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          Button(
            onClick = onPlay,
            colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = GoldInk),
            shape = RoundedCornerShape(11.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
          ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("شاهد الآن", fontWeight = FontWeight.ExtraBold)
          }
          IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier
              .size(38.dp)
              .clip(CircleShape)
              .background(if (isFavorite) DubRed else ObsidianSurfaceHigh),
          ) {
            Icon(
              imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
              contentDescription = "المفضلة",
              tint = Color.White,
              modifier = Modifier.size(18.dp),
            )
          }
          IconButton(
            onClick = onRandom,
            modifier = Modifier
              .size(38.dp)
              .clip(CircleShape)
              .background(ObsidianSurfaceHigh),
          ) {
            Icon(
              imageVector = Icons.Rounded.Shuffle,
              contentDescription = "اختيار عشوائي",
              tint = GoldStrong,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }

      Box(
        modifier = Modifier
          .width(96.dp)
          .aspectRatio(3f / 5f)
          .clip(RoundedCornerShape(12.dp))
          .background(ObsidianSurfaceHigh),
      ) {
        AsyncImage(
          model = CinemaApi.posterUrl(item.id, 480),
          contentDescription = item.title,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }
  }
}

@Composable
private fun ContinueWatchingRow(
  items: List<SeriesItem>,
  history: Map<String, WatchProgress>,
  onOpen: (String) -> Unit,
  onClear: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text("متابعة المشاهدة", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
      TextButton(onClick = onClear) {
        Text("مسح السجل", color = TextMuted, fontSize = 12.sp)
      }
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      items(items, key = { "cw_${it.id}" }, contentType = { "continue_card" }) { item ->
        val prog = history[item.id]
        Surface(
          shape = RoundedCornerShape(13.dp),
          color = ObsidianSurface,
          border = BorderStroke(1.dp, BorderSubtle),
          modifier = Modifier
            .width(118.dp)
            .clickable { onOpen(item.id) },
        ) {
          Column {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 5f)
                .background(ObsidianSurfaceHigh),
            ) {
              AsyncImage(
                model = CinemaApi.posterUrl(item.id, 360),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
              )
              if (prog != null && prog.durationMs > 0L) {
                LinearProgressIndicator(
                  progress = { prog.fraction },
                  color = GoldPrimary,
                  trackColor = Color(0x66000000),
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .align(Alignment.BottomCenter),
                )
              }
            }
            Text(
              text = item.title,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              color = TextPrimary,
              modifier = Modifier.padding(8.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
fun SeriesPosterCard(
  item: SeriesItem,
  isFavorite: Boolean,
  progress: WatchProgress?,
  onClick: () -> Unit,
  onToggleFavorite: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = ObsidianSurface,
    border = BorderStroke(1.dp, BorderSubtle),
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick),
  ) {
    Column {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .aspectRatio(3f / 5f)
          .background(
            Brush.verticalGradient(listOf(Color(0xFF212942), Color(0xFF101420))),
          ),
      ) {
        Text(
          text = item.title,
          color = Color(0x80F3F5FA),
          textAlign = TextAlign.Center,
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 3,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier
            .align(Alignment.Center)
            .padding(12.dp),
        )
        AsyncImage(
          model = CinemaApi.posterUrl(item.id, 480),
          contentDescription = item.title,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )

        Column(
          modifier = Modifier
            .align(Alignment.TopStart)
            .padding(7.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          BadgePill(
            text = if (item.isSubbed) "مترجم" else "مدبلج",
            bg = if (item.isSubbed) Color(0xEB0F847A) else Color(0xEBD7383E),
            fg = Color.White,
          )
          if (item.hasSubtitle) {
            BadgePill("CC", Color(0xEBE6B84C), GoldInk)
          }
          item.episodes?.let { ep ->
            BadgePill("$ep ح", Color(0xCC090B10), Color.White)
          }
        }

        IconButton(
          onClick = onToggleFavorite,
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(6.dp)
            .size(32.dp)
            .clip(CircleShape)
            .background(if (isFavorite) DubRed else Color(0xAA090B10)),
        ) {
          Icon(
            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
            contentDescription = if (isFavorite) "إزالة من المفضلة" else "إضافة للمفضلة",
            tint = Color.White,
            modifier = Modifier.size(16.dp),
          )
        }

        if (progress != null && progress.durationMs > 0L) {
          LinearProgressIndicator(
            progress = { progress.fraction },
            color = GoldPrimary,
            trackColor = Color(0x55000000),
            modifier = Modifier
              .fillMaxWidth()
              .height(4.dp)
              .align(Alignment.BottomCenter),
          )
        }
      }

      Text(
        text = item.title,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.labelLarge,
        color = TextPrimary,
        modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp),
      )
    }
  }
}

@Composable
fun BadgePill(text: String, bg: Color, fg: Color) {
  Surface(
    color = bg,
    shape = RoundedCornerShape(7.dp),
  ) {
    Text(
      text = text,
      color = fg,
      fontSize = 10.sp,
      fontWeight = FontWeight.ExtraBold,
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
    )
  }
}
