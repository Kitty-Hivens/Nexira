package dev.hivens.media.player

import dev.hivens.i18n.I18nEngine
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.Translator
import dev.hivens.i18n.take
import dev.hivens.media.api.MediaApi

/** The media module's own words in the language [tag], as the language module serves them, for a test with no engine around. */
internal fun mediaTranslator(tag: String): Translator =
    I18nEngine(null, tag).apply { take(MediaApi.ID, MediaModule.strings) }.current.value

/** The media module's own words in the language [tag]. See [mediaTranslator]. */
internal fun mediaStrings(tag: String): Strings = mediaTranslator(tag).strings(MediaApi.ID)
