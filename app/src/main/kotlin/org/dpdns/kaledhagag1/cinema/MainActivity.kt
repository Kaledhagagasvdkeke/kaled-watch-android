package org.dpdns.kaledhagag1.cinema

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import org.dpdns.kaledhagag1.cinema.ui.CinemaViewModel
import org.dpdns.kaledhagag1.cinema.ui.theme.CinemaTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
    )

    val app = application as CinemaApp
    setContent {
      CinemaTheme {
        val vm: CinemaViewModel = viewModel(
          factory = CinemaViewModel.Factory(app.api, app.prefs),
        )
        Surface(
          modifier = Modifier.fillMaxSize(),
          color = MaterialTheme.colorScheme.background,
        ) {
          CinemaNavigation(viewModel = vm)
        }
      }
    }
  }
}
