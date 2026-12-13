package com.monmmdic.app.util

/** The twelve Mon vowels (သရ), named, numbered and ordered as the dictionary's own entries do. */
object MonVowels {
    private const val A = "အ"
    private const val AA = "အာ"
    private const val I = "ဣ"
    private const val II = "ဣဳ"
    private const val U = "ဥ"
    private const val UU = "ဥု"
    private const val E = "ဨ"
    private const val AI = "အဲ"
    private const val O = "ဩ"
    private const val AU = "အဴ"
    private const val AM = "အံ"
    private const val AH = "အး"

    val ORDER: List<String> = listOf(A, AA, I, II, U, UU, E, AI, O, AU, AM, AH)

    /**
     * The vowels written in the first syllable of [word]. Combined signs count as each vowel they
     * are written with (`ကို` is both `ဣ` and `ဥ`); a syllable without a vowel sign is `အ`.
     * Empty if [word] does not start with a Mon letter.
     */
    fun ofFirstSyllable(word: String): Set<String> {
        val first = word.firstOrNull() ?: return emptySet()
        val vowels = LinkedHashSet<String>(2)
        when (first) {
            'ဣ' -> vowels += I
            'ဤ' -> vowels += II
            'ဥ' -> vowels += U
            'ဦ' -> vowels += UU
            'ဧ', 'ဨ' -> vowels += E
            'ဩ', 'ဪ' -> vowels += O
            else -> if (!isConsonant(first)) return emptySet()
        }
        val isIndependent = vowels.isNotEmpty()

        var i = 1
        while (i < word.length) {
            when (val ch = word[i]) {
                MonScriptNormalizer.MYANMAR_VIRAMA -> i++ // The stacked consonant is in this syllable
                'ါ', 'ာ' -> vowels += if (vowels.remove(E)) O else AA // ေ + ာ is written around
                'ိ' -> vowels += I
                'ီ', 'ဳ' -> {
                    if (isIndependent) vowels.remove(I) // ဣဳ is one vowel
                    vowels += II
                }
                'ု' -> vowels += if (isIndependent && vowels.remove(U)) UU else U // So is ဥု
                'ူ' -> {
                    if (isIndependent) vowels.remove(U)
                    vowels += UU
                }
                'ေ' -> vowels += E
                'ဲ' -> vowels += AI
                'ဴ' -> vowels += AU
                'ံ' -> vowels += AM
                'း' -> vowels += AH
                // ဵ (only written with another sign), dot below, asat and medials
                'ဵ', '့', MonScriptNormalizer.MYANMAR_ASAT,
                in 'ျ'..'ှ', in 'ၞ'..'ၠ' -> Unit
                else -> if (ch != '​') break
            }
            i++
        }
        return vowels.ifEmpty { setOf(A) }
    }

    private fun isConsonant(ch: Char) =
        ch in 'က'..'အ' || ch == 'ဿ' || ch in 'ၚ'..'ၝ'
}
