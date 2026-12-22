package dev.hivens.diagnostics

import dev.hivens.redaction.Redactor

/** Takes out of a text about to leave the machine what it must not carry: secrets, and the name of the account in a path. */
internal object Scrub {

    fun clean(text: String): String = foldHome(Redactor.redact(text))

    /**
     * [text] with the home folder written as `~` wherever it stands. Only a whole path segment is folded: `/home/al`
     * does not swallow `/home/alice`.
     *
     * A Windows home is found in any case and however its separators are written: as they are, turned the way a URL has
     * them, or doubled the way JSON does.
     */
    fun foldHome(text: String, home: String = System.getProperty("user.home") ?: ""): String {
        val normalisedHome = home.trimEnd('/', '\\')
        if (normalisedHome.isBlank()) return text
        val windows = '\\' in normalisedHome
        val spelled = normalisedHome.split('\\').joinToString(if (windows) """(?:\\{1,2}|/)""" else "") { Regex.escape(it) }
        val options = if (windows) setOf(RegexOption.IGNORE_CASE) else emptySet()
        return Regex(spelled + "(?![\\w.-])", options).replace(text, "~")
    }
}
