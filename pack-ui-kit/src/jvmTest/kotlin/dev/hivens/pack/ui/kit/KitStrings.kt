package dev.hivens.pack.ui.kit

import dev.hivens.i18n.api.Strings
import java.text.MessageFormat
import java.util.Locale

/** The kit's own words in [language], read off its table as the language module would serve them. */
internal fun kitStrings(language: String): Strings = object : Strings {
    private val table = PackUiKitModule.strings.tables.getValue(language)
    override val namespace = PackUiKitModule.ID
    override val language = language
    override val locale: Locale = Locale.forLanguageTag(language)
    override fun text(key: String, vararg args: Any?): String = table[key]?.let { MessageFormat(it, locale).format(args) } ?: key
    override fun has(key: String): Boolean = key in table
}
