package dev.hivens.source.modrinth

import dev.hivens.core.api.dto.modrinth.ModrinthVersion
import kotlin.test.Test
import kotlin.test.assertEquals

class ModrinthArchiveBuildTest {
    private fun loadersOf(vararg listed: String) =
        ModrinthVersion(id = "v", projectId = "p", loaders = listed.toList(), files = emptyList()).toArchiveBuild().loaders

    @Test
    fun `a pack listed under the game or the format runs no loader`() {
        assertEquals(emptyList(), loadersOf("minecraft"))
        assertEquals(emptyList(), loadersOf("mrpack"))
        assertEquals(listOf("quilt", "fabric"), loadersOf("mrpack", "quilt", "fabric"))
    }
}
