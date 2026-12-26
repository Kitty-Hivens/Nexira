package dev.hivens.settings.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.hivens.i18n.api.strings
import dev.hivens.module.api.ModuleValues
import dev.hivens.module.api.TakenContribution
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.settings.page.api.SettingValue
import dev.hivens.settings.page.api.SettingsSectionContribution
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.nx.NxModuleSetting
import dev.hivens.ui.nx.NxSection

/** One line of the settings' list: a category of the page's own, or a section a module brought. */
internal sealed interface SettingsEntry {
    /** What the entry shown is remembered by. */
    val id: String
    val icon: IconKey

    @Composable
    fun label(): String

    data class Own(val category: SettingsCategory) : SettingsEntry {
        override val id: String get() = category.name
        override val icon: IconKey get() = category.icon

        @Composable
        override fun label(): String = category.label(strings(SettingsPageModule.ID))
    }

    class Brought(val section: TakenContribution<SettingsSectionContribution>) : SettingsEntry {
        override val id: String = "${section.moduleId}/${section.item.id}"
        override val icon: IconKey = IconKey.named(section.item.icon)

        @Composable
        override fun label(): String = strings(section.moduleId).text(section.item.label)
    }
}

/** The page's own categories with [brought] between what the launcher looks like and what few people open. */
internal fun entriesWith(brought: List<TakenContribution<SettingsSectionContribution>>): List<SettingsEntry> {
    val (first, last) = SettingsCategory.entries.partition { it < SettingsCategory.Advanced }
    return first.map(SettingsEntry::Own) + brought.sortedBy { it.item.rank }.map(SettingsEntry::Brought) + last.map(SettingsEntry::Own)
}

/** What a module lets be adjusted, at what the module holds of it. Nothing while its keys have no answer. */
@Composable
internal fun BroughtSection(section: TakenContribution<SettingsSectionContribution>) {
    val stored = rememberScopedSource(section.item.values).valueOrNull() ?: return
    val change = rememberScopedCommand(section.item.change) ?: return
    val s = strings(section.moduleId)
    val declared = remember(section.item) { section.item.settings }
    val values = ModuleValues(declared, stored)
    NxSection(s.text(section.item.label)) {
        declared.forEach { setting -> NxModuleSetting(setting, values, { s.text(it) }) { key, value -> change(SettingValue(key, value)) } }
    }
}
