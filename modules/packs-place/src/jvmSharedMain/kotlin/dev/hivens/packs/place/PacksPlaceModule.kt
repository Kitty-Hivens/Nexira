package dev.hivens.packs.place

import dev.hivens.background.api.BackgroundApi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.launch.api.LaunchApi
import dev.hivens.packs.api.PacksApi
import dev.hivens.places.api.PlaceContribution
import dev.hivens.places.api.PlaceGroups
import dev.hivens.places.api.PlaceHints
import dev.hivens.places.api.PlacesApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.widget.api.widgetsOf
import dev.hivens.module.ApiVersion
import dev.hivens.widget.model.WidgetKind

/**
 * The packs place as the application carries it: compiled in. It brings
 * the place `packs`, gathered with what is for playing and pictured as a few houses, and the book that draws it.
 */
object PacksPlaceModule : CompiledModule {
    const val ID: String = "nexira.packs.place"

    /** The place's id, what a navigation opens it by. */
    const val PLACE: String = "packs"

    override val id: String = ID
    override val name: String = PacksPlaceWords.NAME
    override val strings: ModuleStrings = ModuleStrings.resources(PacksPlaceModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(PacksApi.ID to PacksApi.VERSION, PlacesApi.ID to PlacesApi.VERSION)
    // The book's top is a ledge for the background's snow where the background is there.
    // A loader is written by its own name, in the words of the module that brought it.
    override val uses: Map<String, ApiVersion> = mapOf(
        BackgroundApi.ID to BackgroundApi.VERSION,
        LaunchApi.ID to LaunchApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(
        PlaceContribution(PLACE, PacksPlaceWords.LABEL, WidgetKind(BOOK), PlaceGroups.PLAY, PlaceHints.COTTAGES, order = 0),
        widgetsOf(packsPlaceWidgets),
    )

    /** The book's widget kind. */
    const val BOOK: String = "packs.place.book"
}

/** The keys of this module's words. */
internal object PacksPlaceWords {
    const val NAME = "packs.place.name"
    const val LABEL = "packs.place.label"
    const val PLAY = "packs.place.play"
    const val STOP = "packs.place.stop"
    const val PREPARING = "packs.place.preparing"
    const val DOWNLOADING = "packs.place.downloading"
    const val RUNNING = "packs.place.running"
    const val STOPPING = "packs.place.stopping"
    const val FAILED = "packs.place.failed"
    const val EMPTY = "packs.place.empty"
}
