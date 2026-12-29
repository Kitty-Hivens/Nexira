package dev.hivens.video.quick

import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleSetting
import dev.hivens.module.api.ModuleValues
import dev.hivens.settings.page.api.SettingValue
import dev.hivens.video.quick.VideoQuickModule.Chosen
import dev.hivens.video.quick.VideoQuickModule.Section
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class SectionTest {
    private val switch = Section.settings.single() as ModuleSetting.Toggle

    @Test
    fun `it is off until the person turns it on, and the section shows what is kept`() {
        assertFalse(Chosen().quick)
        assertFalse(switch.default)
        val on = Section.changed(Chosen(), SettingValue(switch.key, ModuleValues.encode(true)))
        assertEquals(Chosen(quick = true), on)
        assertEquals(mapOf(switch.key to "true"), Section.valuesOf(on))
        assertEquals(Chosen(), Section.changed(on, SettingValue(switch.key, ModuleValues.encode(false))))
    }

    @Test
    fun `the page can draw what it declares`() = assertNull(ModuleContribution.faultIn(listOf(Section)) { runCatching(it) })

    @Test
    fun `it is said in every language of the launcher`() {
        val said = listOf("en", "ru", "de", "ja").associateWith { language ->
            requireNotNull(javaClass.getResourceAsStream("/i18n/${VideoQuickModule.id}/$language.properties")).bufferedReader().readLines().filter { "=" in it }.map { it.substringBefore("=") }.toSet()
        }
        assertEquals(setOf(setOf(VideoQuickModule.name, Section.label, switch.label, switch.hint)), said.values.toSet())
    }
}
