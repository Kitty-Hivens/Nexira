package dev.hivens.project.page

import dev.hivens.catalogue.api.GameVersionGroup
import dev.hivens.catalogue.api.GameVersionTag
import dev.hivens.catalogue.api.gameVersionChips
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the project page decides from what it has loaded. */
class ProjectPageStateTest {

    /**
     * Without the catalogue's version list nothing can be folded, and the rail's
     * block came back empty, which read as a project that runs on nothing.
     */
    @Test
    fun `game versions read one chip each when the catalogue's list is not to hand`() {
        assertEquals(
            listOf(GameVersionGroup("1.21.1", listOf("1.21.1")), GameVersionGroup("1.20.1", listOf("1.20.1"))),
            gameVersionChips(listOf("1.21.1", "1.20.1"), emptyList()),
        )
        val tags = listOf("1.21.1", "1.21", "1.20.1").map { GameVersionTag(it, versionType = GameVersionTag.RELEASE) }
        assertEquals(listOf("1.21.x", "1.20.1"), gameVersionChips(listOf("1.21.1", "1.21", "1.20.1"), tags).map { it.label })
    }

    /** Before the page has loaded, every project has no shots: the tab restored on the way back survives that. */
    @Test
    fun `a Gallery tab waits for the page before it gives way`() {
        assertEquals(ModPageTab.Gallery, tabOnceLoaded(ModPageTab.Gallery, loading = true, noGallery = true))
        assertEquals(ModPageTab.Description, tabOnceLoaded(ModPageTab.Gallery, loading = false, noGallery = true))
        assertEquals(ModPageTab.Gallery, tabOnceLoaded(ModPageTab.Gallery, loading = false, noGallery = false))
        assertEquals(ModPageTab.Versions, tabOnceLoaded(ModPageTab.Versions, loading = false, noGallery = true))
    }
}
