package dev.hivens.backgrounds

import dev.hivens.background.api.BackgroundApi
import dev.hivens.background.api.BackgroundKeys
import dev.hivens.background.api.BackgroundSource
import dev.hivens.background.api.LedgeBoard
import dev.hivens.services.find
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.KeyContribution
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleKeys
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.api.TakenContribution
import dev.hivens.widget.api.TakenContributions
import dev.hivens.widget.api.flowSource
import dev.hivens.widget.api.ofKind
import dev.hivens.widget.model.ApiVersion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * The backgrounds as the application carries them: compiled in, brought in by a document that names [ID], taking the
 * [BackgroundSource] contributions of every module brought in and answering them as [BackgroundKeys.Sources].
 */
object BackgroundsModule : CompiledModule {
    const val ID: String = "nexira.backgrounds"

    override val id: String = ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(BackgroundsModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(BackgroundApi.ID to BackgroundApi.VERSION)
    override val contributionKinds: List<Class<out ModuleContribution>> = listOf(BackgroundSource::class.java)
    override val contributions: List<ModuleContribution> = listOf(BackgroundsKeys)

    private const val NAME = "backgrounds.name"
}

/** [BackgroundKeys.Sources], from what the host hands over of the kind this module takes, and a board of ledges per composition. */
object BackgroundsKeys : KeyContribution {
    override val id: String = "backgrounds.keys"
    override val label: String = "Backgrounds"

    override fun declare(keys: ModuleKeys) {
        keys.source(BackgroundKeys.Sources, sample = { emptyList() }) { app ->
            // A host that hands over no contributions has no sources, and the backdrop draws the picture or the page.
            val taken = app.services.find<TakenContributions>()?.all ?: MutableStateFlow(emptyList())
            flowSource(sourcesOf(taken, app.coroutineScope))
        }
        keys.source(BackgroundKeys.Ledges, sample = { LedgeBoard() }) { flowSource(MutableStateFlow(LedgeBoard())) }
    }
}

/**
 * The sources among [taken], in the order the host hands them over, the compiled modules' first, which puts the
 * launcher's own default first. A second source of an id already listed is left out, so a jar cannot take the place of
 * a source the person chose by its id.
 */
internal fun sourcesOf(taken: StateFlow<List<TakenContribution<ModuleContribution>>>, scope: CoroutineScope): StateFlow<List<BackgroundSource>> {
    fun read(all: List<TakenContribution<ModuleContribution>>) = all.ofKind<BackgroundSource>().map { it.item }.distinctBy { it.id }
    return taken.map(::read).stateIn(scope, SharingStarted.Eagerly, read(taken.value))
}
