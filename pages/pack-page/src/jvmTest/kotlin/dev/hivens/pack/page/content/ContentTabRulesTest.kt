package dev.hivens.pack.page.content

import dev.hivens.catalogue.api.ProjectKind
import dev.hivens.pack.mods.api.FileOwner
import dev.hivens.pack.mods.api.FileRef
import dev.hivens.pack.mods.api.FileUpdate
import dev.hivens.pack.mods.api.PackFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A file with nothing to say, for a test to change. */
internal fun file(name: String, kind: ProjectKind = ProjectKind.Mod, title: String = name.substringBeforeLast('.')) = PackFile(
    ref = FileRef(kind, name), title = title, version = null, about = null, on = true, owner = FileOwner.Person, optional = false,
    canSwitch = kind == ProjectKind.Mod, canDelete = true, picture = null, page = null, update = null, warning = null,
)

/** How the mods tab narrows what it is told, and what it asks before a batch. */
class ContentTabRulesTest {
    private val files = listOf(
        file("sodium.jar"),
        file("iris.jar"),
        file("faithful.zip", ProjectKind.ResourcePack),
        file("complementary.zip", ProjectKind.ShaderPack),
    )

    private fun shown(query: String = "", filter: ContentFilter = ContentFilter.All, filters: ContentFilters = ContentFilters(), of: List<PackFile> = files) =
        filterContent(of, query, filter, filters).map { it.ref.name }

    @Test
    fun `the filter chips narrow by kind`() {
        assertEquals(4, shown().size)
        assertEquals(2, shown(filter = ContentFilter.Mods).size)
        assertEquals(listOf("faithful.zip"), shown(filter = ContentFilter.ResourcePacks))
        assertEquals(listOf("complementary.zip"), shown(filter = ContentFilter.ShaderPacks))
    }

    /** A pack put in from the catalogue was listed by its file name, and could not be found by its own. */
    @Test
    fun `search matches the shown name and the file name, either case`() {
        assertEquals(listOf("sodium.jar"), shown("SODIUM"))
        assertEquals(listOf("sodium.jar", "iris.jar"), shown(".jar"))
        assertEquals(emptyList(), shown("nothing-like-this"))
        assertEquals(listOf("Better-Leaves-9.6.zip"), shown("motschen", of = files + file("Better-Leaves-9.6.zip", ProjectKind.ResourcePack, "Motschen's Better Leaves")))
        assertEquals(emptyList(), shown("sodium", ContentFilter.ShaderPacks))
    }

    @Test
    fun `the axes narrow by what the pack leaves to the player, by the switch and by whose the file is, and compose`() {
        val packs = listOf(
            files[0].copy(optional = true, owner = FileOwner.Pack, canDelete = false),
            files[1].copy(optional = true, owner = FileOwner.Pack, canDelete = false, on = false),
            files[2],
        )
        assertEquals(listOf("sodium.jar", "iris.jar"), shown(filters = ContentFilters(optionalOnly = true), of = packs))
        assertEquals(listOf("iris.jar"), shown(filters = ContentFilters(status = ContentStatus.Disabled), of = packs))
        assertEquals(listOf("faithful.zip"), shown(filters = ContentFilters(owner = ContentOwner.User), of = packs))

        val all = ContentFilters(optionalOnly = true, status = ContentStatus.Enabled, owner = ContentOwner.Pack)
        assertEquals(3, all.activeCount)
        assertEquals(0, ContentFilters().activeCount)
        assertTrue(ContentFilters().isEmpty)
        assertEquals(listOf("sodium.jar"), shown(filter = ContentFilter.Mods, filters = all, of = packs))
    }

    @Test
    fun `the same file name in two folders is two rows, and what the pack holds blocks an action`() {
        assertEquals(2, listOf(file("pack.jar"), file("pack.jar", ProjectKind.ResourcePack)).map { it.selectionKey() }.toSet().size)
        assertTrue(files[0].copy(canSwitch = false, canDelete = false).locked)
        assertTrue(!files[0].copy(canDelete = false).locked, "an optional mod of the pack may be turned either way")
        assertTrue(!files[2].locked)
    }

    @Test
    fun `the question before an update names each project with the version it leaves and the one it gets`() {
        val of = listOf(file("sodium.jar").copy(update = FileUpdate(null, "0.6.13")), file("iris.jar"), file("Defrosted.jar").copy(update = FileUpdate("v1.4.1", "v1.5")))
        assertEquals("Defrosted: v1.4.1 \u2192 v1.5\nsodium: 0.6.13", updateLines(of))
    }
}
