package dev.hivens.i18n.api

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/** A language with translations, shipped or added by a person. */
data class LanguageInfo(
    /** The language tag, `ru` or `pt-BR`. Also the folder its custom translations live in. */
    val tag: String,
    /** What the language calls itself, as the language picker lists it. */
    val nativeName: String,
    /** The plural rule family, as the translations page of the docs lists them. */
    val plural: String,
    /** The languages a missing message is looked up in next, in order, before English. */
    val fallbacks: List<String> = emptyList(),
)

/** The messages of one namespace in one language. Nothing here blocks or reads a file. */
interface Strings {
    /** A module's id, or `nexira` for the launcher's own messages. */
    val namespace: String

    /** The language tag. */
    val language: String

    /** The language as a JDK locale, for dates and numbers formatted beside the messages. */
    val locale: Locale

    /**
     * The message for [key] with [args] in it: in this language, then in each language it falls
     * back to, then in English, then [key] itself.
     */
    fun text(key: String, vararg args: Any?): String

    /** Whether any language in the chain has a message for [key]. */
    fun has(key: String): Boolean
}

/**
 * Every namespace's messages in one language, as a snapshot: a new one is made when the language or a translation
 * changes.
 */
interface Translator {
    val language: LanguageInfo

    fun strings(namespace: String): Strings

    /** The same messages in the language [tag], or this translator where no such language is installed. */
    fun inLanguage(tag: String): Translator

    companion object {
        /** Every key shown as itself, what a composition without the localization module reads. */
        val KEYS: Translator = KeysOnly(LanguageInfo("en", "English", "one-other"))
    }
}

/**
 * The current translator and every change to it, for code that formats messages outside a composition: a notice, a
 * log line a person reads.
 */
interface Translations {
    val current: StateFlow<Translator>

    /** Every language installed, the shipped ones first. */
    val languages: StateFlow<List<LanguageInfo>>

    /**
     * The languages messages are read in now, best first: the current one and its fallbacks, without the English
     * every lookup ends in unless a language names it. For content fetched in a language from elsewhere, which takes
     * the first of these it has.
     */
    val readingOrder: List<String> get() = listOf(current.value.language.tag)

    /** The messages of [namespace] in the current language. */
    fun strings(namespace: String): Strings = current.value.strings(namespace)
}

private class KeysOnly(override val language: LanguageInfo) : Translator {
    override fun strings(namespace: String): Strings = object : Strings {
        override val namespace = namespace
        override val language = this@KeysOnly.language.tag
        override val locale: Locale = Locale.forLanguageTag(this@KeysOnly.language.tag)
        override fun text(key: String, vararg args: Any?): String = key
        override fun has(key: String): Boolean = false
    }

    override fun inLanguage(tag: String): Translator = this
}

/** [Translations] holding one [translator] that never changes, for a test or a host with nothing to switch. */
class FixedTranslations(translator: Translator) : Translations {
    private val flow = MutableStateFlow(translator)
    override val current: StateFlow<Translator> = flow.asStateFlow()
    override val languages: StateFlow<List<LanguageInfo>> = MutableStateFlow(listOf(translator.language)).asStateFlow()
}
