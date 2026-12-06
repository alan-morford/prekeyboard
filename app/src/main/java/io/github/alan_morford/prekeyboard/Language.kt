package io.github.alan_morford.prekeyboard

import java.text.Normalizer

/** Where the letters go on the Pre's grid: the layout each language's typists know. */
enum class Layout(val rows: List<String>) {
    QWERTY(listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")),
    /** German: Y and Z change places. */
    QWERTZ(listOf("qwertzuiop", "asdfghjkl", "yxcvbnm")),
    /** French: A and Q, Z and W change places; M stays on the bottom row, as on BlackBerry's AZERTY. */
    AZERTY(listOf("azertyuiop", "qsdfghjkl", "wxcvbnm")),

    // From LuneOS's keyboard (webos-keyboard's phone layouts): a language's own letters at the
    // ends of the rows, which then hold more keys than the Pre's ten, nine and seven.
    CZECH(listOf("qwertzuiopú", "asdfghjklů", "yxcvbnm")),
    DANISH(listOf("qwertyuiopå", "asdfghjklæø", "zxcvbnm")),
    NORWEGIAN(listOf("qwertyuiopå", "asdfghjkløæ", "zxcvbnm")),
    /** Swedish and Finnish. */
    SWEDISH(listOf("qwertyuiopå", "asdfghjklöä", "zxcvbnm")),
    HUNGARIAN(listOf("qwertzuiopőú", "asdfghjkléáű", "íyxcvbnm")),
    POLISH(listOf("qwertyuiopż", "asdfghjklłą", "zxcvbnmę")),
    PORTUGUESE(listOf("qwertyuiop", "asdfghjklç", "zxcvbnm")),
    RUSSIAN(listOf("йцукенгшщзх", "фывапролджэ", "ячсмитьбю")),
    UKRAINIAN(listOf("йцукенгшщзхї", "фівапролджє", "ячсмитьбю")),
    ARABIC(listOf("ضصثقفغعهخحج", "شسيبلاتنمكد", "ئءؤرىةوزظ")),
    /** Hebrew, with the standard keyboard's / and ' where Q and W are. */
    HEBREW(listOf("/'קראטוןםפ", "שדגכעיחלךף", "זסבהנמצת")),
}

/**
 * A language the keyboard types: its keys, and the words it corrects to and suggests. The
 * owner checks the ones they want in the Languages screen and flicks the space bar to go
 * from one to the next.
 *
 * The four Englishes share everything but their dictionaries (colour or color): the owner's
 * own words, what they type after what, and the emoji. Each other language has its own.
 *
 * Plain Kotlin with no Android in it, so the tests run it directly.
 */
class Language(
    /** Stored in the settings: "en_US", "fr". */
    val id: String,
    /** In the Languages screen, in the language itself. */
    val name: String,
    /** Flashed on the space bar when it comes up. */
    val short: String,
    /** For speech input: a BCP 47 tag. */
    val tag: String,
    val layout: Layout,
    /** The folder in assets for its dictionary; null for the main one (US English). */
    private val dictionaryDir: String?,
    /** The folder for everything else (next words, emoji); null for the main ones (English). */
    private val dataDir: String?,
    /**
     * The language's own accented letters, commonest first: they lead each key's
     * press-and-hold list, and autocorrect puts them in for the plain letter.
     */
    val accents: String = "",
    /**
     * Words written against the next one with an apostrophe ("l'homme", "dell'anno"): the
     * word after the apostrophe is the one looked up, corrected and learned.
     */
    val elisions: Set<String> = emptySet(),
    /**
     * Typed as pinyin: the letters spell out the sound, and the suggestion bar offers the
     * characters for it ([Pinyin]). No dictionary of words, autocorrect or swiping.
     */
    val pinyin: Boolean = false,
    /** Punctuation written the language's own way: Arabic's comma ، and question mark ؟. */
    val punctuation: Map<String, String> = emptyMap(),
) {
    val english get() = id.startsWith("en")

    /** Words the owner adds, and what they type after what, are kept per family: "en", "fr". */
    val family get() = id.substringBefore('_')

    fun asset(name: String): String {
        val dir = if (name == DICTIONARY) dictionaryDir else dataDir
        return if (dir == null) name else "$dir/$name"
    }

    /**
     * The dictionary's files, read one after the other. English adds [EXTRA_WORDS], words the
     * list lacks ("usb", "lol"). A regional English's own file holds only how it differs from
     * the US one ("colour", "-color"), so it comes after those.
     */
    val dictionaries: List<String> get() = when {
        english && dictionaryDir != null -> listOf(DICTIONARY, EXTRA_WORDS, asset(DICTIONARY))
        english -> listOf(DICTIONARY, EXTRA_WORDS)
        else -> listOf(asset(DICTIONARY))
    }

    /** Whether there is a file [name] for this language (contractions are English only; pinyin has its own). */
    fun has(name: String) = when {
        pinyin -> name == PINYIN
        name == CONTRACTIONS -> english
        else -> name != PINYIN
    }

    /** [letter]'s accented forms in this language ("e": é è ê ë), commonest first. */
    fun accentsOf(letter: Char): String = accents.filter { base(it) == letter }

    /**
     * [word] split at its elision: ("l'", "homme") for "l'homme"; null when it has none. The
     * prefix keeps its apostrophe and its case.
     */
    fun elided(word: String): Pair<String, String>? {
        if (elisions.isEmpty()) return null
        val at = word.indexOfFirst { it == '\'' || it == '’' }
        if (at <= 0 || at == word.length - 1) return null
        if (word.substring(0, at).lowercase() !in elisions) return null
        return word.substring(0, at + 1) to word.substring(at + 1)
    }

    /** The word to look [word] up by: without its elision. */
    fun bare(word: String): String = elided(word)?.second ?: word

    companion object {
        const val DICTIONARY = "dictionary.txt"
        const val EXTRA_WORDS = "words.txt"
        const val NEXT_WORDS = "next_words.txt"
        const val EMOJI_WORDS = "emoji_words.txt"
        const val CONTRACTIONS = "contractions.txt"
        const val PINYIN = "pinyin.txt"

        val EN_US = Language("en_US", "English (US)", "English (US)", "en-US", Layout.QWERTY, null, null)

        val ALL: List<Language> = listOf(
            EN_US,
            Language("en_GB", "English (UK)", "English (UK)", "en-GB", Layout.QWERTY, "en_GB", null),
            Language("en_CA", "English (Canada)", "English (Canada)", "en-CA", Layout.QWERTY, "en_CA", null),
            Language("en_AU", "English (Australia)", "English (Australia)", "en-AU", Layout.QWERTY, "en_AU", null),
            Language("fr", "Français", "Français", "fr-FR", Layout.AZERTY, "fr", "fr",
                accents = "éèàçêùâôîëïûüœæÿ",
                elisions = setOf("l", "d", "j", "m", "n", "s", "t", "c", "qu", "jusqu", "lorsqu",
                    "puisqu", "quoiqu", "quelqu", "presqu")),
            Language("de", "Deutsch", "Deutsch", "de-DE", Layout.QWERTZ, "de", "de",
                accents = "äöüß"),
            Language("es", "Español", "Español", "es-ES", Layout.QWERTY, "es", "es",
                accents = "ñéáóíúü"),
            Language("it", "Italiano", "Italiano", "it-IT", Layout.QWERTY, "it", "it",
                accents = "èàùòìéóí",
                elisions = setOf("l", "d", "dell", "all", "dall", "nell", "sull", "coll", "un",
                    "c", "quest", "quell", "bell", "sant", "tutt", "senz", "anch", "cos", "dov",
                    "com", "nient", "s", "m", "t", "v", "n")),
            Language("nl", "Nederlands", "Nederlands", "nl-NL", Layout.QWERTY, "nl", "nl",
                accents = "éëïöüèáó"),
            Language("zh", "中文（简体）", "中文", "zh-CN", Layout.QWERTY, "zh", "zh", pinyin = true),
            // Those LuneOS's keyboard has, on its layouts.
            Language("cs", "Čeština", "Čeština", "cs-CZ", Layout.CZECH, "cs", "cs", accents = "ěščřžýáíéúůťďň"),
            Language("da", "Dansk", "Dansk", "da-DK", Layout.DANISH, "da", "da", accents = "åéæø"),
            Language("fi", "Suomi", "Suomi", "fi-FI", Layout.SWEDISH, "fi", "fi", accents = "äöåšž"),
            Language("hu", "Magyar", "Magyar", "hu-HU", Layout.HUNGARIAN, "hu", "hu", accents = "áéíóöőúüű"),
            Language("no", "Norsk (bokmål)", "Norsk", "nb-NO", Layout.NORWEGIAN, "no", "no", accents = "åøæéèêóòô"),
            Language("pl", "Polski", "Polski", "pl-PL", Layout.POLISH, "pl", "pl", accents = "ąćęłńóśźż"),
            Language("pt", "Português (Brasil)", "Português", "pt-BR", Layout.PORTUGUESE, "pt", "pt", accents = "ãçáéíóúâêôàõü"),
            Language("sv", "Svenska", "Svenska", "sv-SE", Layout.SWEDISH, "sv", "sv", accents = "åäöé"),
            Language("ru", "Русский", "Русский", "ru-RU", Layout.RUSSIAN, "ru", "ru", accents = "ё"),
            Language("uk", "Українська", "Українська", "uk-UA", Layout.UKRAINIAN, "uk", "uk"),
            Language("ar", "العربية", "العربية", "ar", Layout.ARABIC, "ar", "ar", accents = "أإآ",
                punctuation = mapOf("," to "،", "?" to "؟", ";" to "؛")),
            Language("he", "עברית", "עברית", "he-IL", Layout.HEBREW, "he", "he"),
        )

        fun byId(id: String?): Language? = ALL.firstOrNull { it.id == id }

        /** [c] without its accent: é -> e, ß -> s, ł -> l; anything else as it is. */
        fun base(c: Char): Char {
            if (c < 'À') return c
            if (c == 'ß') return 's'
            if (c == 'œ' || c == 'æ') return if (c == 'œ') 'o' else 'a'
            if (c == 'ł') return 'l'
            // Letters of their own, though Unicode writes them as и and і with a mark: й, ї.
            if (c == 'й' || c == 'Й' || c == 'ї' || c == 'Ї') return c
            val d = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)
            return d.firstOrNull()?.takeIf { d.length > 1 || it != c } ?: c
        }

        /** [word] in plain letters: "être" -> "etre", for finding its keys. */
        fun fold(word: String): String {
            val sb = StringBuilder(word.length)
            for (c in word) when (c) {
                'ß' -> sb.append("ss")
                'œ', 'Œ' -> sb.append(if (c == 'œ') "oe" else "OE")
                'æ', 'Æ' -> sb.append(if (c == 'æ') "ae" else "AE")
                else -> sb.append(if (c.isUpperCase()) base(c.lowercaseChar()).uppercaseChar() else base(c))
            }
            return sb.toString()
        }
    }
}
