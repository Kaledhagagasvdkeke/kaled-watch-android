package org.dpdns.kaledhagag1.cinema.ui.previews

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import org.dpdns.kaledhagag1.cinema.data.CatalogCounts
import org.dpdns.kaledhagag1.cinema.data.SeriesItem
import org.dpdns.kaledhagag1.cinema.data.WatchProgress
import org.dpdns.kaledhagag1.cinema.ui.CinemaUiState
import org.dpdns.kaledhagag1.cinema.ui.home.HomeScreenContent
import org.dpdns.kaledhagag1.cinema.ui.theme.CinemaTheme

private val SAMPLE_ITEMS = listOf(
  SeriesItem(
    id = "15LkCcpPC0_zqOpkEKda9tc6mLEhzngpR",
    title = "إله الأسود يطلق العنان لوحشيته",
    category = "dub",
    episodes = 35,
    sizeBytes = 1_267_898_689L,
    genres = "fm",
  ),
  SeriesItem(
    id = "1Fvgkvl4g-xdHesftbMvrFyjnjBemJlOS",
    title = "حبيبة صديق طليقي السرية",
    category = "sub",
    episodes = 60,
    sizeBytes = 640_000_000L,
    genres = "rv",
    subtitleId = "1BUkB6h0Zx0zMzPbu9rGCBgIkWXWexvW-",
  ),
  SeriesItem(
    id = "1ar-THkuvIh4MB04x0Zs2WxNZKy1ZUyfG",
    title = "الاعتراف القاتل",
    category = "sub",
    episodes = 45,
    genres = "mv",
    subtitleId = "1y-lqZNcaXii_Vidk_JoO5edXne6PzJVP",
  ),
  SeriesItem(
    id = "1WH4548KDAplfyJrCO8q0EgQOBKi1AT-F",
    title = "تنكر إله البحر الصيد من أجل الحب",
    category = "dub",
    episodes = 50,
    genres = "rf",
  ),
)

@Preview(showBackground = true, widthDp = 390, heightDp = 844, locale = "ar")
@Composable
fun CinemaHomePreview() {
  CinemaTheme {
    val snackbar = remember { SnackbarHostState() }
    HomeScreenContent(
      state = CinemaUiState(
        isLoading = false,
        allItems = SAMPLE_ITEMS,
        filteredItems = SAMPLE_ITEMS,
        continueWatching = listOf(SAMPLE_ITEMS.first()),
        heroItem = SAMPLE_ITEMS.first(),
        counts = CatalogCounts(dub = 1126, sub = 744, vtt = 169),
        favorites = setOf(SAMPLE_ITEMS[1].id),
        history = mapOf(
          SAMPLE_ITEMS.first().id to WatchProgress(updatedAt = 1L, positionMs = 950_000L, durationMs = 4_174_000L),
        ),
      ),
      snackbarHostState = snackbar,
      onOpenSeries = {},
      onRefresh = {},
      onSelectTab = {},
      onSelectGenre = {},
      onSelectSort = {},
      onSearchChange = {},
      onResetFilters = {},
      onToggleFavorite = {},
      onRandomHero = {},
      onClearHistory = {},
    )
  }
}
