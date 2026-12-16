package com.example.ime

import android.graphics.RectF
import com.example.prefs.KeyboardLanguageMode

enum class KeyboardLayer {
    PRIMARY,
    SYMBOLS_1,
    SYMBOLS_2,
}

enum class ShiftState {
    OFF,
    SINGLE,
    CAPS_LOCK,
}

enum class KeyType {
    CHARACTER,
    SHIFT,
    BACKSPACE,
    SYMBOLS_SWITCH,
    EMOJI,
    SPACE,
    ENTER,
    COMMA,
    PERIOD,
}

data class KeySpec(
    val id: String,
    val primaryLabel: String,
    val shiftLabel: String? = null,
    val secondaryHint: String? = null,
    val outputText: String = primaryLabel,
    val shiftOutputText: String = shiftLabel ?: primaryLabel.uppercase(),
    val weight: Float = 1f,
    val type: KeyType = KeyType.CHARACTER,
    val isModifier: Boolean = false,
    val altChars: List<String> = emptyList(),
)

data class KeyBounds(
    val key: KeySpec,
    val rect: RectF,
    val centerX: Float = rect.centerX(),
    val centerY: Float = rect.centerY(),
)

data class KeyboardRow(
    val keys: List<KeySpec>,
    val horizontalInsetUnits: Float = 0f,
)

/**
 * Provides full keyboard row layouts for English (US) QWERTY, Bangla Avro Phonetic,
 * authentic Bangla Probhat (Normal & Shift Unicode mapping), optional dedicated
 * number row, long-press key alternatives, and Symbol layers.
 */
object ProbhatLayout {

    private val latinNumberRow = KeyboardRow(
        keys = listOf(
            KeySpec("n_1", "1", "1", null, "1", "1", altChars = listOf("¹", "½", "⅓", "¼")),
            KeySpec("n_2", "2", "2", null, "2", "2", altChars = listOf("²", "⅔")),
            KeySpec("n_3", "3", "3", null, "3", "3", altChars = listOf("³", "¾")),
            KeySpec("n_4", "4", "4", null, "4", "4", altChars = listOf("⁴", "৳")),
            KeySpec("n_5", "5", "5", null, "5", "5", altChars = listOf("⁵", "‰")),
            KeySpec("n_6", "6", "6", null, "6", "6", altChars = listOf("⁶")),
            KeySpec("n_7", "7", "7", null, "7", "7", altChars = listOf("⁷")),
            KeySpec("n_8", "8", "8", null, "8", "8", altChars = listOf("⁸", "∞")),
            KeySpec("n_9", "9", "9", null, "9", "9", altChars = listOf("⁹")),
            KeySpec("n_0", "0", "0", null, "0", "0", altChars = listOf("⁰", "°")),
        )
    )

    private val latinRow1 = KeyboardRow(
        keys = listOf(
            KeySpec("q", "q", "Q", "1", "q", "Q", altChars = listOf("1", "@")),
            KeySpec("w", "w", "W", "2", "w", "W", altChars = listOf("2", "#")),
            KeySpec("e", "e", "E", "3", "e", "E", altChars = listOf("3", "é", "è", "ê", "€")),
            KeySpec("r", "r", "R", "4", "r", "R", altChars = listOf("4", "®")),
            KeySpec("t", "t", "T", "5", "t", "T", altChars = listOf("5", "™")),
            KeySpec("y", "y", "Y", "6", "y", "Y", altChars = listOf("6", "¥")),
            KeySpec("u", "u", "U", "7", "u", "U", altChars = listOf("7", "ú", "ü", "û")),
            KeySpec("i", "i", "I", "8", "i", "I", altChars = listOf("8", "í", "ï", "î")),
            KeySpec("o", "o", "O", "9", "o", "O", altChars = listOf("9", "ó", "ö", "ô")),
            KeySpec("p", "p", "P", "0", "p", "P", altChars = listOf("0", "π")),
        )
    )

    private val latinRow2 = KeyboardRow(
        keys = listOf(
            KeySpec("a", "a", "A", null, "a", "A", altChars = listOf("@", "æ", "á", "à", "â", "ä")),
            KeySpec("s", "s", "S", null, "s", "S", altChars = listOf("$", "§", "ß", "ś")),
            KeySpec("d", "d", "D", null, "d", "D", altChars = listOf("&", "°")),
            KeySpec("f", "f", "F", null, "f", "F", altChars = listOf("-")),
            KeySpec("g", "g", "G", null, "g", "G", altChars = listOf("+")),
            KeySpec("h", "h", "H", null, "h", "H", altChars = listOf("(")),
            KeySpec("j", "j", "J", null, "j", "J", altChars = listOf(")")),
            KeySpec("k", "k", "K", null, "k", "K", altChars = listOf("/")),
            KeySpec("l", "l", "L", null, "l", "L", altChars = listOf("_")),
        ),
        horizontalInsetUnits = 0.5f,
    )

    private val latinRow3 = KeyboardRow(
        keys = listOf(
            KeySpec("shift", "⇧", weight = 1.5f, type = KeyType.SHIFT, isModifier = true, outputText = ""),
            KeySpec("z", "z", "Z", null, "z", "Z", altChars = listOf("*")),
            KeySpec("x", "x", "X", null, "x", "X", altChars = listOf("\"")),
            KeySpec("c", "c", "C", null, "c", "C", altChars = listOf("'", "ç", "©")),
            KeySpec("v", "v", "V", null, "v", "V", altChars = listOf(":")),
            KeySpec("b", "b", "B", null, "b", "B", altChars = listOf(";")),
            KeySpec("n", "n", "N", null, "n", "N", altChars = listOf("!", "ñ")),
            KeySpec("m", "m", "M", null, "m", "M", altChars = listOf("?")),
            KeySpec("backspace", "⌫", weight = 1.5f, type = KeyType.BACKSPACE, isModifier = true, outputText = ""),
        )
    )

    // -------------------------------------------------------------------------
    // Bangla Avro Phonetic QWERTY rows with direct Bangla & conjunct long-press alts
    // -------------------------------------------------------------------------

    private val avroRow1 = KeyboardRow(
        keys = listOf(
            KeySpec("q", "q", "Q", "1", "q", "Q", altChars = listOf("1", "ক", "@")),
            KeySpec("w", "w", "W", "2", "w", "W", altChars = listOf("2", "ও", "্ব")),
            KeySpec("e", "e", "E", "3", "e", "E", altChars = listOf("ে", "এ", "ৈ", "ঐ", "3")),
            KeySpec("r", "r", "R", "4", "r", "R", altChars = listOf("র", "ড়", "্র", "র্", "4")),
            KeySpec("t", "t", "T", "5", "t", "T", altChars = listOf("ত", "ট", "থ", "ঠ", "ৎ", "5")),
            KeySpec("y", "y", "Y", "6", "y", "Y", altChars = listOf("য়", "য", "্য", "6")),
            KeySpec("u", "u", "U", "7", "u", "U", altChars = listOf("ু", "উ", "ূ", "ঊ", "7")),
            KeySpec("i", "i", "I", "8", "i", "I", altChars = listOf("ি", "ই", "ঈ", "ী", "8")),
            KeySpec("o", "o", "O", "9", "o", "O", altChars = listOf("ো", "ও", "ৌ", "ঔ", "9")),
            KeySpec("p", "p", "P", "0", "p", "P", altChars = listOf("প", "ফ", "প্ত", "0")),
        )
    )

    private val avroRow2 = KeyboardRow(
        keys = listOf(
            KeySpec("a", "a", "A", null, "a", "A", altChars = listOf("া", "অ", "আ", "@")),
            KeySpec("s", "s", "S", null, "s", "S", altChars = listOf("স", "শ", "ষ", "স্ত", "$")),
            KeySpec("d", "d", "D", null, "d", "D", altChars = listOf("দ", "ড", "ধ", "ঢ")),
            KeySpec("f", "f", "F", null, "f", "F", altChars = listOf("ফ", "্র")),
            KeySpec("g", "g", "G", null, "g", "G", altChars = listOf("গ", "ঘ", "জ্ঞ")),
            KeySpec("h", "h", "H", null, "h", "H", altChars = listOf("হ", "ঃ", "হ্ন")),
            KeySpec("j", "j", "J", null, "j", "J", altChars = listOf("জ", "ঝ", "জ্ঞ")),
            KeySpec("k", "k", "K", null, "k", "K", altChars = listOf("ক", "ক্ষ", "ক্ত", "খ")),
            KeySpec("l", "l", "L", null, "l", "L", altChars = listOf("ল", "ল্ল", "ং")),
        ),
        horizontalInsetUnits = 0.5f,
    )

    private val avroRow3 = KeyboardRow(
        keys = listOf(
            KeySpec("shift", "⇧", weight = 1.5f, type = KeyType.SHIFT, isModifier = true, outputText = ""),
            KeySpec("z", "z", "Z", null, "z", "Z", altChars = listOf("য", "্য", "ঁ")),
            KeySpec("x", "x", "X", null, "x", "X", altChars = listOf("ক্ষ", "ক্স")),
            KeySpec("c", "c", "C", null, "c", "C", altChars = listOf("চ", "ছ", "চ্চ")),
            KeySpec("v", "v", "V", null, "v", "V", altChars = listOf("ভ", "ভ্র")),
            KeySpec("b", "b", "B", null, "b", "B", altChars = listOf("ব", "ভ", "ম্ব")),
            KeySpec("n", "n", "N", null, "n", "N", altChars = listOf("ন", "ণ", "ন্ত", "ন্দ", "ঙ")),
            KeySpec("m", "m", "M", null, "m", "M", altChars = listOf("ম", "ম্প", "ম্ভ")),
            KeySpec("backspace", "⌫", weight = 1.5f, type = KeyType.BACKSPACE, isModifier = true, outputText = ""),
        )
    )

    // -------------------------------------------------------------------------
    // Authentic Bangla Probhat (Normal & Shift layers + long-press alternatives)
    // -------------------------------------------------------------------------

    private val probhatNumRow = KeyboardRow(
        keys = listOf(
            KeySpec("p_1", "১", "ং", null, "১", "ং", altChars = listOf("1", "ং")),
            KeySpec("p_2", "২", "ঁ", null, "২", "ঁ", altChars = listOf("2", "ঁ")),
            KeySpec("p_3", "৩", "ঃ", null, "৩", "ঃ", altChars = listOf("3", "ঃ")),
            KeySpec("p_4", "৪", "ৎ", null, "৪", "ৎ", altChars = listOf("4", "৳", "ৎ")),
            KeySpec("p_5", "৫", "ঙ", null, "৫", "ঙ", altChars = listOf("5", "ঙ")),
            KeySpec("p_6", "৬", "ঞ", null, "৬", "ঞ", altChars = listOf("6", "ঞ")),
            KeySpec("p_7", "৭", "ঋ", null, "৭", "ঋ", altChars = listOf("7", "ঋ")),
            KeySpec("p_8", "৮", "ৃ", null, "৮", "ৃ", altChars = listOf("8", "ৃ")),
            KeySpec("p_9", "৯", "ৈ", null, "৯", "ৈ", altChars = listOf("9", "ৈ")),
            KeySpec("p_0", "০", "ৌ", null, "০", "ৌ", altChars = listOf("0", "ৌ")),
        )
    )

    private val probhatRow1 = KeyboardRow(
        keys = listOf(
            KeySpec("p_q", "দ", "ধ", "ধ", "দ", "ধ", weight = 10f / 11f, altChars = listOf("ধ", "দ্দ", "দ্ধ", "দ্ব")),
            KeySpec("p_w", "ূ", "ঊ", "ঊ", "ূ", "ঊ", weight = 10f / 11f, altChars = listOf("ঊ", "ু", "উ")),
            KeySpec("p_e", "ী", "ঈ", "ঈ", "ী", "ঈ", weight = 10f / 11f, altChars = listOf("ঈ", "ি", "ই")),
            KeySpec("p_r", "র", "ড়", "ড়", "র", "ড়", weight = 10f / 11f, altChars = listOf("ড়", "্র", "র্")),
            KeySpec("p_t", "ট", "ঠ", "ঠ", "ট", "ঠ", weight = 10f / 11f, altChars = listOf("ঠ", "ট্ট", "ষ্ট")),
            KeySpec("p_y", "এ", "ঐ", "ঐ", "এ", "ঐ", weight = 10f / 11f, altChars = listOf("ঐ", "ে", "ৈ")),
            KeySpec("p_u", "ু", "উ", "উ", "ু", "উ", weight = 10f / 11f, altChars = listOf("উ", "ূ", "ঊ")),
            KeySpec("p_i", "ি", "ই", "ই", "ি", "ই", weight = 10f / 11f, altChars = listOf("ই", "ঈ", "ী")),
            KeySpec("p_o", "ও", "ঔ", "ঔ", "ও", "ঔ", weight = 10f / 11f, altChars = listOf("ঔ", "ো", "ৌ")),
            KeySpec("p_p", "প", "ফ", "ফ", "প", "ফ", weight = 10f / 11f, altChars = listOf("ফ", "প্ত", "স্প")),
            KeySpec("p_lb", "ে", "ৈ", "ৈ", "ে", "ৈ", weight = 10f / 11f, altChars = listOf("ৈ", "এ", "ঐ")),
        )
    )

    private val probhatRow2 = KeyboardRow(
        keys = listOf(
            KeySpec("p_a", "া", "অ", "অ", "া", "অ", altChars = listOf("অ", "আ", "াঁ")),
            KeySpec("p_s", "স", "ষ", "ষ", "স", "ষ", altChars = listOf("ষ", "শ", "স্ত", "স্প")),
            KeySpec("p_d", "ড", "ঢ", "ঢ", "ড", "ঢ", altChars = listOf("ঢ", "ড়", "ঢ়")),
            KeySpec("p_f", "ত", "থ", "থ", "ত", "থ", altChars = listOf("থ", "ৎ", "ত্ত", "ন্ত")),
            KeySpec("p_g", "গ", "ঘ", "ঘ", "গ", "ঘ", altChars = listOf("ঘ", "জ্ঞ", "ঙ্গ")),
            KeySpec("p_h", "হ", "ঃ", "ঃ", "হ", "ঃ", altChars = listOf("ঃ", "হ্ম", "হ্ন")),
            KeySpec("p_j", "জ", "ঝ", "ঝ", "জ", "ঝ", altChars = listOf("ঝ", "জ্ঞ", "জ্জ")),
            KeySpec("p_k", "ক", "খ", "খ", "ক", "খ", altChars = listOf("ক্ষ", "ক্ত", "খ", "ঙ্ক")),
            KeySpec("p_l", "ল", "ং", "ং", "ল", "ং", altChars = listOf("ং", "ল্ল", "ল্প")),
            KeySpec("p_rb", "ো", "ৌ", "ৌ", "ো", "ৌ", altChars = listOf("ৌ", "ও", "ঔ")),
        )
    )

    private val probhatRow3 = KeyboardRow(
        keys = listOf(
            KeySpec("shift", "⇧", weight = 1.3f, type = KeyType.SHIFT, isModifier = true, outputText = ""),
            KeySpec("p_z", "য়", "য", "য", "য়", "য", weight = 7.4f / 8f, altChars = listOf("য", "্য")),
            KeySpec("p_x", "শ", "ঢ়", "ঢ়", "শ", "ঢ়", weight = 7.4f / 8f, altChars = listOf("ঢ়", "ষ", "শ্চ")),
            KeySpec("p_c", "চ", "ছ", "ছ", "চ", "ছ", weight = 7.4f / 8f, altChars = listOf("ছ", "চ্চ", "চ্ছ")),
            KeySpec("p_v", "আ", "ঋ", "ঋ", "আ", "ঋ", weight = 7.4f / 8f, altChars = listOf("ঋ", "অ", "া")),
            KeySpec("p_b", "ব", "ভ", "ভ", "ব", "ভ", weight = 7.4f / 8f, altChars = listOf("ভ", "ব্ব", "ম্ব")),
            KeySpec("p_n", "ন", "ণ", "ণ", "ন", "ণ", weight = 7.4f / 8f, altChars = listOf("ণ", "ন্ত", "ন্দ")),
            KeySpec("p_m", "ম", "ৃ", "ৃ", "ম", "ৃ", weight = 7.4f / 8f, altChars = listOf("ৃ", "ম্প", "ম্ভ")),
            KeySpec("p_has", "্", "ৎ", "ৎ", "্", "ৎ", weight = 7.4f / 8f, altChars = listOf("ৎ", "ঁ", "ং", "ঃ")),
            KeySpec("backspace", "⌫", weight = 1.3f, type = KeyType.BACKSPACE, isModifier = true, outputText = ""),
        )
    )

    private fun bottomRow(mode: KeyboardLanguageMode, isSymbols: Boolean): KeyboardRow {
        val leftSwitch = if (isSymbols) {
            KeySpec(
                id = "abc",
                primaryLabel = if (mode == KeyboardLanguageMode.BANGLA_PROBHAT) "কখগ" else "ABC",
                weight = 1.4f,
                type = KeyType.SYMBOLS_SWITCH,
                isModifier = true,
                outputText = "",
            )
        } else {
            KeySpec("sym", "?123", weight = 1.4f, type = KeyType.SYMBOLS_SWITCH, isModifier = true, outputText = "")
        }
        val periodChar = if (mode == KeyboardLanguageMode.ENGLISH_QWERTY) "." else "।"
        val periodAlts = if (mode == KeyboardLanguageMode.ENGLISH_QWERTY) {
            listOf(",", "?", "!", ":", ";", "-", "\"", "'")
        } else {
            listOf(".", ",", "?", "!", ":", ";", "-", "৳")
        }
        return KeyboardRow(
            keys = listOf(
                leftSwitch,
                KeySpec(
                    id = "emoji_key",
                    primaryLabel = "😊",
                    shiftLabel = "😊",
                    outputText = "",
                    shiftOutputText = "",
                    weight = 1.0f,
                    type = KeyType.EMOJI,
                    isModifier = true,
                ),
                KeySpec(
                    id = "comma",
                    primaryLabel = ",",
                    shiftLabel = ",",
                    outputText = ",",
                    shiftOutputText = ",",
                    weight = 0.9f,
                    type = KeyType.COMMA,
                    isModifier = true,
                    altChars = listOf(";", "(", ")", "\""),
                ),
                KeySpec("space", mode.spaceLabel, mode.spaceLabel, null, " ", " ", weight = 4.3f, type = KeyType.SPACE, isModifier = false),
                KeySpec(
                    id = "period",
                    primaryLabel = periodChar,
                    shiftLabel = periodChar,
                    outputText = periodChar,
                    shiftOutputText = periodChar,
                    weight = 0.9f,
                    type = KeyType.PERIOD,
                    isModifier = true,
                    altChars = periodAlts,
                ),
                KeySpec("enter", "↵", weight = 1.5f, type = KeyType.ENTER, isModifier = true, outputText = ""),
            )
        )
    }

    private val symbols1Row1 = KeyboardRow(
        keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").map {
            KeySpec("s1_$it", it, it, null, it, it)
        }
    )

    private val symbols1Row2 = KeyboardRow(
        keys = listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/").map {
            KeySpec("s1_$it", it, it, null, it, it)
        }
    )

    private val symbols1Row3 = KeyboardRow(
        keys = listOf(
            KeySpec("sym2", "=\\<", weight = 1.5f, type = KeyType.SYMBOLS_SWITCH, isModifier = true, outputText = ""),
            KeySpec("s1_star", "*", "*", null, "*", "*"),
            KeySpec("s1_quot", "\"", "\"", null, "\"", "\""),
            KeySpec("s1_apos", "'", "'", null, "'", "'"),
            KeySpec("s1_colon", ":", ":", null, ":", ":"),
            KeySpec("s1_semi", ";", ";", null, ";", ";"),
            KeySpec("s1_bang", "!", "!", null, "!", "!"),
            KeySpec("s1_qmark", "?", "?", null, "?", "?"),
            KeySpec("backspace", "⌫", weight = 1.5f, type = KeyType.BACKSPACE, isModifier = true, outputText = ""),
        )
    )

    private val symbols2Row1 = KeyboardRow(
        keys = listOf("~", "`", "|", "•", "√", "π", "÷", "×", "§", "৳").mapIndexed { idx, ch ->
            KeySpec("s2_r1_$idx", ch, ch, null, ch, ch)
        }
    )

    private val symbols2Row2 = KeyboardRow(
        keys = listOf("£", "€", "¥", "^", "°", "=", "{", "}", "\\", "%").mapIndexed { idx, ch ->
            KeySpec("s2_r2_$idx", ch, ch, null, ch, ch)
        }
    )

    private val symbols2Row3 = KeyboardRow(
        keys = listOf(
            KeySpec("sym1_back", "?123", weight = 1.5f, type = KeyType.SYMBOLS_SWITCH, isModifier = true, outputText = ""),
            KeySpec("s2_copy", "©", "©", null, "©", "©"),
            KeySpec("s2_reg", "®", "®", null, "®", "®"),
            KeySpec("s2_tm", "™", "™", null, "™", "™"),
            KeySpec("s2_lbr", "[", "[", null, "[", "["),
            KeySpec("s2_rbr", "]", "]", null, "]", "]"),
            KeySpec("s2_lt", "<", "<", null, "<", "<"),
            KeySpec("s2_gt", ">", ">", null, ">", ">"),
            KeySpec("backspace", "⌫", weight = 1.5f, type = KeyType.BACKSPACE, isModifier = true, outputText = ""),
        )
    )

    fun rowsFor(
        mode: KeyboardLanguageMode,
        layer: KeyboardLayer,
        showNumberRow: Boolean = true,
    ): List<KeyboardRow> {
        return when (layer) {
            KeyboardLayer.SYMBOLS_1 -> listOf(
                symbols1Row1,
                symbols1Row2,
                symbols1Row3,
                bottomRow(mode, isSymbols = true),
            )
            KeyboardLayer.SYMBOLS_2 -> listOf(
                symbols2Row1,
                symbols2Row2,
                symbols2Row3,
                bottomRow(mode, isSymbols = true),
            )
            KeyboardLayer.PRIMARY -> when (mode) {
                KeyboardLanguageMode.ENGLISH_QWERTY -> buildList {
                    if (showNumberRow) add(latinNumberRow)
                    add(latinRow1)
                    add(latinRow2)
                    add(latinRow3)
                    add(bottomRow(mode, isSymbols = false))
                }
                KeyboardLanguageMode.BANGLA_AVRO -> buildList {
                    if (showNumberRow) add(latinNumberRow)
                    add(avroRow1)
                    add(avroRow2)
                    add(avroRow3)
                    add(bottomRow(mode, isSymbols = false))
                }
                KeyboardLanguageMode.BANGLA_PROBHAT -> buildList {
                    if (showNumberRow) add(probhatNumRow)
                    add(probhatRow1)
                    add(probhatRow2)
                    add(probhatRow3)
                    add(bottomRow(mode, isSymbols = false))
                }
            }
        }
    }
}

/**
 * Lightweight, zero-allocation prefix matcher providing Gboard-style English
 * word completions in the Top Suggestion Strip.
 */
object EnglishWordSuggester {
    private val vocabulary = listOf(
        "about", "above", "across", "actually", "after", "again", "against", "almost", "already", "also",
        "always", "amazing", "among", "another", "answer", "anyone", "anything", "around", "awesome",
        "back", "because", "before", "being", "believe", "best", "better", "between", "birthday", "both",
        "bring", "brother", "build", "business", "call", "came", "can't", "change", "check", "class",
        "close", "coffee", "come", "coming", "complete", "congratulations", "could", "course", "create",
        "currently", "custom", "daily", "definitely", "design", "didn't", "different", "dinner", "does",
        "doesn't", "doing", "done", "don't", "download", "drive", "during", "each", "early", "email",
        "enjoy", "enough", "evening", "every", "everyone", "everything", "exactly", "example", "excited",
        "family", "fast", "feel", "feeling", "finally", "find", "finish", "first", "follow", "forget",
        "forward", "found", "friday", "friend", "friends", "from", "funny", "future", "game", "getting",
        "give", "glad", "going", "good", "goodbye", "great", "group", "guess", "happy", "have", "having",
        "head", "health", "hear", "hello", "help", "here", "home", "hope", "hours", "house", "however",
        "idea", "important", "include", "inside", "instead", "interesting", "internet", "into", "invite",
        "just", "keep", "keyboard", "kind", "know", "language", "last", "late", "later", "learn", "leave",
        "left", "let's", "life", "light", "like", "line", "listen", "little", "live", "long", "look",
        "looking", "love", "lunch", "made", "make", "making", "many", "maybe", "mean", "meeting", "message",
        "might", "minute", "minutes", "miss", "mobile", "monday", "money", "month", "more", "morning",
        "most", "mother", "move", "movie", "much", "music", "must", "name", "near", "need", "never",
        "next", "nice", "night", "nothing", "notice", "number", "office", "often", "okay", "once", "only",
        "open", "order", "other", "outside", "over", "page", "part", "party", "people", "perfect", "person",
        "phone", "photo", "picture", "place", "plan", "please", "point", "possible", "pretty", "probably",
        "problem", "project", "question", "quick", "quickly", "quite", "ready", "real", "really", "reason",
        "receive", "remember", "reply", "right", "room", "same", "saturday", "school", "search", "second",
        "send", "sending", "service", "settings", "share", "should", "show", "since", "sister", "sleep",
        "small", "smile", "some", "someone", "something", "sometimes", "soon", "sorry", "sound", "space",
        "speak", "special", "start", "started", "still", "stop", "story", "study", "sunday", "super",
        "support", "sure", "switch", "system", "take", "taking", "talk", "talking", "team", "tell", "text",
        "thank", "thanks", "that", "that's", "their", "them", "then", "there", "these", "they", "thing",
        "things", "think", "thinking", "this", "those", "though", "thought", "through", "thursday", "time",
        "today", "together", "tomorrow", "tonight", "touch", "travel", "true", "trust", "tuesday", "turn",
        "under", "understand", "until", "update", "usually", "very", "video", "visit", "wait", "waiting",
        "want", "watch", "water", "wednesday", "week", "weekend", "welcome", "well", "what", "what's",
        "when", "where", "which", "while", "will", "with", "without", "wonderful", "word", "work", "working",
        "world", "would", "write", "writing", "wrong", "year", "years", "yesterday", "you're", "your",
        "am", "are", "can", "for", "good", "great", "have", "hello", "how", "i'm", "let", "need", "now",
        "ok", "okay", "please", "see", "soon", "sure", "thank", "thanks", "the", "there", "was", "will", "yes", "you",
    ).distinct().sorted()

    val starterWords: List<String> = listOf(
        "I",
        "Hello",
        "Thanks",
        "How",
        "Yes",
        "Okay",
        "Please",
        "Sure",
    )

    private val nextWordMap: Map<String, List<String>> = mapOf(
        "i" to listOf("am", "will", "have", "think", "need", "was", "can"),
        "i'm" to listOf("good", "fine", "sorry", "on", "ready", "here"),
        "hello" to listOf("there", "everyone", "friend", "how", "thanks"),
        "hi" to listOf("there", "everyone", "how", "friend"),
        "thanks" to listOf("so", "a lot", "for", "again", "everyone"),
        "thank" to listOf("you", "you!", "god", "so"),
        "how" to listOf("are", "is", "was", "do", "about", "many"),
        "are" to listOf("you", "we", "they", "there"),
        "you" to listOf("are", "can", "have", "know", "want", "soon"),
        "yes" to listOf("I", "please", "sure", "definitely", "thanks"),
        "no" to listOf("problem", "worries", "thanks", "way"),
        "okay" to listOf("sounds", "great", "sure", "let's", "got"),
        "ok" to listOf("sounds", "great", "sure", "thanks"),
        "please" to listOf("let", "send", "check", "help", "wait"),
        "sure" to listOf("I", "no", "thing", "let's", "sounds"),
        "good" to listOf("morning", "night", "idea", "luck", "job"),
        "happy" to listOf("birthday", "to", "new", "weekend"),
        "see" to listOf("you", "soon", "tomorrow", "later"),
        "can" to listOf("you", "we", "I", "do"),
        "what" to listOf("are", "is", "do", "about", "time"),
        "let's" to listOf("go", "meet", "start", "talk", "check"),
    )

    fun predictNext(lastCommittedWord: String): List<String> {
        val clean = lastCommittedWord.trim()
            .trimEnd('.', ',', '?', '!', ':', ';')
            .lowercase()
        if (clean.isEmpty()) return starterWords
        nextWordMap[clean]?.let { return it }
        return starterWords.filter { !it.equals(clean, ignoreCase = true) }
    }

    fun suggest(prefix: String, maxResults: Int = 4): List<String> {
        val clean = prefix.trim()
        if (clean.isEmpty()) return emptyList()
        val lower = clean.lowercase()
        val capitalizeFirst = clean[0].isUpperCase()
        val matches = ArrayList<String>(maxResults)
        for (word in vocabulary) {
            if (word.startsWith(lower) && word != lower) {
                val formatted = if (capitalizeFirst) {
                    word.replaceFirstChar { it.uppercaseChar() }
                } else {
                    word
                }
                matches.add(formatted)
                if (matches.size >= maxResults) break
            }
        }
        return matches
    }

    fun suggestPills(prefix: String, maxSuggestions: Int = 4): List<CandidatePill> {
        val clean = prefix.trim()
        if (clean.isEmpty()) return emptyList()
        val completions = suggest(clean, maxResults = maxSuggestions)
        val pills = ArrayList<CandidatePill>(1 + completions.size)
        pills.add(CandidatePill(text = clean, isPrimary = true, isRawBuffer = false, commitText = clean))
        completions.forEach { word ->
            pills.add(CandidatePill(text = word, isPrimary = false, isRawBuffer = false, commitText = word))
        }
        return pills
    }
}

object CandidatePredictor {

    fun preTypingPills(
        mode: KeyboardLanguageMode,
        lastCommittedWord: String,
    ): List<CandidatePill> {
        val words = when (mode) {
            KeyboardLanguageMode.ENGLISH_QWERTY -> EnglishWordSuggester.predictNext(lastCommittedWord)
            KeyboardLanguageMode.BANGLA_AVRO, KeyboardLanguageMode.BANGLA_PROBHAT ->
                BanglaLexicon.predictNext(lastCommittedWord)
        }
        return words.mapIndexed { idx, word ->
            CandidatePill(
                text = word,
                isPrimary = idx == 0,
                isRawBuffer = false,
                commitText = word,
            )
        }
    }

    fun probhatTypingPills(
        banglaPrefix: String,
        lastCommittedWord: String,
    ): List<CandidatePill> {
        val clean = banglaPrefix.trim()
        if (clean.isEmpty()) return preTypingPills(KeyboardLanguageMode.BANGLA_PROBHAT, lastCommittedWord)
        val suggestions = BanglaLexicon.suggestProbhatCompletions(clean, maxResults = 4)
        return suggestions.mapIndexed { idx, word ->
            CandidatePill(
                text = word,
                isPrimary = idx == 0,
                isRawBuffer = false,
                commitText = word,
            )
        }
    }
}

