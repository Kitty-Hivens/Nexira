package dev.hivens.backgrounds

import dev.hivens.window.input.api.WindowInputApi
import dev.hivens.background.api.BackgroundApi
import dev.hivens.background.api.BackgroundKeys
import dev.hivens.background.api.BackgroundSettings
import dev.hivens.background.api.BackgroundSource
import dev.hivens.background.api.IdleWallpaperIntake
import dev.hivens.background.api.LedgeBoard
import dev.hivens.background.api.WallpaperMedia
import dev.hivens.background.api.WallpaperSway
import dev.hivens.backgrounds.generated.BackgroundsWidgetRegistry
import dev.hivens.filepicker.api.FilePickerApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.services.LevelServices
import dev.hivens.system.api.HostSystemKeys
import dev.hivens.system.api.SystemApi
import dev.hivens.themes.api.ThemesApi
import dev.hivens.ui.nx.NxUi
import dev.hivens.widget.api.widgetsOf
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
 * The backgrounds as the application carries them: compiled in. They answer the background API, draw the backdrop, and take
 * the sources, the wallpaper media and the sways the modules bring.
 */
object BackgroundsModule : CompiledModule {
    const val ID: String = "nexira.backgrounds"

    /** The wallpaper's settings, under the data directory, where a launcher from before the module kept them. */
    const val SETTINGS_FILE: String = "background.json"

    /** The wallpapers copied, scaled down and made smaller, under the data directory, as before the module. */
    const val COPIES: String = "background-cache"

    override val id: String = ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(BackgroundsModule::class.java, ID)
    override val provides: Map<String, ApiVersion> = mapOf(BackgroundApi.ID to BackgroundApi.VERSION)
    override val requires: Map<String, ApiVersion> = mapOf(NxUi.ID to NxUi.VERSION)

    // The theme made of a wallpaper, how tall the screens are, the file a person picked, and whether the look moves. It draws
    // without any of them.
    override val uses: Map<String, ApiVersion> = mapOf(
        WindowInputApi.ID to WindowInputApi.VERSION,
        ThemesApi.ID to ThemesApi.VERSION,
        SystemApi.ID to SystemApi.VERSION,
        FilePickerApi.ID to FilePickerApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
    )
    override val contributionKinds: List<Class<out ModuleContribution>> =
        listOf(BackgroundSource::class.java, WallpaperMedia::class.java, WallpaperSway::class.java)
    override val contributions: List<ModuleContribution> = listOf(BackgroundsKeys, widgetsOf(BackgroundsWidgetRegistry))

    private const val NAME = "backgrounds.name"
}

/** The background API's keys, and what the backdrop is drawn with. */
object BackgroundsKeys : KeyContribution {
    override val id: String = "backgrounds.keys"
    override val label: String = "Backgrounds"

    override fun declare(keys: ModuleKeys) {
        keys.files(BackgroundsModule.SETTINGS_FILE, BackgroundsModule.COPIES)
        keys.service(ScopeLevel.App) { context ->
            val files = context.services.find<HostFiles>()
            val file = files?.claimed(BackgroundsModule.SETTINGS_FILE)
            WallpaperSettings(file) { content -> if (files != null && file != null) files.write("the wallpaper's settings") { files.publish(file, content()) } }
        }
        keys.source(BackgroundKeys.Settings, sample = { BackgroundSettings() }) { app -> flowSource(app.services.get<WallpaperSettings>().value) }
        keys.command(BackgroundKeys.Update) { app -> command(app.services.get<WallpaperSettings>()::update) }
        keys.source(BackgroundKeys.Sources, sample = { emptyList() }) { app -> flowSource(broughtOf<BackgroundSource>(app.services.taken(), app.coroutineScope)) }
        keys.service(ScopeLevel.App) { context ->
            val taken = context.services.taken()
            val folder = context.services.find<HostFiles>()?.claimed(BackgroundsModule.COPIES)
            WallpaperParts(folder, broughtOf(taken, context.coroutineScope), broughtOf(taken, context.coroutineScope))
        }
        keys.source(WallpaperPartsKey) { app -> flowSource(MutableStateFlow(app.services.get<WallpaperParts>())) }
        keys.source(BackgroundKeys.Wallpaper, sample = { IdleWallpaperIntake }) { app ->
            val folder = app.services.find<HostFiles>()?.claimed(BackgroundsModule.COPIES)
            val screens = app.find(HostSystemKeys.Screens)?.state
            val intake = if (folder == null) IdleWallpaperIntake else PickedWallpaper(
                folder = folder,
                reader = app.services.get<WallpaperParts>().reader,
                tallest = { screens?.value?.maxOfOrNull { it.heightPx } ?: 0 },
                change = app.services.get<WallpaperSettings>()::update,
                scope = app.coroutineScope,
            )
            flowSource(MutableStateFlow(intake))
        }
        keys.owned(BackgroundKeys.Behind, sample = { false })
        keys.owned(BackgroundKeys.Trouble, sample = { null })
        keys.source(BackgroundKeys.Ledges, sample = { LedgeBoard() }) { flowSource(MutableStateFlow(LedgeBoard())) }
    }
}

/** What the host hands over. Nothing where it hands over no contributions, and then the backdrop draws a picture or the page. */
private fun LevelServices.taken(): StateFlow<List<TakenContribution<ModuleContribution>>> = find<TakenContributions>()?.all ?: MutableStateFlow(emptyList())

/**
 * The contributions of one kind among [taken], in the order the host hands them over, the compiled modules' first, which puts
 * the launcher's own default first. A second one of an id already listed is left out, so a jar cannot take the place of a
 * source the person chose by its id.
 */
internal inline fun <reified C : ModuleContribution> broughtOf(taken: StateFlow<List<TakenContribution<ModuleContribution>>>, scope: CoroutineScope): StateFlow<List<C>> {
    val read = { all: List<TakenContribution<ModuleContribution>> -> all.ofKind<C>().map { it.item }.distinctBy { it.id } }
    return taken.map { read(it) }.stateIn(scope, SharingStarted.Eagerly, read(taken.value))
}
