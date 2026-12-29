package dev.hivens.browse.page

import dev.hivens.catalogue.api.CatalogueTags
import dev.hivens.catalogue.api.CategoryTag
import dev.hivens.catalogue.api.LoaderTag
import dev.hivens.pack.ui.kit.LoaderNames
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Which loaders the rail offers each type. */
class LoaderChoicesTest {

    private val names = LoaderNames(linkedMapOf("forge" to "Forge", "neoforge" to "NeoForge", "unheard" to "Unheard", "fabric" to "Fabric"))

    private val tags = CatalogueTags(
        gameVersions = emptyList(),
        categories = listOf(CategoryTag("16x", projectType = "resourcepack", header = "resolutions")),
        loaders = listOf(
            LoaderTag("minecraft", listOf("resourcepack")),
            LoaderTag("fabric", listOf("mod", "modpack")),
            LoaderTag("unheard", listOf("mod")),
            LoaderTag("iris", listOf("shader")),
            LoaderTag("paper", listOf("plugin", "mod")),
        ),
    )

    private fun loaders(type: String) =
        choicesFor(FilterGroup.Loader, type, tags, browseWords("en"), kitWords("en"), names).map { it.filter.value }

    @Test
    fun `a resource pack is offered no loader, which would undo a chosen resolution`() {
        assertTrue(loaders("resourcepack").isEmpty())
    }

    @Test
    fun `mods and shaders keep the loaders they are published for`() {
        assertEquals(setOf("fabric", "unheard"), loaders("mod").toSet(), "a server platform is not what a mod search means")
        assertEquals(listOf("iris"), loaders("shader"))
    }

    /** The catalogue lists Fabric first here, and the three offered first are the first of the loaders brought in. */
    @Test
    fun `the loaders offered first are the first brought in, by the names they write themselves`() {
        val choices = choicesFor(FilterGroup.Loader, "mod", tags, browseWords("en"), kitWords("en"), names)
        assertEquals(listOf("Unheard" to false, "Fabric" to true), choices.map { it.label to it.secondary })
    }
}
