package dev.hivens.recovery

import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.recovery.api.RecoveryApi
import dev.hivens.recovery.api.RecoveryKeys
import dev.hivens.scope.BootValues
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.bootAnswers
import dev.hivens.scope.flowSource
import dev.hivens.ui.nx.NxUi
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The launcher's own recovery as the application carries it: compiled in and answered before the boot, which is
 * when it is wanted.
 *
 * Compiled in rather than loaded, and for this module that is the whole design rather than a convenience. It is
 * drawn when a module could not be loaded, when the boot threw, or when the interface was given up on, so a
 * recovery that arrived as a jar would be a floor made of the thing it catches.
 */
object RecoveryModule : CompiledModule {
    const val ID: String = "nexira.recovery.desktop"

    override val id: String = ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(RecoveryModule::class.java, ID)
    override val provides: Map<String, ApiVersion> = mapOf(RecoveryApi.ID to RecoveryApi.VERSION)

    /** What it draws with, so a change to the components is a version it can be refused on. */
    override val requires: Map<String, ApiVersion> = mapOf(NxUi.ID to NxUi.VERSION)

    // The words by the language module, and the look's icons and manager because the kit it is drawn with
    // reads them: a recovery with neither still draws, in the base look and with its keys for words.
    override val uses: Map<String, ApiVersion> = mapOf(
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        IconApi.ID to IconApi.VERSION,
    )

    override val contributions: List<ModuleContribution> = listOf(
        RecoveryDesktopKeys,
        bootAnswers { BootValues.of { put(RecoveryKeys.Surface, RecoveryDesktopSurface) } },
    )

    private const val NAME = "recovery.name"
}

/** [RecoveryKeys.Surface] at the app level as well, the same surface a failed boot was drawn with. */
object RecoveryDesktopKeys : KeyContribution {
    override val id: String = "recovery.desktop.keys"
    override val label: String = "Recovery"

    override fun declare(keys: ModuleKeys) {
        keys.source(RecoveryKeys.Surface, sample = { RecoveryDesktopSurface }) { flowSource(MutableStateFlow(RecoveryDesktopSurface)) }
    }
}
