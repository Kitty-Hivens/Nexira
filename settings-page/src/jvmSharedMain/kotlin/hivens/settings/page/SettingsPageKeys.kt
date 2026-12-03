package hivens.settings.page

import androidx.compose.runtime.Composable
import hivens.core.api.interfaces.ISettingsService
import hivens.core.security.SslBypassStore
import hivens.launcher.platform.PlatformPaths
import hivens.services.get
import hivens.system.api.HostActions
import hivens.system.api.HostSystemKeys
import hivens.system.api.NoHostActions
import hivens.widget.api.HostFiles
import hivens.widget.api.KeyContribution
import hivens.widget.api.ModuleKeys
import hivens.widget.api.flowSource
import hivens.widget.api.rememberScopedSource
import hivens.widget.api.valueOrNull
import hivens.widget.model.SourceKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * What the settings page is made from: the launcher's settings, the host's files of this module, whose [HostFiles.write]
 * runs a save where the host runs its own, where the launcher keeps its files, the certificates the person let through,
 * and the app's scope, which a diagnostic bundle outlives the page on.
 */
class SettingsParts internal constructor(
    val settings: ISettingsService,
    val files: HostFiles,
    val paths: PlatformPaths,
    val bypasses: SslBypassStore,
    val appScope: CoroutineScope,
)

/** The settings page's own key to what it is made from. This module declares and answers it, and no API names it. */
internal val SettingsPartsSource: SourceKey<SettingsParts> = SourceKey("settings.page.parts")

/** What the settings page is made from, or null where this module is not brought in. */
@Composable
internal fun settingsParts(): SettingsParts? = rememberScopedSource(SettingsPartsSource).valueOrNull()

/** The host's actions, or [NoHostActions] where the host offers none or nothing answers [HostSystemKeys.Actions]. */
@Composable
internal fun rememberHostActions(): HostActions = rememberScopedSource(HostSystemKeys.Actions).valueOrNull() ?: NoHostActions

/** What the settings page is made from, out of what the host offers under its engine and sign-in APIs and to every module. */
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
                        bypasses = services.get(),
                        appScope = app.coroutineScope,
                    ),
                ),
            )
        }
    }
}
