package dev.hivens.settings.page

import androidx.compose.runtime.Composable
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.launch.api.JavaRuntimes
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.services.find
import dev.hivens.services.get
import dev.hivens.settings.page.api.SettingsSectionContribution
import dev.hivens.system.api.HostActions
import dev.hivens.system.api.HostSystemKeys
import dev.hivens.system.api.NoHostActions
import dev.hivens.module.api.HostFiles
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.TakenContribution
import dev.hivens.module.api.TakenContributions
import dev.hivens.module.api.ofKind
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.flowSource
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.scope.SourceKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * What the settings page is made from: the launcher's settings, the host's files of this module, whose [HostFiles.write]
 * runs a save where the host runs its own, where the launcher keeps its files, and the Javas it keeps for games, null
 * where the host keeps none.
 */
class SettingsParts internal constructor(
    val settings: ISettingsService,
    val files: HostFiles,
    val paths: PlatformPaths,
    internal val javas: JavaShelf?,
)

/** The settings page's own key to what it is made from. This module declares and answers it, and no API names it. */
internal val SettingsPartsSource: SourceKey<SettingsParts> = SourceKey("settings.page.parts")

/** The sections modules bring, as they come and go. The same: no API names it. */
internal val SettingsSectionsSource: SourceKey<List<TakenContribution<SettingsSectionContribution>>> = SourceKey("settings.page.sections")

/** What the settings page is made from, or null where this module is not brought in. */
@Composable
internal fun settingsParts(): SettingsParts? = rememberScopedSource(SettingsPartsSource).valueOrNull()

/** The host's actions, or [NoHostActions] where the host offers none or nothing answers [HostSystemKeys.Actions]. */
@Composable
internal fun rememberHostActions(): HostActions = rememberScopedSource(HostSystemKeys.Actions).valueOrNull() ?: NoHostActions

/** What the settings page is made from, out of what the host offers every module. */
internal object SettingsPageKeys : KeyContribution {
    override val id: String = "settings.page.keys"
    override val label: String = "Settings page"

    override fun declare(keys: ModuleKeys) {
        keys.source(SettingsPartsSource) { app ->
            val services = app.services
            flowSource(
                MutableStateFlow(
                    SettingsParts(
                        settings = services.get(),
                        files    = services.get(),
                        paths    = services.get(),
                        javas    = services.find<JavaRuntimes>()?.let { JavaShelf(it, app.coroutineScope) },
                    ),
                ),
            )
        }
        keys.source(SettingsSectionsSource, sample = { emptyList() }) { app ->
            val taken = app.services.find<TakenContributions>()?.all ?: MutableStateFlow(emptyList())
            fun sections(all: List<TakenContribution<ModuleContribution>>) = all.ofKind<SettingsSectionContribution>()
            flowSource(taken.map(::sections).stateIn(app.coroutineScope, SharingStarted.Eagerly, sections(taken.value)))
        }
    }
}
