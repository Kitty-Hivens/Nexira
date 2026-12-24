package dev.hivens.backgrounds

import dev.hivens.background.api.BackgroundApi
import dev.hivens.background.api.BackgroundKeys
import dev.hivens.background.api.BackgroundSettings
import dev.hivens.background.api.BackgroundSource
import dev.hivens.background.api.LedgeBoard
import dev.hivens.services.ScopeLevel
import dev.hivens.services.find
import dev.hivens.services.get
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.HostFiles
import dev.hivens.scope.KeyContribution
import dev.hivens.module.api.ModuleContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.module.api.ModuleStrings
import dev.hivens.module.api.TakenContribution
import dev.hivens.module.api.TakenContributions
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.scope.service
import dev.hivens.module.api.ofKind
import dev.hivens.module.ApiVersion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * The backgrounds as the application carries them: compiled in. They keep the wallpaper's settings, and take the
 * [BackgroundSource] contributions of every module brought in, answering them as [BackgroundKeys.Sources].
 */
object BackgroundsModule : CompiledModule {
    const val ID: String = "nexira.backgrounds"

    /** The wallpaper's settings, under the data directory, where a launcher from before the module kept them. */
    const val SETTINGS_FILE: String = "background.json"

    override val id: String = ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(BackgroundsModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(BackgroundApi.ID to BackgroundApi.VERSION)
    override val contributionKinds: List<Class<out ModuleContribution>> = listOf(BackgroundSource::class.java)
    override val contributions: List<ModuleContribution> = listOf(BackgroundsKeys)

    private const val NAME = "backgrounds.name"
}

/** The wallpaper's settings, the sources from what the host hands over of the kind this module takes, and a board of ledges per composition. */
object BackgroundsKeys : KeyContribution {
    override val id: String = "backgrounds.keys"
    override val label: String = "Backgrounds"

    override fun declare(keys: ModuleKeys) {
        keys.files(BackgroundsModule.SETTINGS_FILE)
        keys.service(ScopeLevel.App) { context ->
            val files = context.services.find<HostFiles>()
            val file = files?.claimed(BackgroundsModule.SETTINGS_FILE)
            WallpaperSettings(file) { content -> if (files != null && file != null) files.write("the wallpaper's settings") { files.publish(file, content()) } }
        }
        keys.source(BackgroundKeys.Settings, sample = { BackgroundSettings() }) { app -> flowSource(app.services.get<WallpaperSettings>().value) }
        keys.command(BackgroundKeys.Update) { app -> command(app.services.get<WallpaperSettings>()::update) }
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
