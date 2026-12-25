package org.dpdns.kaledhagag1.cinema.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

import org.dpdns.kaledhagag1.cinema.player.DecoderMode
import org.dpdns.kaledhagag1.cinema.player.SyncOffsetVideoRenderer

private val Context.cinemaDataStore by preferencesDataStore(name = "kaled_cinema_prefs")

class UserPrefsRepository(private val context: Context) {
  private val json = Json { ignoreUnknownKeys = true }

  private val favKey = stringSetPreferencesKey("favorites_v1")
  private val historyKey = stringPreferencesKey("history_json_v1")
  private val epOverrideKey = stringPreferencesKey("ep_overrides_json_v1")
  private val decoderModeKey = stringPreferencesKey("decoder_mode_v1")
  private val audioOffsetsKey = stringPreferencesKey("audio_offsets_json_v1")

  private val historySerializer = MapSerializer(String.serializer(), WatchProgress.serializer())
  private val epSerializer = MapSerializer(String.serializer(), Int.serializer())
  private val offsetSerializer = MapSerializer(String.serializer(), Long.serializer())

  val favorites: Flow<Set<String>> = context.cinemaDataStore.data.map { it[favKey].orEmpty() }

  val decoderMode: Flow<DecoderMode> = context.cinemaDataStore.data.map { prefs ->
    DecoderMode.fromCode(prefs[decoderModeKey])
  }

  val audioOffsetsMs: Flow<Map<String, Long>> = context.cinemaDataStore.data.map { prefs ->
    val raw = prefs[audioOffsetsKey].orEmpty()
    if (raw.isBlank()) emptyMap()
    else runCatching { json.decodeFromString(offsetSerializer, raw) }.getOrDefault(emptyMap())
  }

  val watchHistory: Flow<Map<String, WatchProgress>> = context.cinemaDataStore.data.map { prefs ->
    val raw = prefs[historyKey].orEmpty()
    if (raw.isBlank()) emptyMap()
    else runCatching { json.decodeFromString(historySerializer, raw) }.getOrDefault(emptyMap())
  }

  val episodeOverrides: Flow<Map<String, Int>> = context.cinemaDataStore.data.map { prefs ->
    val raw = prefs[epOverrideKey].orEmpty()
    if (raw.isBlank()) emptyMap()
    else runCatching { json.decodeFromString(epSerializer, raw) }.getOrDefault(emptyMap())
  }

  suspend fun toggleFavorite(seriesId: String): Boolean {
    var added = false
    context.cinemaDataStore.edit { prefs ->
      val current = prefs[favKey].orEmpty().toMutableSet()
      if (current.contains(seriesId)) {
        current.remove(seriesId)
        added = false
      } else {
        current.add(seriesId)
        added = true
      }
      prefs[favKey] = current
    }
    return added
  }

  suspend fun saveWatchProgress(seriesId: String, positionMs: Long, durationMs: Long) {
    context.cinemaDataStore.edit { prefs ->
      val raw = prefs[historyKey].orEmpty()
      val map = runCatching { json.decodeFromString(historySerializer, raw) }
        .getOrDefault(emptyMap())
        .toMutableMap()
      map[seriesId] = WatchProgress(
        updatedAt = System.currentTimeMillis(),
        positionMs = positionMs.coerceAtLeast(0L),
        durationMs = durationMs.coerceAtLeast(0L),
      )
      // Keep the most recent 60 watched series so DataStore stays compact.
      val trimmed = map.entries
        .sortedByDescending { it.value.updatedAt }
        .take(60)
        .associate { it.key to it.value }
      prefs[historyKey] = json.encodeToString(historySerializer, trimmed)
    }
  }

  suspend fun clearWatchHistory() {
    context.cinemaDataStore.edit { prefs ->
      prefs.remove(historyKey)
    }
  }

  suspend fun setEpisodeOverride(seriesId: String, count: Int) {
    val clamped = count.coerceIn(1, 300)
    context.cinemaDataStore.edit { prefs ->
      val raw = prefs[epOverrideKey].orEmpty()
      val map = runCatching { json.decodeFromString(epSerializer, raw) }
        .getOrDefault(emptyMap())
        .toMutableMap()
      map[seriesId] = clamped
      prefs[epOverrideKey] = json.encodeToString(epSerializer, map)
    }
  }

  suspend fun setDecoderMode(mode: DecoderMode) {
    context.cinemaDataStore.edit { prefs ->
      prefs[decoderModeKey] = mode.code
    }
  }

  suspend fun setAudioOffsetMs(seriesId: String, offsetMs: Long) {
    val clamped = SyncOffsetVideoRenderer.clampOffsetMs(offsetMs)
    context.cinemaDataStore.edit { prefs ->
      val raw = prefs[audioOffsetsKey].orEmpty()
      val map = runCatching { json.decodeFromString(offsetSerializer, raw) }
        .getOrDefault(emptyMap())
        .toMutableMap()
      if (clamped == 0L) {
        map.remove(seriesId)
      } else {
        map[seriesId] = clamped
      }
      prefs[audioOffsetsKey] = json.encodeToString(offsetSerializer, map)
    }
  }
}
