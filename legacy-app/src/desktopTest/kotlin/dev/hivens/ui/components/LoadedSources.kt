package dev.hivens.ui.components

import dev.hivens.catalogue.api.CatalogueKeys
import dev.hivens.catalogue.api.SourceView
import dev.hivens.source.mirror.MirrorPackSource
import dev.hivens.source.mirror.MirrorSourceModule
import dev.hivens.source.modrinth.ModrinthPackSource
import dev.hivens.source.modrinth.ModrinthSourceModule
import dev.hivens.widget.api.WidgetDataRegistry
import dev.hivens.widget.api.flowSource
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The app's data with the two sources the build carries brought in, the way a host
 * lists them, for a sheet that draws a source badge outside the launcher.
 */
internal fun loadedSources(): WidgetDataRegistry = WidgetDataRegistry().apply {
    register(
        CatalogueKeys.Sources,
        flowSource(
            MutableStateFlow(
                listOf(
                    SourceView(MirrorPackSource.id, MirrorSourceModule.ID, MirrorPackSource.label),
                    SourceView(ModrinthPackSource.id, ModrinthSourceModule.ID, ModrinthPackSource.label),
                ),
            ),
        ),
    )
}
