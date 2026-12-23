package dev.hivens.update.sets

/**
 * How two versions of the launcher order: the numeric base first, then the prerelease tier and its number, so the
 * channel logic and the wrapper that picks which set to run agree on which build is newer.
 */
object LauncherVersions {
    /**
     * Prerelease tiers, least to most stable -- the ladder a tester walks:
     * preview -> alpha -> beta -> rc -> release. Within one base version that
     * is also the order they are cut in, so it doubles as "which build is
     * newer" here.
     *
     * Lexical order on the suffix text gave alpha < beta < rc for free, but it
     * ranked `nightly` below `preview` purely because 'n' < 'p' -- a preview
     * install opting into nightlies would be offered nothing.
     *
     * `nightly` tops the ladder: it is cut from the dev tip, not a milestone.
     * A tag with NO suffix still beats every tier here (see [compare]),
     * which is deliberate -- ranking nightly over a release would trap a
     * nightly install on nightlies with no way back except a manual reinstall.
     */
    private val SUFFIX_RANK = mapOf(
        "preview" to 0,
        "alpha"   to 1,
        "beta"    to 2,
        "rc"      to 3,
        "nightly" to 4,
    )

    /**
     * SemVer-ish comparison.
     *
     * 1. Numeric base (`X.Y.Z`) compared element-wise; missing
     *    segments = 0.
     * 2. If bases tie, the prerelease suffix decides:
     *    - no suffix on either side -> equal
     *    - one side has no suffix -> it wins (final > rc / beta / alpha)
     *    - both have suffixes -> natural-order compare token-by-token
     *      (digit runs as numbers, non-digit runs as text), giving
     *      `alpha < beta < rc1 < rc2 < rc10`. Pure lex compare would
     *      incorrectly rank `rc10 < rc2`; the failure mode is silent
     *      so the natural-order path is the load-bearing one.
     */
    fun compare(v1: String, v2: String): Int {
        // Build metadata after `+` takes no part in the order (SemVer 10), and left on it read the last base
        // segment as not a number: `2.5.1+build` ranked as 2.5.0.
        val a = v1.substringBefore('+')
        val b = v2.substringBefore('+')
        val base1 = a.substringBefore('-')
        val base2 = b.substringBefore('-')
        val parts1 = base1.split('.').map { it.toIntOrNull() ?: 0 }
        val parts2 = base2.split('.').map { it.toIntOrNull() ?: 0 }

        for (i in 0 until maxOf(parts1.size, parts2.size)) {
            val p1 = parts1.getOrNull(i) ?: 0
            val p2 = parts2.getOrNull(i) ?: 0
            if (p1 != p2) return p1.compareTo(p2)
        }

        // Bases equal -- break the tie on prerelease suffix.
        val suffix1 = a.substringAfter('-', missingDelimiterValue = "")
        val suffix2 = b.substringAfter('-', missingDelimiterValue = "")
        return when {
            suffix1.isEmpty() && suffix2.isEmpty() -> 0
            suffix1.isEmpty() -> 1   // v1 = final, v2 = prerelease -> v1 wins
            suffix2.isEmpty() -> -1  // v1 = prerelease, v2 = final -> v2 wins
            else -> compareSuffixNatural(suffix1, suffix2)
        }
    }

    /**
     * Natural-order comparison: tokenises into alternating text / digit runs
     * and compares token-by-token. Digit tokens compare numerically (so 10 > 2),
     * text tokens compare lexicographically (so beta < rc). When one side runs
     * out of tokens first, the shorter side sorts first ("alpha" < "alpha1").
     * On token-type mismatch at the same index, numeric tokens sort before
     * text tokens -- arbitrary but deterministic; we don't expect to hit this
     * case for any real Nexira version string.
     */
    // Leading letters of a suffix: "nightly1219" -> "nightly", "rc1" -> "rc",
    // "beta4-17-g5c1a7ee" -> "beta".
    private fun suffixTier(s: String): String = s.takeWhile { it.isLetter() }.lowercase()

    private fun compareSuffixNatural(s1: String, s2: String): Int {
        val rank1 = SUFFIX_RANK[suffixTier(s1)]
        val rank2 = SUFFIX_RANK[suffixTier(s2)]
        // Two different known tiers: the ladder decides outright. Same tier, or a
        // suffix that is not on the ladder at all (a hand-cut one), falls through
        // to natural token order below -- that is what keeps beta20 above beta3.
        if (rank1 != null && rank2 != null && rank1 != rank2) return rank1.compareTo(rank2)

        val tokens1 = tokenizeSuffix(s1)
        val tokens2 = tokenizeSuffix(s2)
        val limit = maxOf(tokens1.size, tokens2.size)
        for (i in 0 until limit) {
            val t1 = tokens1.getOrNull(i) ?: return -1
            val t2 = tokens2.getOrNull(i) ?: return 1
            val cmp = compareTokens(t1, t2)
            if (cmp != 0) return cmp
        }
        return 0
    }

    private sealed class SuffixToken {
        /** A digit run as written, its leading zeros dropped: compared by length and then by text, any length. */
        data class Num(val value: String) : SuffixToken()
        data class Text(val value: String) : SuffixToken()
    }

    private fun tokenizeSuffix(s: String): List<SuffixToken> {
        val tokens = mutableListOf<SuffixToken>()
        var i = 0
        while (i < s.length) {
            val start = i
            if (s[i].isDigit()) {
                while (i < s.length && s[i].isDigit()) i++
                // Not toLong(): a run past 19 digits threw, and with it the whole update check.
                tokens.add(SuffixToken.Num(s.substring(start, i).trimStart('0')))
            } else {
                while (i < s.length && !s[i].isDigit()) i++
                tokens.add(SuffixToken.Text(s.substring(start, i)))
            }
        }
        return tokens
    }

    private fun compareTokens(a: SuffixToken, b: SuffixToken): Int = when (a) {
        is SuffixToken.Num if b is SuffixToken.Num -> compareValuesBy(a, b, { it.value.length }, { it.value })
        is SuffixToken.Text if b is SuffixToken.Text -> a.value.compareTo(b.value)
        is SuffixToken.Num if b is SuffixToken.Text -> -1
        is SuffixToken.Text if b is SuffixToken.Num -> 1
        else -> 0
    }
}
