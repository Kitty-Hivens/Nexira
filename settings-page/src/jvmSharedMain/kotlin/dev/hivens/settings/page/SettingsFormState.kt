package dev.hivens.settings.page

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.hivens.core.data.ReleaseChannel
import dev.hivens.core.data.SettingsData

/**
 * Mutable form-state holder for the editable surface of the Settings
 * screen. One field per editable setting; each field is its own
 * `mutableStateOf` so Compose recomposition stays granular (flipping a
 * single toggle only invalidates the rows that read that one field).
 * The class is a thin namespace -- it does not centralize behavior, only
 * the ten or so `var x by mutableStateOf(initial.x)` declarations that
 * otherwise sit inline in the composable.
 *
 * Its fields are read and written directly by the section composables in this
 * package, without passing each one as a callback. Public for the host's tests
 * that draw a section in the host's own harness.
 *
 * [mimicOverrideEnabled] / [mimicVersionText] are UI-only state, not
 * 1:1-mapped to [SettingsData]:
 *   - `mimicOverrideEnabled` is derived from whether the persisted
 *     override is non-blank at composition time, then maintained
 *     independently so a user can toggle off, edit the text, toggle on
 *     without losing what they typed.
 *   - `mimicVersionText` is the live edit value; [mergeInto] normalises
 *     it (trim + blank-to-null) before writing to [SettingsData].
 */
@Stable
class SettingsFormState(initial: SettingsData) {
    var closeAfterStart        by mutableStateOf(initial.closeAfterStart)
    var isOfflineMode          by mutableStateOf(initial.isOfflineMode)
    var mandatoryUpdates       by mutableStateOf(initial.mandatoryUpdatesEnabled)
    var autoUpdatePacks        by mutableStateOf(initial.autoUpdatePacks)
    var amberUpdatePolicy      by mutableStateOf(initial.amberUpdatePolicy)
    var jvmBuilderEnabled      by mutableStateOf(initial.jvmBuilderEnabled)
    var adaptiveMemoryEnabled  by mutableStateOf(initial.adaptiveMemoryEnabled)
    var mimicOverrideEnabled   by mutableStateOf(!initial.mimicVersionOverride.isNullOrBlank())
    var mimicVersionText       by mutableStateOf(initial.mimicVersionOverride ?: "")
    var useNetworkAgent        by mutableStateOf(initial.useNetworkAgent)
    var useSmartycraftAuthLib  by mutableStateOf(initial.useSmartycraftAuthLib)
    var experimentalReuseSession by mutableStateOf(initial.experimentalReuseSession)
    var altNewsFeedUrl         by mutableStateOf(initial.altNewsFeedUrl ?: "")
    // Simple pre-releases toggle: ON maps updateChannel to Beta (previews + betas),
    // OFF to Release. The old 5-channel picker is gone; nightly is a separate config
    // flag (SettingsData.nightlyChannel), never surfaced here.
    var preReleasesEnabled     by mutableStateOf(initial.updateChannel != ReleaseChannel.Release)
    var launcherUpdates        by mutableStateOf(initial.launcherUpdates)

    /**
     * Build a [SettingsData] suitable for persistence by overlaying this
     * form's editable fields onto [current] (a freshly-read snapshot, so
     * non-screen fields like server-specific knobs are not clobbered).
     *
     * The mimic-version override is normalized here: empty toggle OR
     * blank text both collapse to null, which is the contract
     * [SettingsData.mimicVersionOverride] expects for "use the shipped
     * default" semantics. Storing a stale non-null value with the toggle
     * off would silently re-arm on next launch via the SettingsRestoreHook.
     */
    fun mergeInto(current: SettingsData): SettingsData {
        val normalisedMimic = if (mimicOverrideEnabled) mimicVersionText.trim().ifBlank { null } else null
        return current.copy(
            closeAfterStart             = closeAfterStart,
            isOfflineMode               = isOfflineMode,
            mandatoryUpdatesEnabled     = mandatoryUpdates,
            autoUpdatePacks             = autoUpdatePacks,
            amberUpdatePolicy           = amberUpdatePolicy,
            jvmBuilderEnabled           = jvmBuilderEnabled,
            adaptiveMemoryEnabled       = adaptiveMemoryEnabled,
            mimicVersionOverride        = normalisedMimic,
            useNetworkAgent             = useNetworkAgent,
            useSmartycraftAuthLib       = useSmartycraftAuthLib,
            experimentalReuseSession    = experimentalReuseSession,
            // Blank is the off state for this one, and null is how the field
            // stores it: an empty string would read as a configured address that
            // fails every validation downstream.
            altNewsFeedUrl              = altNewsFeedUrl.trim().ifBlank { null },
            updateChannel               = if (preReleasesEnabled) ReleaseChannel.Beta else ReleaseChannel.Release,
            launcherUpdates             = launcherUpdates,
        )
    }
}
