package dev.hivens.library.page

import dev.hivens.packs.api.PackSource
import dev.hivens.packs.api.PackView
import kotlin.test.Test
import kotlin.test.assertEquals

class PackListingTest {

    private fun pack(name: String, origin: String = "Mirror", loader: String? = "fabric", game: String = "1.21.1", played: Long = 0, hours: Long = 0, added: Long = 0) = PackView(
        id = name, name = name, source = PackSource(origin, name), loader = loader, gameVersion = game, folder = name,
        createdAtEpochSecond = added, lastPlayedEpochSecond = played, playtimeSeconds = hours * 3600,
    )

    private val packs = listOf(
        pack("industrial", loader = "Forge", game = "1.12.2", played = 10, hours = 90, added = 1),
        pack("Create", played = 30, hours = 50, added = 2),
        pack("Own", origin = "Local", loader = null, game = "1.20.1", added = 9),
        pack("Optimized", origin = "Modrinth", played = 20, hours = 1, added = 3),
    )

    private fun names(listing: PackListing) = packs.listed(listing).map { it.name }

    @Test
    fun `the ones played last come first, and those never played by when they were added`() {
        assertEquals(listOf("Create", "Optimized", "industrial", "Own"), names(PackListing()))
    }

    @Test
    fun `each order is its own`() {
        assertEquals(listOf("Create", "industrial", "Optimized", "Own"), names(PackListing(order = PackOrder.Name)))
        assertEquals(listOf("industrial", "Create", "Optimized", "Own"), names(PackListing(order = PackOrder.Playtime)))
        assertEquals(listOf("Own", "Optimized", "Create", "industrial"), names(PackListing(order = PackOrder.Added)))
    }

    @Test
    fun `a query finds a name anywhere in it and a Minecraft version from its head`() {
        assertEquals(listOf("Optimized"), names(PackListing(query = " OPTI ")))
        assertEquals(listOf("industrial"), names(PackListing(query = "1.12")))
        assertEquals(emptyList(), names(PackListing(query = "12.2")))
    }

    @Test
    fun `a source and a loader narrow together, and a pack with no loader is vanilla`() {
        assertEquals(listOf("industrial"), names(PackListing(origin = "Mirror", loader = "forge")))
        assertEquals(listOf("Own"), names(PackListing(loader = VANILLA)))
        assertEquals(emptyList(), names(PackListing(origin = "Local", loader = "forge")))
    }
}
