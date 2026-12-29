package dev.hivens.settings.page

import dev.hivens.module.api.NoServices
import dev.hivens.module.api.TakenContribution
import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceKey
import dev.hivens.settings.page.api.SettingValue
import dev.hivens.settings.page.api.SettingsSectionContribution
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the settings' list holds. */
class SettingsEntryTest {

    private class Section(override val id: String, override val rank: Int) : SettingsSectionContribution {
        override val label = "a.name"
        override val icon = "shield"
        override val values = SourceKey<Map<String, String>>("$id.values")
        override val change = CommandKey<SettingValue>("$id.change")
    }

    private fun brought(module: String, id: String, rank: Int) = TakenContribution<SettingsSectionContribution>(module, Section(id, rank), NoServices)

    @Test
    fun `with no module bringing a section the list is the page's own`() =
        assertEquals(SettingsCategory.entries.map { it.name }, entriesWith(emptyList()).map { it.id })

    @Test
    fun `the sections modules bring stand by rank before what few people open, and two of one id are two`() {
        val all = entriesWith(listOf(brought("b", "one", 20), brought("a", "one", 10))).map { it.id }
        assertEquals(listOf("Appearance", "Console", "a/one", "b/one", "Advanced", "Diagnostics"), all)
    }
}
