package com.example

import com.example.ime.AvroPhoneticEngine
import com.example.ime.EmojiCategory
import com.example.ime.EnglishWordSuggester
import com.example.ime.KeyType
import com.example.ime.KeyboardLayer
import com.example.ime.ProbhatLayout
import com.example.prefs.AstraRgbTheme
import com.example.prefs.DisplayMode
import com.example.prefs.KeyboardLanguageMode
import com.example.prefs.KeyboardSettings
import com.example.prefs.OneHandedMode
import com.example.updater.GitHubReleaseUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun allLanguageAndSymbolRowsSumToTenUnitsWithAndWithoutNumberRow() {
        listOf(true, false).forEach { showNumRow ->
            KeyboardLanguageMode.entries.forEach { mode ->
                KeyboardLayer.entries.forEach { layer ->
                    val rows = ProbhatLayout.rowsFor(mode, layer, showNumRow)
                    rows.forEach { row ->
                        val totalUnits =
                            row.keys.sumOf { it.weight.toDouble() }.toFloat() + row.horizontalInsetUnits * 2f
                        assertEquals("Row weight mismatch in $mode/$layer/num=$showNumRow", 10f, totalUnits, 0.002f)
                    }
                    assertTrue(
                        "Bottom row should include Emoji key in $mode/$layer",
                        rows.last().keys.any { it.type == KeyType.EMOJI },
                    )
                }
            }
        }
    }

    @Test
    fun multilingualLongPressAltCharsContainExpectedMappings() {
        val enRows = ProbhatLayout.rowsFor(KeyboardLanguageMode.ENGLISH_QWERTY, KeyboardLayer.PRIMARY, showNumberRow = false)
        val enKeys = enRows.flatMap { it.keys }.associateBy { it.id }
        assertEquals("1", enKeys["q"]?.altChars?.firstOrNull())
        assertEquals("0", enKeys["p"]?.altChars?.firstOrNull())
        assertTrue(enKeys["a"]?.altChars?.containsAll(listOf("@", "æ", "á")) == true)
        assertTrue(enKeys["s"]?.altChars?.containsAll(listOf("$", "§")) == true)
        assertTrue(enKeys["period"]?.altChars?.containsAll(listOf(",", "?", "!", ":", ";", "-", "\"", "'")) == true)

        val probhatRows = ProbhatLayout.rowsFor(KeyboardLanguageMode.BANGLA_PROBHAT, KeyboardLayer.PRIMARY, showNumberRow = false)
        val probhatKeys = probhatRows.flatMap { it.keys }.associateBy { it.id }
        assertTrue(probhatKeys["p_a"]?.altChars?.containsAll(listOf("অ", "আ")) == true)
        assertTrue(probhatKeys["p_i"]?.altChars?.containsAll(listOf("ই", "ঈ")) == true)
        assertTrue(probhatKeys["p_k"]?.altChars?.containsAll(listOf("ক্ষ", "ক্ত")) == true)

        val avroRows = ProbhatLayout.rowsFor(KeyboardLanguageMode.BANGLA_AVRO, KeyboardLayer.PRIMARY, showNumberRow = false)
        val avroKeys = avroRows.flatMap { it.keys }.associateBy { it.id }
        assertTrue(avroKeys["a"]?.altChars?.containsAll(listOf("া", "অ", "আ")) == true)
        assertTrue(avroKeys["i"]?.altChars?.containsAll(listOf("ি", "ই", "ঈ")) == true)
        assertTrue(avroKeys["k"]?.altChars?.containsAll(listOf("ক", "ক্ষ", "ক্ত")) == true)
    }

    @Test
    fun avroPhoneticTransliteratesVowelsKarsPhalasAndConjuncts() {
        val engine = AvroPhoneticEngine()
        assertEquals("আমি", engine.transliterate("ami"))
        assertEquals("বাংলা", engine.transliterate("bangla"))
        assertEquals("বাংলায়", engine.transliterate("banglay"))
        assertEquals("প্রথম", engine.transliterate("prothom"))
        assertEquals("গ্রাম", engine.transliterate("gram"))
        assertEquals("বিজ্ঞান", engine.transliterate("biggan"))
        assertEquals("অক্ষর", engine.transliterate("okkhor"))
        assertEquals("কষ্ট", engine.transliterate("koshto"))
        assertEquals("কষ্ট", engine.transliterate("koShTo"))
        assertEquals("শান্ত", engine.transliterate("shanto"))
        assertEquals("আনন্দ", engine.transliterate("anondo"))
        assertEquals("পশ্চাৎ", engine.transliterate("poshchat`"))
        "kosto".forEach { engine.appendChar(it) }
        assertTrue(engine.getCandidates().contains("কষ্ট"))
        engine.clear()
    }

    @Test
    fun englishWordSuggesterAndEmojiCategoriesArePopulated() {
        val suggestions = EnglishWordSuggester.suggest("key")
        assertTrue(suggestions.contains("keyboard"))

        val capSuggestions = EnglishWordSuggester.suggest("Tha")
        assertTrue(capSuggestions.any { it.startsWith("Tha") })

        assertTrue(EmojiCategory.SMILEYS.emojis.isNotEmpty())
        assertTrue(EmojiCategory.GESTURES.emojis.isNotEmpty())
        assertTrue(EmojiCategory.HEARTS.emojis.isNotEmpty())
        assertTrue(EmojiCategory.TECH.emojis.isNotEmpty())
    }

    @Test
    fun astraThemeLanguageAndOneHandedModesCycleProperly() {
        assertEquals(AstraRgbTheme.CYBER_MATRIX, AstraRgbTheme.fromId("cyber_matrix"))
        assertEquals(AstraRgbTheme.SOLAR_SUPERNOVA, AstraRgbTheme.fromId("solar_supernova"))
        assertEquals(AstraRgbTheme.STATIC_STARLIGHT, AstraRgbTheme.fromId("static_starlight"))
        assertEquals(AstraRgbTheme.COSMIC_NEBULA, AstraRgbTheme.fromId("unknown"))

        val m0 = KeyboardLanguageMode.ENGLISH_QWERTY
        assertEquals(KeyboardLanguageMode.BANGLA_AVRO, m0.next(1))
        assertEquals(KeyboardLanguageMode.BANGLA_PROBHAT, m0.next(2))
        assertEquals(KeyboardLanguageMode.BANGLA_PROBHAT, m0.next(-1))

        assertEquals(OneHandedMode.RIGHT, OneHandedMode.OFF.next())
        assertEquals(OneHandedMode.LEFT, OneHandedMode.RIGHT.next())
        assertEquals(OneHandedMode.OFF, OneHandedMode.LEFT.next())

        assertEquals(DisplayMode.E_INK_PAPER, DisplayMode.COSMIC_RGB.toggle())
        assertEquals(DisplayMode.COSMIC_RGB, DisplayMode.E_INK_PAPER.toggle())
        assertEquals(DisplayMode.E_INK_PAPER, DisplayMode.fromId("e_ink_paper"))
        assertEquals(DisplayMode.COSMIC_RGB, DisplayMode.fromId("unknown"))

        val defaults = KeyboardSettings()
        assertEquals(DisplayMode.COSMIC_RGB, defaults.displayMode)
        assertTrue(defaults.showNumberRow)
        assertTrue(defaults.autoCapitalize)
        assertTrue(defaults.doubleSpacePeriod)
    }

    @Test
    fun gitHubReleaseUpdaterParsesReleaseJsonAndComparesSemver() {
        assertTrue(GitHubReleaseUpdater.isRemoteVersionNewer("v1.0.3", "1.0.2"))
        assertTrue(GitHubReleaseUpdater.isRemoteVersionNewer("v1.0.10", "1.0.2"))
        assertTrue(GitHubReleaseUpdater.isRemoteVersionNewer("v1.1.0", "1.0.9"))
        assertFalse(GitHubReleaseUpdater.isRemoteVersionNewer("v1.0.2", "1.0.2"))
        assertFalse(GitHubReleaseUpdater.isRemoteVersionNewer("v1.0.1", "1.0.2"))

        val sampleJson = """
            {
              "tag_name": "v1.0.3",
              "html_url": "https://github.com/mdtoufik420/AstraKey-apk/releases/tag/v1.0.3",
              "body": "- Added E-Ink Paper Day Mode\n- Performance boost",
              "assets": [
                {
                  "name": "AstraKey-v1.0.3.apk",
                  "browser_download_url": "https://github.com/mdtoufik420/AstraKey-apk/releases/download/v1.0.3/AstraKey-v1.0.3.apk"
                }
              ]
            }
        """.trimIndent()
        val parsed = GitHubReleaseUpdater.parseReleaseJson(sampleJson)
        assertNotNull(parsed)
        assertEquals("v1.0.3", parsed?.tagName)
        assertEquals("1.0.3", parsed?.cleanVersion)
        assertEquals("AstraKey-v1.0.3.apk", parsed?.apkFileName)
        assertEquals(
            "https://github.com/mdtoufik420/AstraKey-apk/releases/download/v1.0.3/AstraKey-v1.0.3.apk",
            parsed?.apkDownloadUrl,
        )
    }
}
