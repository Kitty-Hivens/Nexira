package dev.hivens.ui.threshold

import dev.hivens.core.data.ModuleId
import dev.hivens.i18n.api.Strings
import dev.hivens.recovery.api.Reset
import dev.hivens.recovery.api.RecoveryActions
import dev.hivens.recovery.api.Switchable
import dev.hivens.ui.bootstrap.RecoveryIo
import java.nio.file.Path

/**
 * What a recovery may do, answered by the launcher itself.
 *
 * It is here rather than in the recovery module because it is a list of other people's file names: the settings
 * of the engine, the person's own interface, the files of every settings domain, what the widgets kept. The host
 * is the only part that knows all of them, which is exactly why this surface used to live here whole.
 *
 * That is the thing to undo next, not this class. When a module can say in its manifest which files under the data
 * directory are its own, this is read from the manifests instead, and a manifest is readable without loading the
 * module, which is the case the whole surface exists for.
 *
 * Every call works on files and no service, and nothing here is undone.
 */
internal class LauncherRecoveryActions(
    private val dataDir: Path,
    private val strings: Strings,
    private val onProceed: () -> Boolean,
    private val onQuit: () -> Unit,
) : RecoveryActions {

    private val disabled: Set<String> get() = RecoveryIo.readDisabledModules(dataDir)

    override val switchable: List<Switchable> = ModuleId.entries.map { module ->
        val (icon, label) = when (module) {
            ModuleId.Tray -> "move_to_inbox" to "recoveryModuleTray"
            ModuleId.Notify -> "campaign" to "recoveryModuleNotify"
            ModuleId.Skinema -> "wallpaper" to "recoveryModuleSkinema"
            ModuleId.Keyring -> "vpn_key" to "recoveryModuleKeyring"
        }
        Switchable(id = module.id, name = strings.text(label), on = module.id !in disabled, icon = icon)
    }

    override fun switch(id: String, on: Boolean) {
        val now = disabled
        RecoveryIo.writeDisabledModules(dataDir, if (on) now - id else now + id)
    }

    override val resets: List<Reset> = listOf(
        Reset(LAYOUT, strings.text("recoveryResetLayout"), strings.text("recoveryResetLayoutBody"), "view_quilt"),
        Reset(CUSTOMIZATION, strings.text("recoveryResetCustomization"), strings.text("recoveryResetCustomizationBody"), "palette"),
        Reset(WIDGET_STATE, strings.text("recoveryResetWidgetState"), strings.text("recoveryResetWidgetStateBody"), "widgets"),
        Reset(SETTINGS, strings.text("recoveryResetSettings"), strings.text("recoveryResetSettingsBody"), "settings"),
    )

    override fun reset(id: String) {
        when (id) {
            LAYOUT -> RecoveryIo.resetLayout(dataDir)
            CUSTOMIZATION -> RecoveryIo.resetCustomization(dataDir)
            WIDGET_STATE -> RecoveryIo.resetWidgetState(dataDir)
            SETTINGS -> RecoveryIo.resetSettings(dataDir)
        }
    }

    override fun proceed(): Boolean = onProceed()

    override fun quit() = onQuit()

    private companion object {
        const val LAYOUT = "layout"
        const val CUSTOMIZATION = "customization"
        const val WIDGET_STATE = "widget-state"
        const val SETTINGS = "settings"
    }
}
