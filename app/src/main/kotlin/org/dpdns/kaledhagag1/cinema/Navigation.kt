package org.dpdns.kaledhagag1.cinema

import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import org.dpdns.kaledhagag1.cinema.ui.CinemaViewModel
import org.dpdns.kaledhagag1.cinema.ui.home.HomeScreen
import org.dpdns.kaledhagag1.cinema.ui.player.ShortsPlayerScreen

@Composable
fun CinemaNavigation(viewModel: CinemaViewModel) {
  val backStack = rememberNavBackStack(HomeRoute)

  NavDisplay(
    backStack = backStack,
    onBack = { backStack.removeLastOrNull() },
    entryProvider = entryProvider {
      entry<HomeRoute> {
        HomeScreen(
          viewModel = viewModel,
          onOpenSeries = { seriesId -> backStack.add(ShortsPlayerRoute(seriesId)) },
        )
      }
      entry<ShortsPlayerRoute> { route ->
        ShortsPlayerScreen(
          initialSeriesId = route.seriesId,
          viewModel = viewModel,
          onClose = { backStack.removeLastOrNull() },
        )
      }
    },
  )
}
