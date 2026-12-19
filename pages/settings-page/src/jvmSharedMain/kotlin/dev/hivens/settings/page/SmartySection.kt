package dev.hivens.settings.page

import androidx.compose.runtime.Composable
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.nx.NxSection
import dev.hivens.ui.nx.NxToggle

/**
 * How an SC-bound pack reaches SmartyCraft: the authlib-redirect agent, which is a no-op for a pack that declares
 * no SC binding, and whether a launch trusts the session already in hand.
 *
 * The mechanism lives in the launcher; this screen only flips the persisted flags.
 */
@Composable
internal fun SmartySection(
    form: SettingsFormState,
    save: () -> Unit,
) {
    val s = strings(SettingsPageModule.ID)

    NxSection(s.text("settingsSectionSmarty")) {
        NxToggle(s.text("settingsNetworkAgentTitle"), form.useNetworkAgent, description = s.text("settingsNetworkAgentDesc"), icon = NxIcon.Lan) {
            form.useNetworkAgent = it; save()
        }

        NxToggle(s.text("settingsReuseSessionTitle"), form.experimentalReuseSession, description = s.text("settingsReuseSessionDesc"), icon = NxIcon.Sync) {
            form.experimentalReuseSession = it; save()
        }
    }
}
