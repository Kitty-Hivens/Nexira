package dev.hivens.pack.ui.kit

import dev.hivens.catalogue.api.CatalogueCard
import dev.hivens.packs.api.PackSource
import dev.hivens.packs.api.PackView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class CoverSeedTest {
    private val card = CatalogueCard(origin = "Mirror", id = "create", title = "Create", tagline = "")
    private val installed = PackView(id = "0f3a", name = "Create", source = PackSource("Mirror", "create", "1.0"), folder = "create", createdAtEpochSecond = 0)

    @Test
    fun `a pack keeps the colours of its catalogue card once it is installed`() {
        assertEquals(coverSeed(card.origin, card.id), coverSeed(installed))
    }

    @Test
    fun `another build is no other pack`() {
        assertEquals(coverSeed(installed), coverSeed(installed.copy(source = installed.source.copy(version = "2.0"))))
    }

    @Test
    fun `a pack detached from its source keeps the colours of the source`() {
        val detached = installed.copy(source = PackSource("Local", "77aa"), forkedFrom = installed.source)
        assertEquals(coverSeed(installed), coverSeed(detached))
    }

    @Test
    fun `the packs of two sources under one id are two packs`() {
        assertNotEquals(coverSeed("Mirror", "create"), coverSeed("Modrinth", "create"))
    }
}
