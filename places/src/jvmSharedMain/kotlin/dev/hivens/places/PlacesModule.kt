package dev.hivens.places

import dev.hivens.places.api.PlaceContribution
import dev.hivens.places.api.PlaceView
import dev.hivens.places.api.PlacesApi
import dev.hivens.places.api.PlacesKeys
import dev.hivens.services.find
import dev.hivens.services.get
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.KeyContribution
import dev.hivens.widget.api.LevelContext
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleKeys
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.api.TakenContribution
import dev.hivens.widget.api.TakenContributions
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.api.command
import dev.hivens.widget.api.flowSource
import dev.hivens.widget.api.ofKind
import dev.hivens.widget.api.service
import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.ScopeLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The places module as the application carries it: compiled in, and brought in by a document that names [PlacesApi.ID].
 * It takes the places the modules contribute, answers which one is open in each composition, and brings the widget that
 * draws the open one.
 */
object PlacesModule : CompiledModule {
    override val id: String = PlacesApi.ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(PlacesModule::class.java, PlacesApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(PlacesApi.ID to PlacesApi.VERSION)

    // The API's own object lives in the API artifact's package, so the package is read off it.
    override val apiPackages: Map<String, Set<String>> = mapOf(PlacesApi.ID to setOf(PlacesApi::class.java.name.substringBeforeLast('.')))
    override val contributionKinds: List<Class<out ModuleContribution>> = listOf(PlaceContribution::class.java)
    override val contributions: List<ModuleContribution> = listOf(PlacesKeysContribution)
    override val widgets: WidgetRegistry get() = placesWidgets

    private const val NAME = "places.name"
}

/** The keys of [PlacesKeys] the places module answers, per composition. */
object PlacesKeysContribution : KeyContribution {
    override val id: String = "places.keys"
    override val label: String = "Places"

    override fun declare(keys: ModuleKeys) {
        keys.service(ScopeLevel.Composition) { OpenPlaces() }
        keys.source(PlacesKeys.Places, sample = { emptyList() }) { composition ->
            val taken = composition.services.find<TakenContributions>()?.all ?: MutableStateFlow(emptyList())
            val places = taken.map { all -> placesOf(all.ofKind()) }
            flowSource(places.stateIn(composition.coroutineScope, SharingStarted.Eagerly, placesOf(taken.value.ofKind())))
        }
        keys.source(PlacesKeys.Opened, sample = { null }) { composition -> flowSource(composition.openPlace().opened) }
        keys.command(PlacesKeys.Open) { composition ->
            val open = composition.openPlace()
            command { id -> open.open(id) }
        }
    }
}

/** The open place of the composition this level is, made by the first of its keys read. */
private fun LevelContext.openPlace(): OpenPlace = services.get<OpenPlaces>().of(this)

/** What a composition's level keeps of its open place, one per level. */
internal class OpenPlaces {
    private var place: OpenPlace? = null

    @Synchronized
    fun of(composition: LevelContext): OpenPlace = place ?: OpenPlace(composition.find(PlacesKeys.Places)?.state ?: MutableStateFlow(emptyList()), composition).also { place = it }
}

/**
 * The place a composition has open, if any, among [places]. Moved from any thread. A place whose module goes away
 * closes, and an id no module brought opens nothing.
 */
internal class OpenPlace(private val places: StateFlow<List<PlaceView>>, composition: LevelContext?) {
    private val state = MutableStateFlow<String?>(null)

    val opened: StateFlow<String?> = state.asStateFlow()

    init {
        composition?.coroutineScope?.launch {
            places.collect { all -> state.value = state.value?.takeIf { id -> all.any { it.id == id } } }
        }
    }

    fun open(id: String?) {
        state.value = id?.takeIf { wanted -> places.value.any { it.id == wanted } }
    }
}

/**
 * The places the modules brought, each id once, the first to bring an id keeping it: grouped as their groups first came,
 * and by order within a group.
 */
internal fun placesOf(contributed: List<TakenContribution<PlaceContribution>>): List<PlaceView> {
    val views = contributed.distinctBy { it.item.id }.map { taken ->
        val place = taken.item
        PlaceView(id = place.id, label = place.label, owner = taken.moduleId, group = place.group, hint = place.hint, order = place.order, kind = place.kind)
    }
    val groups = views.map { it.group }.distinct()
    return views.sortedWith(compareBy({ groups.indexOf(it.group) }, { it.order }))
}
