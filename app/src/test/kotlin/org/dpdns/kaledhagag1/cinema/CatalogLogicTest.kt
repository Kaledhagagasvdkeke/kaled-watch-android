package org.dpdns.kaledhagag1.cinema

import kotlinx.serialization.json.Json
import org.dpdns.kaledhagag1.cinema.data.ArabicTextUtils
import org.dpdns.kaledhagag1.cinema.data.CatalogResponse
import org.dpdns.kaledhagag1.cinema.data.SeriesItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogLogicTest {
  @Test
  fun normalizeArabic_stripsDiacriticsAndNormalizesForms() {
    assertEquals("ابي انا استقيل", ArabicTextUtils.normalizeArabic("أبي، أنا أستقيل!"))
    assertEquals("سيده القصر 30", ArabicTextUtils.normalizeArabic("سيدة القصر ٣٠"))
  }

  @Test
  fun formatTimeAndSize_producesCleanStrings() {
    assertEquals("0:45", ArabicTextUtils.formatTimeMs(45_000L))
    assertEquals("1:09:34", ArabicTextUtils.formatTimeMs(4_174_000L))
    assertEquals("1.2 جيجا", ArabicTextUtils.formatSizeArabic(1_288_490_188L))
    assertEquals("250 ميجا", ArabicTextUtils.formatSizeArabic(262_144_000L))
  }

  @Test
  fun episodeSplitting_respectsOverrideAndDuration() {
    val item = SeriesItem(id = "abc12345678901234567890", title = "اختبار", episodes = 40)
    assertEquals(40 to true, ArabicTextUtils.resolveEpisodeCount(item, 4_000_000L, null))
    assertEquals(25 to true, ArabicTextUtils.resolveEpisodeCount(item, 4_000_000L, 25))

    val slots = ArabicTextUtils.buildEpisodes(10, 1_000_000L)
    assertEquals(10, slots.size)
    assertEquals(1, ArabicTextUtils.episodeForPosition(slots, 0L))
    assertEquals(4, ArabicTextUtils.episodeForPosition(slots, 350_000L))
    assertEquals(10, ArabicTextUtils.episodeForPosition(slots, 999_000L))
  }

  @Test
  fun catalogJson_parsesCompactWorkerPayload() {
    val raw = """
      {
        "v": 2,
        "generated": "2026-12-24T10:08:19.127Z",
        "counts": {"dub": 1126, "sub": 744, "vtt": 169},
        "items": [
          {"id": "1Fvgkvl4g-xdHesftbMvrFyjnjBemJlOS", "t": "حبيبة صديق طليقي السرية", "c": "sub", "e": 60, "s": 640000000, "m": "2026-12-24T09:47:47.306Z", "g": "r", "sub": "1BUkB6h0Zx0zMzPbu9rGCBgIkWXWexvW-"}
        ]
      }
    """.trimIndent()
    val json = Json { ignoreUnknownKeys = true }
    val cat = json.decodeFromString(CatalogResponse.serializer(), raw)
    assertEquals(1, cat.items.size)
    assertEquals(1126, cat.counts.dub)
    assertTrue(cat.items[0].hasSubtitle)
    assertEquals(60, cat.items[0].episodes)
  }

  @Test
  fun catalogJson_handlesNullOptionalFieldsAndMissingGenres() {
    val raw = """
      {
        "v": 2,
        "generated": "2026-12-24T18:30:12.251Z",
        "counts": {"dub": 1172, "sub": 905, "vtt": 227},
        "items": [
          {"id": "1JHJKC7Hw6sMRRt5gkv_s6Uc5ZznqbqiP", "t": "أبي هو الزعيم الخفي", "c": "dub", "e": null, "s": null, "m": "2026-12-24T18:30:12.251Z", "g": "md"},
          {"id": "1dO2U7uqKkmka0HNXOcDqmtKfxJUSVcZW", "t": "أستطيع رؤية العد التنازلي لغرق التايتانيك", "c": "dub", "e": null, "s": null, "m": "2026-12-24T18:30:12.251Z"}
        ]
      }
    """.trimIndent()
    val json = Json {
      ignoreUnknownKeys = true
      isLenient = true
      coerceInputValues = true
    }
    val cat = json.decodeFromString(CatalogResponse.serializer(), raw)
    assertEquals(2, cat.items.size)
    assertEquals(null, cat.items[0].episodes)
    assertEquals(null, cat.items[0].sizeBytes)
    assertEquals("md", cat.items[0].genres)
    assertEquals("", cat.items[1].genres)
    assertEquals(false, cat.items[1].hasSubtitle)
  }
}
