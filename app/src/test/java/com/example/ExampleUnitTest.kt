package com.example

import com.example.audio.MechanicalSoundEngine
import com.example.haptic.MechanicalHapticEngine
import com.example.ime.AvroPhoneticEngine
import com.example.ime.BanglaLexicon
import com.example.ime.CandidatePredictor
import com.example.ime.EmojiCategory
import com.example.ime.EnglishWordSuggester
import com.example.ime.KeyType
import com.example.ime.KeyboardLayer
import com.example.ime.ProbhatLayout
import com.example.ime.WpmTracker
import com.example.prefs.AstraRgbTheme
import com.example.prefs.DisplayMode
import com.example.prefs.KeyboardLanguageMode
import com.example.prefs.KeyboardSettings
import com.example.prefs.MechanicalSwitchProfile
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
    fun avroPhoneticTransliteratesChToChoConjunctsVowelsKarsAndPhalas() {
        val engine = AvroPhoneticEngine()
        assertEquals("চ", engine.transliterate("c"))
        assertEquals("ছ", engine.transliterate("ch"))
        assertEquals("ছ", engine.transliterate("chh"))
        assertEquals("ছা", engine.transliterate("cha"))
        assertEquals("ছবি", engine.transliterate("chobi"))
        assertEquals("ছেলে", engine.transliterate("chele"))
        assertEquals("আমি", engine.transliterate("ami"))
        assertEquals("বাংলা", engine.transliterate("bangla"))
        assertEquals("বাংলায়", engine.transliterate("banglay"))
        assertEquals("প্রথম", engine.transliterate("prothom"))
        assertEquals("গ্রাম", engine.transliterate("gram"))
        assertEquals("বিজ্ঞান", engine.transliterate("biggan"))
        assertEquals("অক্ষর", engine.transliterate("okkhor"))
        assertEquals("ক্ষমা", engine.transliterate("xoma"))
        assertEquals("কষ্ট", engine.transliterate("koshto"))
        assertEquals("কষ্ট", engine.transliterate("koShTo"))
        assertEquals("শান্ত", engine.transliterate("shanto"))
        assertEquals("আনন্দ", engine.transliterate("anondo"))
        assertEquals("পশ্চাৎ", engine.transliterate("poshchat`"))
        assertEquals("বন্ধু", engine.transliterate("bondhu"))
        assertEquals("সুন্দর", engine.transliterate("sundor"))
        assertEquals("কিন্তু", engine.transliterate("kintu"))
        assertEquals("বিখ্যাত", engine.transliterate("bikhyato"))
        assertEquals("স্বাধীন", engine.transliterate("swadhIn"))
        assertEquals("বিশ্বাস", engine.transliterate("bishwas"))
        assertEquals("কর্ম", engine.transliterate("kormo"))
        assertEquals("সূর্য", engine.transliterate("sUrrzo"))
        assertEquals("অন্য", engine.transliterate("onyo"))
        assertEquals("সত্য", engine.transliterate("sotyo"))
        assertEquals("বিশ্ব", engine.transliterate("bishwo"))
        assertEquals("ঋণ", engine.transliterate("rriN"))
        assertEquals("মেয়ে", engine.transliterate("meye"))
        assertEquals("সময়", engine.transliterate("somoy"))
        assertEquals("রঙ", engine.transliterate("roNg"))
        assertEquals("রঙিন", engine.transliterate("rongin"))

        // Natural phonetic overrides during live composing
        listOf(
            "bikkhato" to "বিখ্যাত",
            "swadhin" to "স্বাধীন",
            "surjo" to "সূর্য",
            "biswa" to "বিশ্ব",
        ).forEach { (roman, expected) ->
            roman.forEach { engine.appendChar(it) }
            assertEquals("Live composing mismatch for '$roman'", expected, engine.bestTransliteration())
            engine.clear()
        }

        // Backspace in composing buffer steps cleanly back from ছ (ch) to চ (c)
        assertEquals("চ", engine.appendChar('c'))
        assertEquals("ছ", engine.appendChar('h'))
        assertEquals("চ", engine.backspace())
        assertEquals("", engine.backspace())

        "chobi".forEach { engine.appendChar(it) }
        val chobiPills = engine.getCandidatePills()
        assertEquals("chobi", chobiPills[0].text)
        assertTrue(chobiPills[0].isRawBuffer)
        assertEquals("ছবি", chobiPills[1].text)
        assertTrue(chobiPills[1].isPrimary)
        assertTrue(chobiPills.any { it.text == "ছবিটি" })
        assertTrue(chobiPills.any { it.text == "ছবির" })
        assertTrue(chobiPills.any { it.text == "চবি" })
        engine.clear()

        "kosto".forEach { engine.appendChar(it) }
        assertTrue(engine.getCandidates().contains("কষ্ট"))
        engine.clear()
    }

    @Test
    fun banglaLexiconAndPreTypingCandidatePredictorsWorkAcrossModes() {
        assertTrue("Embedded Bangla lexicon should contain 500+ words", BanglaLexicon.dictionaryWords.size >= 500)
        assertTrue(BanglaLexicon.starterWords.containsAll(listOf("আমি", "কেমন", "ধন্যবাদ", "ইনশাআল্লাহ")))
        assertTrue(BanglaLexicon.predictNext("কেমন").contains("আছেন?"))
        assertTrue(BanglaLexicon.predictNext("আমি").containsAll(listOf("এখন", "ভালো")))

        val avroStarters = CandidatePredictor.preTypingPills(KeyboardLanguageMode.BANGLA_AVRO, "")
        assertEquals("আমি", avroStarters.first().text)
        assertTrue(avroStarters.first().isPrimary)

        val enStarters = CandidatePredictor.preTypingPills(KeyboardLanguageMode.ENGLISH_QWERTY, "")
        assertEquals("I", enStarters.first().text)
        assertTrue(enStarters.any { it.text == "Hello" })

        val enNext = CandidatePredictor.preTypingPills(KeyboardLanguageMode.ENGLISH_QWERTY, "How")
        assertTrue(enNext.any { it.text == "are" })

        val probhatPills = CandidatePredictor.probhatTypingPills("বাং", "")
        assertTrue(probhatPills.any { it.text == "বাংলা" })
    }

    @Test
    fun englishWordSuggesterAndEmojiCategoriesArePopulated() {
        val suggestions = EnglishWordSuggester.suggest("key")
        assertTrue(suggestions.contains("keyboard"))

        val capSuggestions = EnglishWordSuggester.suggest("Tha")
        assertTrue(capSuggestions.any { it.startsWith("Tha") })

        val pills = EnglishWordSuggester.suggestPills("ke")
        assertEquals("ke", pills.first().text)
        assertTrue(pills.first().isPrimary)
        assertTrue(pills.any { it.text == "keep" })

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
              "tag_name": "v1.0.6",
              "html_url": "https://github.com/mdtoufik420/AstraKey-apk/releases/tag/v1.0.6",
              "body": "### **What's New**\n- **E-Ink Paper Day Mode**: Zero-glare mode\n* `MechanicalSoundEngine` audio fix",
              "assets": [
                {
                  "name": "AstraKey-v1.0.6.apk",
                  "browser_download_url": "https://github.com/mdtoufik420/AstraKey-apk/releases/download/v1.0.6/AstraKey-v1.0.6.apk"
                }
              ]
            }
        """.trimIndent()
        val parsed = GitHubReleaseUpdater.parseReleaseJson(sampleJson)
        assertNotNull(parsed)
        assertEquals("v1.0.6", parsed?.tagName)
        assertEquals("1.0.6", parsed?.cleanVersion)
        assertEquals("AstraKey-v1.0.6.apk", parsed?.apkFileName)
        assertEquals(
            "https://github.com/mdtoufik420/AstraKey-apk/releases/download/v1.0.6/AstraKey-v1.0.6.apk",
            parsed?.apkDownloadUrl,
        )
        assertFalse(parsed?.releaseNotes?.contains("**") == true)
        assertFalse(parsed?.releaseNotes?.contains("`") == true)
        assertTrue(parsed?.releaseNotes?.contains("E-Ink Paper Day Mode: Zero-glare mode") == true)
        assertTrue(parsed?.releaseNotes?.contains("- MechanicalSoundEngine audio fix") == true)

        assertEquals(
            "https://github.com/mdtoufik420/AstraKey-apk/releases/latest",
            GitHubReleaseUpdater.LATEST_RELEASE_PAGE_URL,
        )

        val sampleHtml = """
            <!doctype html>
            <html>
              <head>
                <meta property="og:title" content="Release AstraKey v1.0.8 · mdtoufik420/AstraKey-apk" />
                <meta property="og:description" content="AstraKey **v1.0.8** &amp; `Avro` Update&#10;- Better Bangla &quot;ch&quot; -&gt; ছ" />
              </head>
              <body></body>
            </html>
        """.trimIndent()
        val webParsed = GitHubReleaseUpdater.parseReleasePageHtml(
            redirectedUrl = "https://github.com/mdtoufik420/AstraKey-apk/releases/tag/v1.0.8",
            htmlBody = sampleHtml,
        )
        assertNotNull(webParsed)
        assertEquals("v1.0.8", webParsed?.tagName)
        assertEquals("1.0.8", webParsed?.cleanVersion)
        assertEquals("AstraKey-v1.0.8.apk", webParsed?.apkFileName)
        assertEquals(
            "https://github.com/mdtoufik420/AstraKey-apk/releases/download/v1.0.8/AstraKey-v1.0.8.apk",
            webParsed?.apkDownloadUrl,
        )
        assertEquals(
            "https://github.com/mdtoufik420/AstraKey-apk/releases/tag/v1.0.8",
            webParsed?.htmlUrl,
        )
        assertEquals(
            "AstraKey v1.0.8 & Avro Update\n- Better Bangla \"ch\" -> ছ",
            webParsed?.releaseNotes,
        )

        val emptyMetaParsed = GitHubReleaseUpdater.parseReleasePageHtml(
            redirectedUrl = "https://github.com/mdtoufik420/AstraKey-apk/releases/tag/v1.0.9?utm_source=gh",
            htmlBody = "<html><head><meta property=\"og:description\" content=\"   \"></head></html>",
        )
        assertEquals("v1.0.9", emptyMetaParsed?.tagName)
        assertEquals(
            "AstraKey v1.0.9 সর্বশেষ বিল্ড এখন ডাউনলোডের জন্য প্রস্তুত।",
            emptyMetaParsed?.releaseNotes,
        )
    }

    @Test
    fun mechanicalSwitchProfilesHapticSpecsAndSettingsDefaultsMatchSpec() {
        val defaults = KeyboardSettings()
        assertEquals(MechanicalSwitchProfile.MX_BROWN, defaults.switchProfile)
        assertTrue(defaults.soundEnabled)
        assertTrue(defaults.rgbRippleEnabled)
        assertTrue(defaults.wpmReactivityEnabled)
        assertEquals(1.0f, defaults.wpmReactivityScale, 0.001f)

        assertEquals(MechanicalSwitchProfile.MX_BLUE, MechanicalSwitchProfile.fromId("mx_blue"))
        assertEquals(MechanicalSwitchProfile.MX_RED, MechanicalSwitchProfile.fromId("mx_red"))
        assertEquals(MechanicalSwitchProfile.TYPEWRITER, MechanicalSwitchProfile.fromId("typewriter"))
        assertEquals(MechanicalSwitchProfile.MX_BROWN, MechanicalSwitchProfile.fromId("unknown"))

        val blue = MechanicalHapticEngine.computeHapticSpec(MechanicalSwitchProfile.MX_BLUE, 1.0f)
        assertEquals(10L, blue.durationMs)
        assertEquals(230, blue.amplitude)

        val brown = MechanicalHapticEngine.computeHapticSpec(MechanicalSwitchProfile.MX_BROWN, 1.0f)
        assertEquals(14L, brown.durationMs)
        assertEquals(175, brown.amplitude)

        val red = MechanicalHapticEngine.computeHapticSpec(MechanicalSwitchProfile.MX_RED, 1.0f)
        assertEquals(8L, red.durationMs)
        assertEquals(95, red.amplitude)

        val typewriter = MechanicalHapticEngine.computeHapticSpec(MechanicalSwitchProfile.TYPEWRITER, 1.0f)
        assertEquals(18L, typewriter.durationMs)
        assertEquals(255, typewriter.amplitude)

        val zeroed = MechanicalHapticEngine.computeHapticSpec(MechanicalSwitchProfile.MX_BLUE, 0f)
        assertEquals(0L, zeroed.durationMs)
        assertEquals(0, zeroed.amplitude)

        val blueStab = MechanicalHapticEngine.computeHapticSpec(MechanicalSwitchProfile.MX_BLUE, 1.0f, isStabilizer = true)
        assertTrue(blueStab.isDualPulse)
    }

    @Test
    fun proceduralWavSynthesisProducesValidRiffHeadersAndDistinctProfiles() {
        val generated = MechanicalSwitchProfile.entries.map { profile ->
            val keyWav = MechanicalSoundEngine.synthesizeSwitchProfileWav(profile, isStabilizer = false)
            val stabWav = MechanicalSoundEngine.synthesizeSwitchProfileWav(profile, isStabilizer = true)

            assertEquals("RIFF", String(keyWav.sliceArray(0..3), Charsets.US_ASCII))
            assertEquals("WAVE", String(keyWav.sliceArray(8..11), Charsets.US_ASCII))
            assertEquals("RIFF", String(stabWav.sliceArray(0..3), Charsets.US_ASCII))
            assertTrue("Stabilizer WAV should be longer/fuller than alpha key", stabWav.size > keyWav.size)
            keyWav
        }

        // Different profiles must synthesize distinct PCM waveforms
        assertFalse(generated[0].contentEquals(generated[1]))
        assertFalse(generated[1].contentEquals(generated[2]))
        assertFalse(generated[2].contentEquals(generated[3]))

        val bellWav = MechanicalSoundEngine.synthesizeTypewriterBellWav()
        assertEquals("RIFF", String(bellWav.sliceArray(0..3), Charsets.US_ASCII))
        assertEquals("WAVE", String(bellWav.sliceArray(8..11), Charsets.US_ASCII))
        assertTrue(bellWav.size > 10_000)
    }

    @Test
    fun wpmTrackerScalesOnRapidInputAndDecaysOnIdle() {
        val tracker = WpmTracker()
        var now = 1_000L
        assertEquals(0, tracker.currentWpm(now))

        repeat(10) {
            now += 150L
            tracker.recordKeystroke(now)
        }
        val activeWpm = tracker.currentWpm(now)
        assertTrue("Expected positive WPM during active typing, got $activeWpm", activeWpm > 20)

        val reactiveMultiplier = tracker.speedMultiplier(now, enabled = true, reactivityScale = 1.5f)
        val staticMultiplier = tracker.speedMultiplier(now, enabled = false, reactivityScale = 1.5f)
        assertTrue("Expected speed multiplier > 1.0 when active, got $reactiveMultiplier", reactiveMultiplier > 1.0f)
        assertEquals(1.0f, staticMultiplier, 0.001f)

        // After idle span passes (~6 seconds), WPM decays smoothly back to 0
        val idleNow = now + 6_000L
        assertEquals(0, tracker.currentWpm(idleNow))
        assertEquals(1.0f, tracker.speedMultiplier(idleNow, enabled = true, reactivityScale = 1.5f), 0.001f)
    }
}
