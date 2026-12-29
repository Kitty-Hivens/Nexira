package dev.hivens.worlds.nx

import dev.hivens.i18n.I18nEngine
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.Translator
import dev.hivens.i18n.take

/** The module's own words in the language [tag], as the language module serves them. */
internal fun translator(tag: String): Translator =
    I18nEngine(null, tag).apply { take(WorldsNxModule.ID, WorldsNxModule.strings) }.current.value

internal fun words(tag: String): Strings = translator(tag).strings(WorldsNxModule.ID)
