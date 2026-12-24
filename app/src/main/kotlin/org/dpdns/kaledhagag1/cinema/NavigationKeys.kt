package org.dpdns.kaledhagag1.cinema

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute : NavKey

@Serializable
data class ShortsPlayerRoute(val seriesId: String) : NavKey
