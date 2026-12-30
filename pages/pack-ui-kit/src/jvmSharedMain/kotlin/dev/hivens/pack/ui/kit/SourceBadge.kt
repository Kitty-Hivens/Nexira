package dev.hivens.pack.ui.kit

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.hivens.catalogue.api.CatalogueKeys
import dev.hivens.packs.api.PackOrigin
import dev.hivens.i18n.api.strings
import dev.hivens.ui.nx.NxSourceBadge
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull

// Provenance pill wrappers: map a pack's [PackOrigin] onto the neutral [NxSourceBadge], so the
// label and the brand colour live in one place.

@Composable
fun SourceBadge(origin: PackOrigin, modifier: Modifier = Modifier) {
    NxSourceBadge(label = sourceName(origin), color = originColor(origin), modifier = modifier)
}

/** The pill for a source by its id, the way the packs and catalogue APIs carry it. */
@Composable
fun SourceBadge(origin: String, modifier: Modifier = Modifier) = SourceBadge(PackOrigin(origin), modifier)

/**
 * What a pack's source is called. A local and a SmartyCraft pack are the core's own and
 * named here. Any other source is named the way the catalogue lists it, in the words of
 * the module that brings it, and a source no module brings is named by its id and said
 * not to be loaded: the pack still lists, opens and plays, and this is why its source has
 * no page.
 */
@Composable
fun sourceName(origin: PackOrigin): String {
    val s = strings(PackUiKitModule.ID)
    // Absent without the catalogue module, and then no source is loaded.
    val declared = rememberScopedSource(CatalogueKeys.Sources).valueOrNull()?.firstOrNull { it.id == origin.id }
    return when {
        origin == PackOrigin.Local -> s.text("packSourceLocal")
        origin == PackOrigin.Smartycraft -> "SmartyCraft"
        declared == null -> s.text("packSourceMissing", origin.id)
        else -> strings(declared.module).text(declared.label)
    }
}

/** What a source is called by its id, the way the packs and catalogue APIs carry it. */
@Composable
fun sourceName(origin: String): String = sourceName(PackOrigin(origin))
