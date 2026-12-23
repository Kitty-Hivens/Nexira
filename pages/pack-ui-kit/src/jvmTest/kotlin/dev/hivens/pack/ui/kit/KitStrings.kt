package dev.hivens.pack.ui.kit

import dev.hivens.i18n.I18nEngine
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.take

/** The kit's localized strings in [language], as the localization module serves them. */
internal fun kitStrings(language: String): Strings =
    I18nEngine(null, language).apply { take(PackUiKitModule.ID, PackUiKitModule.strings) }.current.value.strings(PackUiKitModule.ID)
