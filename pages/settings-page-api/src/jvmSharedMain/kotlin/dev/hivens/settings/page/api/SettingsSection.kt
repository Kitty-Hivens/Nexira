package dev.hivens.settings.page.api

import dev.hivens.module.api.ModuleContribution
import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceKey

/**
 * A section of the launcher's settings that another module brings, for what the person can adjust of that module's own.
 *
 * The page lists it under [label], and draws each of [settings] as the switch, the slider or the row of choices it is, in
 * the module's strings. It keeps nothing: what is set is the module's, in a settings domain of its own say, read by
 * [values] and changed by [change]. The section goes with its module.
 *
 * Carried like any other contribution: a jar lists it as a service under this interface's name, and a module compiled into
 * the launcher lists it among its contributions.
 */
interface SettingsSectionContribution : ModuleContribution {
    /** What stands beside [label] in the list, a Material Symbols name. */
    val icon: String

    /** Where it stands among the sections modules bring, the lowest first. */
    val rank: Int get() = Int.MAX_VALUE

    /**
     * What is set, by the key of the setting, each as [dev.hivens.module.api.ModuleValues] encodes it. One with nothing here
     * stands at the default it declares. An app key of the module's own.
     */
    val values: SourceKey<Map<String, String>>

    /** Sets one of them. An app key of the module's own. */
    val change: CommandKey<SettingValue>
}

/** [value], as [dev.hivens.module.api.ModuleValues] encodes it, for the setting declared under [key]. */
data class SettingValue(val key: String, val value: String)
