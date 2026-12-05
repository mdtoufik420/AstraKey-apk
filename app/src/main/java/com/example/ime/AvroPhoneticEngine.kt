package com.example.ime

/**
 * Complete Bangla Avro Phonetic transliteration engine with composing word buffer,
 * contextual vowel/kar disambiguation, hasanta, phalas (্র, ্য, ্ব), conjuncts (যুক্তাক্ষর),
 * and multi-candidate suggestion generation.
 */
class AvroPhoneticEngine {

    private val rawBuffer = StringBuilder()

    val isComposing: Boolean
        get() = rawBuffer.isNotEmpty()

    val currentRaw: String
        get() = rawBuffer.toString()

    fun appendChar(ch: Char): String {
        rawBuffer.append(ch)
        return transliterate(rawBuffer.toString())
    }

    fun backspace(): String {
        if (rawBuffer.isNotEmpty()) {
            rawBuffer.deleteCharAt(rawBuffer.length - 1)
        }
        return if (rawBuffer.isEmpty()) "" else transliterate(rawBuffer.toString())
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
        return commonWordMap[raw.lowercase()]?.firstOrNull() ?: transliterate(raw)
    }

    /**
     * Generates up to 4 live candidate suggestions for the Top Candidate Strip:
     * 1) Dictionary / primary phonetic transliteration
     * 2) Secondary vowel-kar or conjunct variant
     * 3) Literal English fallback so users can commit raw Latin text anytime
     */
    fun getCandidates(): List<String> {
        val raw = rawBuffer.toString()
        if (raw.isEmpty()) return emptyList()

        val results = linkedSetOf<String>()
        val lower = raw.lowercase()

        // High-frequency phonetic word overrides for effortless mobile accuracy
        commonWordMap[lower]?.forEach { results.add(it) }

        val primary = transliterate(raw)
        if (primary.isNotEmpty()) results.add(primary)

        // Generate smart alternate (e.g., trailing 'o' -> 'ো' kar, or 'ng' -> 'ঙ' vs 'ং')
        if (raw.endsWith("o") && raw.length >= 2 && !raw.endsWith("oo") && !raw.endsWith("Oo")) {
            val withOkar = transliterate(raw.dropLast(1) + "O")
            if (withOkar.isNotEmpty()) results.add(withOkar)
        }
        if (lower.contains("o") && !raw.contains("O")) {
            // Try replacing first medial 'o' after consonant with 'O' (ো)
            val firstMedialIdx = findFirstMedialO(raw)
            if (firstMedialIdx > 0) {
                val alt = raw.substring(0, firstMedialIdx) + "O" + raw.substring(firstMedialIdx + 1)
                val altBangla = transliterate(alt)
                if (altBangla.isNotEmpty()) results.add(altBangla)
            }
        }

        // Prefix matches from common phonetic vocabulary when >= 2 chars
        if (lower.length >= 2 && results.size < 3) {
            for ((key, words) in commonWordMap) {
                if (key.startsWith(lower) && key != lower) {
                    words.firstOrNull()?.let { results.add(it) }
                    if (results.size >= 3) break
                }
            }
        }

        // Always keep raw Latin word as final escape-hatch candidate
        results.add(raw)
        return results.take(4)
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

        while (i < input.length) {
            var matched = false

            // 1. Check multi-char conjuncts & digraph consonants (longest match first)
            for (rule in consonantRules) {
                if (input.startsWith(rule.latin, i)) {
                    out.append(rule.bangla)
                    i += rule.latin.length
                    prevWasConsonant = true
                    matched = true
                    break
                }
            }
            if (matched) continue

            // 2. Check phalas (্র, ্য, ্ব) right after a consonant
            if (prevWasConsonant) {
                // Ra-phala: 'r' after true stop/labial/velar/sibilant consonant when followed by vowel or end
                if (input[i] == 'r' && !input.startsWith("ri", i) && !input.startsWith("rri", i)) {
                    val lastChar = out.lastOrNull()
                    if (lastChar != null && lastChar in raPhalaHosts) {
                        out.append("\u09CD\u09B0")
                        i += 1
                        prevWasConsonant = true
                        continue
                    }
                }
                // Ja-phala: 'Z' or 'y' after true consonant
                val lastChar = out.lastOrNull()
                if ((input[i] == 'Z' || input[i] == 'y') && lastChar != null && lastChar !in nonPhalaHosts) {
                    out.append("\u09CD\u09AF")
                    i += 1
                    prevWasConsonant = true
                    continue
                }
            }

            // 3. Check vowels / kar signs
            for (vRule in vowelRules) {
                if (input.startsWith(vRule.latin, i)) {
                    if (prevWasConsonant) {
                        out.append(vRule.kar)
                    } else {
                        out.append(vRule.independent)
                    }
                    i += vRule.latin.length
                    prevWasConsonant = false
                    matched = true
                    break
                }
            }
            if (matched) continue

            // 4. Special signs, digits, explicit hasanta, punctuation
            val ch = input[i]
            when {
                input.startsWith(",,", i) -> {
                    out.append('\u09CD') // Explicit Hasanta
                    i += 2
                    prevWasConsonant = false
                }
                input.startsWith("t`", i) -> {
                    out.append('\u09CE') // Khanda Ta (ৎ)
                    i += 2
                    prevWasConsonant = false
                }
                ch == '^' -> {
                    out.append('\u0981') // Chandrabindu (ঁ)
                    i += 1
                    prevWasConsonant = false
                }
                ch == ':' -> {
                    out.append('\u0983') // Bisarga (ঃ)
                    i += 1
                    prevWasConsonant = false
                }
                ch == '.' && prevWasConsonant.not() && input.startsWith("...", i) -> {
                    out.append("...")
                    i += 3
                    prevWasConsonant = false
                }
                ch == '.' -> {
                    out.append('\u0964') // Dari (।)
                    i += 1
                    prevWasConsonant = false
                }
                ch == '$' -> {
                    out.append('\u09F3') // Taka (৳)
                    i += 1
                    prevWasConsonant = false
                }
                ch in '0'..'9' -> {
                    out.append(('০'.code + (ch - '0')).toChar())
                    i += 1
                    prevWasConsonant = false
                }
                else -> {
                    // Single consonant lookup or fallback
                    val single = singleConsonants[ch]
                    if (single != null) {
                        out.append(single)
                        prevWasConsonant = true
                    } else {
                        out.append(ch)
                        prevWasConsonant = false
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

    private data class ConsonantRule(val latin: String, val bangla: String)
    private data class VowelRule(val latin: String, val independent: String, val kar: String)

    companion object {
        private val raPhalaHosts = setOf(
            'ক', 'খ', 'গ', 'ঘ', 'চ', 'জ', 'ট', 'ড', 'ত', 'থ', 'দ', 'ধ',
            'প', 'ফ', 'ব', 'ভ', 'শ', 'ষ', 'স', 'হ',
        )
        private val nonPhalaHosts = setOf('ং', 'ঃ', 'ঁ', '\u09CD')

        // Ordered strictly from longest match to shortest match
        private val consonantRules = listOf(
            // 4-char conjuncts
            ConsonantRule("shch", "শ্চ"),
            ConsonantRule("ShTh", "ষ্ঠ"),
            ConsonantRule("shth", "ষ্ঠ"),
            ConsonantRule("kShN", "ক্ষ্ণ"),
            ConsonantRule("kshn", "ক্ষ্ণ"),
            ConsonantRule("nggh", "ঙ্ঘ"),
            ConsonantRule("ngkh", "ঙ্খ"),
            ConsonantRule("nchh", "ঞ্ছ"),

            // 3-char conjuncts & aspirated digraph clusters
            ConsonantRule("kkh", "ক্ষ"),
            ConsonantRule("kSh", "ক্ষ"),
            ConsonantRule("ksh", "ক্ষ"),
            ConsonantRule("j~n", "জ্ঞ"),
            ConsonantRule("g~n", "জ্ঞ"),
            ConsonantRule("jny", "জ্ঞ"),
            ConsonantRule("ShT", "ষ্ট"),
            ConsonantRule("sht", "ষ্ট"),
            ConsonantRule("sth", "স্থ"),
            ConsonantRule("sph", "স্ফ"),
            ConsonantRule("skh", "স্খ"),
            ConsonantRule("str", "স্ত্র"),
            ConsonantRule("shw", "শ্ব"),
            ConsonantRule("shm", "শ্ম"),
            ConsonantRule("shn", "শ্ন"),
            ConsonantRule("shl", "শ্ল"),
            ConsonantRule("nth", "ন্থ"),
            ConsonantRule("ndh", "ন্ধ"),
            ConsonantRule("nTh", "ণ্ঠ"),
            ConsonantRule("ngk", "ঙ্ক"),
            ConsonantRule("ngg", "ঙ্গ"),
            ConsonantRule("nch", "ঞ্চ"),
            ConsonantRule("njh", "ঞ্ঝ"),
            ConsonantRule("tth", "ত্থ"),
            ConsonantRule("ddh", "দ্ধ"),
            ConsonantRule("bdh", "ব্ধ"),
            ConsonantRule("mbh", "ম্ভ"),
            ConsonantRule("cch", "চ্ছ"),
            ConsonantRule("jjh", "জ্ঝ"),
            ConsonantRule("chh", "ছ"),
            ConsonantRule("Chh", "ছ"),
            ConsonantRule("Rrh", "ঢ়"),

            // 2-char conjuncts & standard Bengali digraphs
            ConsonantRule("gg", "জ্ঞ"),
            ConsonantRule("st", "স্ত"),
            ConsonantRule("sp", "স্প"),
            ConsonantRule("sk", "স্ক"),
            ConsonantRule("sm", "স্ম"),
            ConsonantRule("sw", "স্ব"),
            ConsonantRule("sl", "স্ল"),
            ConsonantRule("nt", "ন্ত"),
            ConsonantRule("nd", "ন্দ"),
            ConsonantRule("nj", "ঞ্জ"),
            ConsonantRule("nT", "ণ্ট"),
            ConsonantRule("nD", "ণ্ড"),
            ConsonantRule("tt", "ত্ত"),
            ConsonantRule("tn", "ত্ন"),
            ConsonantRule("tm", "ত্ম"),
            ConsonantRule("tw", "ত্ব"),
            ConsonantRule("dd", "দ্দ"),
            ConsonantRule("dw", "দ্ব"),
            ConsonantRule("dm", "দ্ম"),
            ConsonantRule("bd", "ব্দ"),
            ConsonantRule("bj", "ব্জ"),
            ConsonantRule("mp", "ম্প"),
            ConsonantRule("mf", "ম্ফ"),
            ConsonantRule("mb", "ম্ব"),
            ConsonantRule("mm", "ম্ম"),
            ConsonantRule("lk", "ল্ক"),
            ConsonantRule("lp", "ল্প"),
            ConsonantRule("ll", "ল্ল"),
            ConsonantRule("lt", "ল্ট"),
            ConsonantRule("hm", "হ্ম"),
            ConsonantRule("hn", "হ্ন"),
            ConsonantRule("hl", "হ্ল"),
            ConsonantRule("kk", "ক্ক"),
            ConsonantRule("kt", "ক্ত"),
            ConsonantRule("kT", "ক্ট"),
            ConsonantRule("kl", "ক্ল"),
            ConsonantRule("ks", "ক্স"),
            ConsonantRule("gn", "গ্ন"),
            ConsonantRule("gl", "গ্ল"),
            ConsonantRule("gm", "গ্ম"),
            ConsonantRule("cc", "চ্চ"),
            ConsonantRule("jj", "জ্জ"),
            ConsonantRule("jw", "জ্ব"),
            ConsonantRule("TT", "ট্ট"),
            ConsonantRule("DD", "ড্ড"),
            ConsonantRule("nn", "ন্ন"),
            ConsonantRule("nw", "ন্ব"),
            ConsonantRule("nm", "ন্ম"),
            ConsonantRule("pp", "প্প"),
            ConsonantRule("pt", "প্ত"),
            ConsonantRule("pn", "প্ন"),
            ConsonantRule("pl", "প্ল"),
            ConsonantRule("bb", "ব্ব"),
            ConsonantRule("bl", "ব্ল"),
            ConsonantRule("ss", "স্স"),

            // Standard Bengali single consonants represented by 2 Latin letters
            ConsonantRule("kh", "খ"),
            ConsonantRule("gh", "ঘ"),
            ConsonantRule("Ng", "ঙ"),
            ConsonantRule("ng", "ং"),
            ConsonantRule("ch", "চ"),
            ConsonantRule("Ch", "ছ"),
            ConsonantRule("jh", "ঝ"),
            ConsonantRule("NG", "ঞ"),
            ConsonantRule("Th", "ঠ"),
            ConsonantRule("Dh", "ঢ"),
            ConsonantRule("th", "থ"),
            ConsonantRule("dh", "ধ"),
            ConsonantRule("ph", "ফ"),
            ConsonantRule("bh", "ভ"),
            ConsonantRule("sh", "শ"),
            ConsonantRule("Sh", "ষ"),
            ConsonantRule("Rh", "ঢ়"),
            ConsonantRule("rr", "র্"),
        )

        // Vowels ordered longest-match first
        private val vowelRules = listOf(
            VowelRule("rri", "ঋ", "ৃ"),
            VowelRule("OI", "ঐ", "ৈ"),
            VowelRule("oi", "ঐ", "ৈ"),
            VowelRule("OU", "ঔ", "ৌ"),
            VowelRule("ou", "ঔ", "ৌ"),
            VowelRule("oo", "উ", "ু"),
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
            'z' to "য", 'y' to "য়", 'Y' to "য়",
            'r' to "র", 'R' to "ড়",
            'l' to "ল", 'L' to "ল",
            'S' to "শ", 's' to "স",
            'h' to "হ", 'H' to "হ",
            'w' to "ও", 'W' to "ও",
            'q' to "ক", 'Q' to "ক",
            'x' to "ক্স", 'X' to "ক্ষ",
        )

        private val commonWordMap: Map<String, List<String>> = mapOf(
            "ami" to listOf("আমি"),
            "tumi" to listOf("তুমি"),
            "apni" to listOf("আপনি"),
            "amra" to listOf("আমরা", "আম্রা"),
            "tomra" to listOf("তোমরা"),
            "apnara" to listOf("আপনারা"),
            "bhalo" to listOf("ভালো", "ভাল"),
            "valo" to listOf("ভালো", "ভাল"),
            "bangla" to listOf("বাংলা"),
            "banglay" to listOf("বাংলায়"),
            "bangladesh" to listOf("বাংলাদেশ"),
            "kemon" to listOf("কেমন"),
            "acho" to listOf("আছো", "আছ"),
            "achho" to listOf("আছো", "আছ"),
            "asi" to listOf("আছি"),
            "achi" to listOf("আছি"),
            "dhonnobad" to listOf("ধন্যবাদ"),
            "shuvo" to listOf("শুভ"),
            "shuveccha" to listOf("শুভেচ্ছা"),
            "sundor" to listOf("সুন্দর"),
            "shundor" to listOf("সুন্দর"),
            "bhalobashi" to listOf("ভালোবাসি"),
            "valobashi" to listOf("ভালোবাসি"),
            "tomake" to listOf("তোমাকে"),
            "kotha" to listOf("কথা"),
            "kothay" to listOf("কোথায়"),
            "ekhon" to listOf("এখন"),
            "korbo" to listOf("করবো", "করব"),
            "hobe" to listOf("হবে"),
            "hoy" to listOf("হয়"),
            "hoye" to listOf("হয়ে"),
            "hoyeche" to listOf("হয়েছে"),
            "na" to listOf("না"),
            "ha" to listOf("হ্যাঁ", "হা"),
            "hyan" to listOf("হ্যাঁ"),
            "amar" to listOf("আমার"),
            "tomar" to listOf("তোমার"),
            "apnar" to listOf("আপনার"),
            "amader" to listOf("আমাদের"),
            "tomader" to listOf("তোমাদের"),
            "desh" to listOf("দেশ"),
            "manush" to listOf("মানুষ"),
            "shomoy" to listOf("সময়"),
            "somoy" to listOf("সময়"),
            "jibon" to listOf("জীবন"),
            "mon" to listOf("মন"),
            "pran" to listOf("প্রাণ"),
            "prem" to listOf("প্রেম"),
            "akash" to listOf("আকাশ"),
            "batash" to listOf("বাতাস"),
            "bristi" to listOf("বৃষ্টি"),
            "nodi" to listOf("নদী"),
            "phul" to listOf("ফুল"),
            "ful" to listOf("ফুল"),
            "gaan" to listOf("গান"),
            "kobita" to listOf("কবিতা"),
            "boi" to listOf("বই"),
            "bondhu" to listOf("বন্ধু"),
            "bhai" to listOf("ভাই"),
            "vai" to listOf("ভাই"),
            "apu" to listOf("আপু"),
            "baba" to listOf("বাবা"),
            "ma" to listOf("মা"),
            "sokal" to listOf("সকাল"),
            "sokale" to listOf("সকালে"),
            "dupur" to listOf("দুপুর"),
            "bikel" to listOf("বিকাল", "বিকেল"),
            "raat" to listOf("রাত"),
            "prothom" to listOf("প্রথম"),
            "gram" to listOf("গ্রাম"),
            "biggan" to listOf("বিজ্ঞান"),
            "anondo" to listOf("আনন্দ"),
            "shanto" to listOf("শান্ত"),
            "kosto" to listOf("কষ্ট"),
            "khoma" to listOf("ক্ষমা"),
            "onnanno" to listOf("অন্যান্য"),
            "onyo" to listOf("অন্য"),
            "sotyo" to listOf("সত্য"),
            "dukho" to listOf("দুঃখ"),
            "hotat" to listOf("হঠাৎ"),
            "utsob" to listOf("উৎসব"),
            "chad" to listOf("চাঁদ"),
            "proyojon" to listOf("প্রয়োজন"),
            "cholo" to listOf("চলো", "চল"),
            "ki" to listOf("কি", "কী"),
            "keno" to listOf("কেন"),
            "kobe" to listOf("কবে"),
            "kivabe" to listOf("কীভাবে", "কিভাবে"),
            "kibhabe" to listOf("কীভাবে", "কিভাবে"),
        )
    }
}
