package dev.hivens.settings.page

import androidx.compose.runtime.Composable
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.core.security.SslBypassStore
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.services.get
import dev.hivens.system.api.HostActions
import dev.hivens.system.api.HostSystemKeys
import dev.hivens.system.api.NoHostActions
import dev.hivens.module.api.HostFiles
import dev.hivens.widget.api.KeyContribution
import dev.hivens.widget.api.ModuleKeys
import dev.hivens.widget.api.flowSource
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull
import dev.hivens.widget.model.SourceKey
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
