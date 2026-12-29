package dev.hivens.catalogue.kit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import dev.hivens.catalogue.api.GameVersionGroup
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings
import dev.hivens.pack.ui.kit.loaderNames

/**
 * The label of a catalogue category id in [this], the kit's own words: the language's word for one of the modpack
 * categories, else a casing of the id itself, split on `-` and `_` and title-cased ("kitchen-sink" -> "Kitchen Sink").
 * A list that may hold a loader among its categories asks [tagLabel].
 */
fun Strings.categoryLabel(id: String): String =
    "category.$id".let { key -> if (has(key)) text(key) else humanizedCategory(id) }

/** The label of [group] in [this], the kit's own words: the name people use for a whole era of old versions, else its range. */
fun Strings.gameVersionLabel(group: GameVersionGroup): String =
    "versionSpan.${group.label}".let { key -> if (has(key)) text(key) else group.label }

/** The kit's own words, which name the catalogue's categories and say how an install went, in the language this part of the composition is drawn in. */
@Composable
@ReadOnlyComposable
fun kitWords(): Strings = strings(CatalogueKitModule.ID)

/** What a project is tagged with as it is read: a loader by the name it writes itself, anything else as a category. */
@Composable
fun tagLabel(tag: String): String {
    val loaders = loaderNames()
    return if (tag in loaders) loaders[tag] else kitWords().categoryLabel(tag)
}

private fun humanizedCategory(raw: String): String = raw.split('-', '_', ' ')
    .filter { it.isNotBlank() }
    .joinToString(" ") { it.replaceFirstChar(Char::uppercaseChar) }
