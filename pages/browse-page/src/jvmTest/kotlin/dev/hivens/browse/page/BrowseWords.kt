package dev.hivens.browse.page

import dev.hivens.catalogue.kit.CatalogueKitModule
import dev.hivens.i18n.I18nEngine
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.Translator
import dev.hivens.i18n.take

/** The words of the browse and of the catalogue kit in the language [tag], as the language module serves them. */
private fun engine(tag: String): I18nEngine = I18nEngine(null, tag).apply {
    take(BrowsePageModule.ID, BrowsePageModule.strings)
    take(CatalogueKitModule.ID, CatalogueKitModule.strings)
}

/** Both of them in [tag], for a part of the browse that is drawn. */
internal fun translator(tag: String): Translator = engine(tag).current.value

/** The browse's own words in [tag]. */
internal fun browseWords(tag: String): Strings = engine(tag).current.value.strings(BrowsePageModule.ID)

/** The catalogue kit's words in [tag], which name the catalogue's categories. */
internal fun kitWords(tag: String): Strings = engine(tag).current.value.strings(CatalogueKitModule.ID)
