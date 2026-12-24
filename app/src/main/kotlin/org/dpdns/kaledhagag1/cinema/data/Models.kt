package org.dpdns.kaledhagag1.cinema.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
data class CatalogResponse(
  val v: Int = 2,
  val generated: String = "",
  val counts: CatalogCounts = CatalogCounts(),
  val items: List<SeriesItem> = emptyList(),
)

@Serializable
data class CatalogCounts(
  val dub: Int = 0,
  val sub: Int = 0,
  val vtt: Int = 0,
)

@Serializable
data class SeriesItem(
  val id: String,
  @SerialName("t") val title: String,
  @SerialName("c") val category: String = "dub",
  @SerialName("e") val episodes: Int? = null,
  @SerialName("s") val sizeBytes: Long? = null,
  @SerialName("m") val modifiedAt: String = "",
  @SerialName("g") val genres: String = "",
  @SerialName("sub") val subtitleId: String? = null,
) {
  val isSubbed: Boolean get() = category == "sub"
  val hasSubtitle: Boolean get() = !subtitleId.isNullOrBlank()
  val normalizedTitle: String get() = ArabicTextUtils.normalizeArabic(title)
}

@Serializable
data class WatchProgress(
  val updatedAt: Long = 0L,
  val positionMs: Long = 0L,
  val durationMs: Long = 0L,
) {
  val fraction: Float
    get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

data class EpisodeSlot(
  val number: Int,
  val startMs: Long,
  val endMs: Long,
)

enum class CategoryTab(val label: String) {
  ALL("الرئيسية"),
  DUB("مدبلج"),
  SUB("مترجم"),
  FAV("المفضلة"),
}

enum class GenreFilter(val code: String, val label: String) {
  ALL("all", "الكل"),
  VTT("vtt", "ترجمة نصية"),
  ROMANCE("r", "رومانسي"),
  REVENGE("v", "انتقام"),
  BILLIONAIRE("b", "مليارديرات"),
  FANTASY("f", "فانتازيا"),
  MAFIA("m", "مافيا وأكشن"),
  FAMILY("d", "عائلي"),
}

enum class SortOption(val label: String) {
  RECENT("الأحدث إضافةً"),
  ALPHA("أبجدياً (أ – ي)"),
  EPISODES("الأكثر حلقات"),
  SIZE("الأكبر جودة وحجماً"),
}

object ArabicTextUtils {
  private val TASHKEEL_RE = Regex("[\u064B-\u065F\u0670\u0640]")
  private val PUNCT_RE = Regex("[\u2981•·_\\-–—:|،,.!?؟\"'«»()\\[\\]{}…&#;/\\\\]+")
  private val MULTI_SPACE_RE = Regex("\\s+")
  private const val ARABIC_DIGITS = "٠١٢٣٤٥٦٧٨٩"

  fun normalizeArabic(input: String): String {
    if (input.isBlank()) return ""
    val sb = StringBuilder(input.length)
    for (ch in input) {
      val digitIdx = ARABIC_DIGITS.indexOf(ch)
      val mapped = when {
        digitIdx >= 0 -> ('0' + digitIdx)
        ch == 'أ' || ch == 'إ' || ch == 'آ' || ch == 'ٱ' -> 'ا'
        ch == 'ى' || ch == 'ئ' -> 'ي'
        ch == 'ة' -> 'ه'
        ch == 'ؤ' -> 'و'
        else -> ch.lowercaseChar()
      }
      sb.append(mapped)
    }
    return sb.toString()
      .replace(TASHKEEL_RE, "")
      .replace(PUNCT_RE, " ")
      .replace(MULTI_SPACE_RE, " ")
      .trim()
  }

  fun formatTimeMs(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L).toInt()
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
  }

  fun formatSizeArabic(bytes: Long?): String {
    if (bytes == null || bytes <= 0L) return ""
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
      "%.1f جيجا".format(mb / 1024.0)
    } else {
      "${mb.roundToInt()} ميجا"
    }
  }

  fun resolveEpisodeCount(item: SeriesItem, durationMs: Long, overrideCount: Int?): Pair<Int, Boolean> {
    if (overrideCount != null && overrideCount in 1..300) return overrideCount to true
    if (item.episodes != null && item.episodes in 1..300) return item.episodes to true
    if (durationMs > 0L) {
      val estimated = ((durationMs / 1000.0) / 120.0).roundToInt().coerceIn(5, 120)
      return estimated to false
    }
    return 30 to false
  }

  fun buildEpisodes(count: Int, durationMs: Long): List<EpisodeSlot> {
    val safeCount = count.coerceIn(1, 300)
    val span = if (durationMs > 0L) durationMs / safeCount else 0L
    return List(safeCount) { idx ->
      val start = idx * span
      val end = if (idx == safeCount - 1) durationMs else (idx + 1) * span
      EpisodeSlot(number = idx + 1, startMs = start, endMs = end)
    }
  }

  fun episodeForPosition(episodes: List<EpisodeSlot>, posMs: Long): Int {
    if (episodes.isEmpty()) return 1
    for (i in episodes.indices.reversed()) {
      if (posMs >= episodes[i].startMs - 500L) return episodes[i].number
    }
    return 1
  }
}
