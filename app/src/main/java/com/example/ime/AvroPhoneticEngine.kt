package com.example.ime

/**
 * Represents a pill in the Top Suggestion & Candidate Taskbar.
 */
data class CandidatePill(
    val text: String,
    val isPrimary: Boolean = false,
    val isRawBuffer: Boolean = false,
    val commitText: String = text,
)

/**
 * Complete Bangla Avro Phonetic transliteration engine with composing word buffer,
 * longest-match multi-character digraph rules (`ch` -> `ছ`, `c` -> `চ`, `kSh`/`x` -> `ক্ষ`, `jng`/`gg` -> `জ্ঞ`),
 * context-sensitive vowels & kars, automatic consonant-cluster hasanta (`্`),
 * Reph/Ra-phala/Ya-phala/Ba-phala, and 550+ word dictionary candidate generation.
 */
class AvroPhoneticEngine {

    private val rawBuffer = StringBuilder()

    val isComposing: Boolean
        get() = rawBuffer.isNotEmpty()

    val currentRaw: String
        get() = rawBuffer.toString()

    fun appendChar(ch: Char): String {
        rawBuffer.append(ch)
        return bestTransliteration()
    }

    fun backspace(): String {
        if (rawBuffer.isNotEmpty()) {
            rawBuffer.deleteCharAt(rawBuffer.length - 1)
        }
        return if (rawBuffer.isEmpty()) "" else bestTransliteration()
    }

    fun clear() {
        rawBuffer.setLength(0)
    }

    fun currentTransliteration(): String {
        return if (rawBuffer.isEmpty()) "" else transliterate(rawBuffer.toString())
    }

    fun bestTransliteration(): String {
        if (rawBuffer.isEmpty()) return ""
        val raw = rawBuffer.toString()
        return BanglaLexicon.phoneticOverrides[raw.lowercase()]?.firstOrNull() ?: transliterate(raw)
    }

    /**
     * Generates pills for the Suggestion & Candidate Bar while composing in Avro Bangla mode:
     * - Pill 0: subtle raw Roman buffer (`chobi`)
     * - Pill 1: highlighted primary Bangla word (`ছবি`)
     * - Pill 2..5: up to 4 dictionary/phonetic variations (`ছবিটি`, `ছবির`, `ছবিগুলো`, `চবি`)
     */
    fun getCandidatePills(): List<CandidatePill> {
        val raw = rawBuffer.toString()
        if (raw.isEmpty()) return emptyList()

        val lower = raw.lowercase()
        val overrides = BanglaLexicon.phoneticOverrides[lower].orEmpty()
        val rulePrimary = transliterate(raw)
        val primary = overrides.firstOrNull() ?: rulePrimary

        val variations = linkedSetOf<String>()
        fun addVariation(word: String) {
            if (word.isNotEmpty() && word != primary && word != raw && variations.size < 4) {
                variations.add(word)
            }
        }

        // 1) Secondary phonetic overrides and rule result if overridden
        overrides.drop(1).forEach { addVariation(it) }
        addVariation(rulePrimary)

        // 2) Up to 3 prefix expansions from the 550+ word Bangla lexicon (leaving room for phonetic alternates)
        val dictMatches = BanglaLexicon.suggestVariations(primary, maxVariations = 4)
        dictMatches.take(3).forEach { addVariation(it) }

        // 3) Phonetic ambiguity alternates (e.g. chobi -> চবি, smriti -> স্মৃতি, trailing o -> ো)
        if (raw.contains("ch") && !raw.contains("chh")) {
            val idx = raw.indexOf("ch")
            val alt = raw.substring(0, idx) + "c" + raw.substring(idx + 2)
            addVariation(transliterate(alt))
        }
        if (lower.contains("ri") && !lower.contains("rri")) {
            val idx = lower.indexOf("ri")
            if (idx > 0 && isConsonantChar(raw[idx - 1])) {
                val alt = raw.substring(0, idx) + "rri" + raw.substring(idx + 2)
                addVariation(transliterate(alt))
            }
        }
        if (raw.endsWith("o") && raw.length >= 2 && !raw.endsWith("oo") && !raw.endsWith("Oo")) {
            addVariation(transliterate(raw.dropLast(1) + "O"))
        }
        if (lower.contains("o") && !raw.contains("O")) {
            val firstMedialIdx = findFirstMedialO(raw)
            if (firstMedialIdx > 0) {
                val alt = raw.substring(0, firstMedialIdx) + "O" + raw.substring(firstMedialIdx + 1)
                addVariation(transliterate(alt))
            }
        }

        // Fill remaining slots from dictionary prefix expansions
        dictMatches.drop(3).forEach { addVariation(it) }

        // 4) Additional prefix matches from common phonetic vocabulary when still < 4 variations
        if (lower.length >= 2 && variations.size < 4) {
            for ((key, words) in BanglaLexicon.phoneticOverrides) {
                if (key.startsWith(lower) && key != lower) {
                    words.firstOrNull()?.let { addVariation(it) }
                    if (variations.size >= 4) break
                }
            }
        }

        val pills = ArrayList<CandidatePill>(2 + variations.size)
        pills.add(CandidatePill(text = raw, isPrimary = false, isRawBuffer = true, commitText = raw))
        pills.add(CandidatePill(text = primary, isPrimary = true, isRawBuffer = false, commitText = primary))
        variations.take(4).forEach { variant ->
            pills.add(CandidatePill(text = variant, isPrimary = false, isRawBuffer = false, commitText = variant))
        }
        return pills
    }

    /**
     * String convenience wrapper preserving existing callers & unit tests.
     */
    fun getCandidates(): List<String> {
        val raw = rawBuffer.toString()
        if (raw.isEmpty()) return emptyList()
        val pills = getCandidatePills()
        val ordered = linkedSetOf<String>()
        pills.filterNot { it.isRawBuffer }.forEach { ordered.add(it.text) }
        ordered.add(raw)
        return ordered.toList()
    }

    private fun findFirstMedialO(raw: String): Int {
        for (i in 1 until raw.length - 1) {
            if (raw[i] == 'o' && isConsonantChar(raw[i - 1])) {
                return i
            }
        }
        return -1
    }

    fun transliterate(input: String): String {
        if (input.isEmpty()) return ""
        val out = StringBuilder()
        var i = 0
        var prevWasConsonant = false
        var prevCanJoinRight = false

        fun emitConsonant(bangla: String, canJoinLeft: Boolean, canJoinRight: Boolean) {
            if (canJoinLeft && prevWasConsonant && prevCanJoinRight) {
                out.append('\u09CD')
            }
            out.append(bangla)
            prevWasConsonant = true
            prevCanJoinRight = canJoinRight
        }

        while (i < input.length) {
            // 1. Highest priority: Rri vowel/kar ("rri") before "rr" or "r"
            if (input.startsWith("rri", i)) {
                out.append(if (prevWasConsonant) "\u09C3" else "\u098B")
                i += 3
                prevWasConsonant = false
                prevCanJoinRight = false
                continue
            }

            // 2. Context-sensitive "ng" before non-g/k letters (must check nggh/ngkh/ngg/ngk first)
            var matched = false
            for (rule in clusterRules) {
                if (input.startsWith(rule.latin, i)) {
                    emitConsonant(rule.bangla, rule.canJoinLeft, rule.canJoinRight)
                    i += rule.latin.length
                    matched = true
                    break
                }
            }
            if (matched) continue

            if (input.startsWith("ng", i)) {
                val nextCh = input.getOrNull(i + 2)
                if (nextCh != null && isVowelChar(nextCh)) {
                    emitConsonant("\u0999", canJoinLeft = true, canJoinRight = true) // ঙ before vowels
                } else {
                    emitConsonant("\u0982", canJoinLeft = false, canJoinRight = false) // ং coda (e.g. bangla, rong)
                }
                i += 2
                continue
            }

            // 3. Explicit Khanda Ta (t`) & explicit Hasanta (,,) before single 't'
            if (input.startsWith("t`", i)) {
                out.append('\u09CE') // ৎ
                i += 2
                prevWasConsonant = true
                prevCanJoinRight = false
                continue
            }
            if (input.startsWith(",,", i)) {
                out.append('\u09CD')
                i += 2
                prevWasConsonant = false
                prevCanJoinRight = false
                continue
            }

            // 4. Multi-char & single-char consonant rules (longest match first)
            for (rule in consonantRules) {
                if (input.startsWith(rule.latin, i)) {
                    emitConsonant(rule.bangla, rule.canJoinLeft, rule.canJoinRight)
                    i += rule.latin.length
                    matched = true
                    break
                }
            }
            if (matched) continue

            // 5. Context-sensitive Ya-phala / য় ('y', 'Y', 'Z') and Ba-phala / ও ('w', 'W')
            val ch = input[i]
            if (ch == 'y' || ch == 'Y' || ch == 'Z') {
                if ((ch == 'y' || ch == 'Z') && prevWasConsonant && prevCanJoinRight) {
                    out.append("\u09CD\u09AF") // Ya-phala (্য)
                    prevWasConsonant = true
                    prevCanJoinRight = false
                } else {
                    out.append('\u09DF') // য় (between/after vowels or word-initial)
                    prevWasConsonant = true
                    prevCanJoinRight = false
                }
                i += 1
                continue
            }
            if (ch == 'w' || ch == 'W') {
                if (ch == 'w' && prevWasConsonant && prevCanJoinRight) {
                    out.append("\u09CD\u09AC") // Ba-phala (্ব)
                    prevWasConsonant = true
                    prevCanJoinRight = false
                } else {
                    out.append('\u0993') // ও
                    prevWasConsonant = false
                    prevCanJoinRight = false
                }
                i += 1
                continue
            }

            // 6. Vowels & Kar signs (longest match first)
            for (vRule in vowelRules) {
                if (input.startsWith(vRule.latin, i)) {
                    out.append(if (prevWasConsonant) vRule.kar else vRule.independent)
                    i += vRule.latin.length
                    prevWasConsonant = false
                    prevCanJoinRight = false
                    matched = true
                    break
                }
            }
            if (matched) continue

            // 7. Special signs, digits, punctuation & single consonants
            when {
                ch == '^' -> {
                    out.append('\u0981') // Chandrabindu (ঁ)
                    i += 1
                    prevWasConsonant = false
                    prevCanJoinRight = false
                }
                ch == ':' -> {
                    out.append('\u0983') // Bisarga (ঃ)
                    i += 1
                    prevWasConsonant = false
                    prevCanJoinRight = false
                }
                ch == '.' && input.startsWith("...", i) -> {
                    out.append("...")
                    i += 3
                    prevWasConsonant = false
                    prevCanJoinRight = false
                }
                ch == '.' -> {
                    out.append('\u0964') // Dari (।)
                    i += 1
                    prevWasConsonant = false
                    prevCanJoinRight = false
                }
                ch == '$' -> {
                    out.append('\u09F3') // Taka (৳)
                    i += 1
                    prevWasConsonant = false
                    prevCanJoinRight = false
                }
                ch in '0'..'9' -> {
                    out.append(('০'.code + (ch - '0')).toChar())
                    i += 1
                    prevWasConsonant = false
                    prevCanJoinRight = false
                }
                else -> {
                    val single = singleConsonants[ch]
                    if (single != null) {
                        val canJoinRight = ch != 'R' // ড় does not take right conjuncts
                        emitConsonant(single, canJoinLeft = true, canJoinRight = canJoinRight)
                    } else {
                        out.append(ch)
                        prevWasConsonant = false
                        prevCanJoinRight = false
                    }
                    i += 1
                }
            }
        }
        return out.toString()
    }

    private fun isConsonantChar(ch: Char): Boolean {
        val lower = ch.lowercaseChar()
        return lower in "bcdfghjklmnpqrstvwxyz"
    }

    private fun isVowelChar(ch: Char): Boolean {
        return ch in "aAeEiIoOuU"
    }

    private data class ConsonantRule(
        val latin: String,
        val bangla: String,
        val canJoinLeft: Boolean = true,
        val canJoinRight: Boolean = true,
    )

    private data class VowelRule(
        val latin: String,
        val independent: String,
        val kar: String,
    )

    companion object {
        // Multi-char conjunct overrides checked BEFORE general "ng" / consonant decomposition
        private val clusterRules = listOf(
            ConsonantRule("shch", "শ্চ"),
            ConsonantRule("ShTh", "ষ্ঠ"),
            ConsonantRule("shth", "ষ্ঠ"),
            ConsonantRule("kShN", "ক্ষ্ণ"),
            ConsonantRule("kshn", "ক্ষ্ণ"),
            ConsonantRule("nggh", "ঙ্ঘ", canJoinLeft = false),
            ConsonantRule("ngkh", "ঙ্খ", canJoinLeft = false),
            ConsonantRule("nchh", "ঞ্ছ", canJoinLeft = false),
            ConsonantRule("kSh", "ক্ষ"),
            ConsonantRule("ksh", "ক্ষ"),
            ConsonantRule("kkh", "ক্ষ"),
            ConsonantRule("jng", "জ্ঞ"),
            ConsonantRule("j~n", "জ্ঞ"),
            ConsonantRule("g~n", "জ্ঞ"),
            ConsonantRule("jny", "জ্ঞ"),
            ConsonantRule("gg", "জ্ঞ"),
            ConsonantRule("ShT", "ষ্ট"),
            ConsonantRule("shT", "ষ্ট"),
            ConsonantRule("sht", "ষ্ট"),
            ConsonantRule("ngk", "ঙ্ক", canJoinLeft = false),
            ConsonantRule("ngg", "ঙ্গ", canJoinLeft = false),
            ConsonantRule("nch", "ঞ্চ", canJoinLeft = false),
            ConsonantRule("njh", "ঞ্ঝ", canJoinLeft = false),
            ConsonantRule("nj", "ঞ্জ", canJoinLeft = false),
            ConsonantRule("nTh", "ণ্ঠ", canJoinLeft = false),
            ConsonantRule("nT", "ণ্ট", canJoinLeft = false),
            ConsonantRule("nD", "ণ্ড", canJoinLeft = false),
            ConsonantRule("cch", "চ্ছ"),
        )

        // Digraph consonants ordered longest-match first
        private val consonantRules = listOf(
            ConsonantRule("chh", "ছ"),
            ConsonantRule("Chh", "ছ"),
            ConsonantRule("Rrh", "ঢ়", canJoinRight = false),
            ConsonantRule("ch", "ছ"),
            ConsonantRule("Ch", "ছ"),
            ConsonantRule("kh", "খ"),
            ConsonantRule("gh", "ঘ"),
            ConsonantRule("Ng", "ঙ"),
            ConsonantRule("jh", "ঝ"),
            ConsonantRule("NY", "ঞ"),
            ConsonantRule("NG", "ঞ"),
            ConsonantRule("Th", "ঠ"),
            ConsonantRule("Dh", "ঢ"),
            ConsonantRule("th", "থ"),
            ConsonantRule("dh", "ধ"),
            ConsonantRule("ph", "ফ"),
            ConsonantRule("bh", "ভ"),
            ConsonantRule("sh", "শ"),
            ConsonantRule("Sh", "ষ"),
            ConsonantRule("Rh", "ঢ়", canJoinRight = false),
            ConsonantRule("rr", "র্", canJoinLeft = false, canJoinRight = false),
        )

        // Context-sensitive vowels & kar signs ordered longest-match first
        private val vowelRules = listOf(
            VowelRule("OI", "ঐ", "ৈ"),
            VowelRule("oi", "ঐ", "ৈ"),
            VowelRule("OU", "ঔ", "ৌ"),
            VowelRule("ou", "ঔ", "ৌ"),
            VowelRule("oo", "ঊ", "ূ"),
            VowelRule("ee", "ঈ", "ী"),
            VowelRule("aa", "আ", "া"),
            VowelRule("a", "আ", "া"),
            VowelRule("A", "আ", "া"),
            VowelRule("i", "ই", "ি"),
            VowelRule("I", "ঈ", "ী"),
            VowelRule("u", "উ", "ু"),
            VowelRule("U", "ঊ", "ূ"),
            VowelRule("e", "এ", "ে"),
            VowelRule("E", "এ", "ে"),
            VowelRule("O", "ও", "ো"),
            VowelRule("o", "অ", ""),
        )

        private val singleConsonants = mapOf(
            'k' to "ক", 'K' to "ক",
            'g' to "গ", 'G' to "জ্ঞ",
            'c' to "চ", 'C' to "ছ",
            'j' to "জ", 'J' to "ঝ",
            'T' to "ট", 'D' to "ড",
            'N' to "ণ",
            't' to "ত", 'd' to "দ",
            'n' to "ন",
            'p' to "প", 'f' to "ফ", 'F' to "ফ",
            'b' to "ব", 'v' to "ভ", 'V' to "ভ",
            'm' to "ম",
            'z' to "য",
            'r' to "র", 'R' to "ড়",
            'l' to "ল", 'L' to "ল",
            'S' to "শ", 's' to "স",
            'h' to "হ", 'H' to "হ",
            'q' to "ক", 'Q' to "ক",
            'x' to "ক্ষ", 'X' to "ক্ষ",
        )
    }
}
