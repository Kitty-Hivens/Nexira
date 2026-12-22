package dev.hivens.worlds.nx

import dev.hivens.worlds.api.GameMode
import dev.hivens.worlds.api.Server
import dev.hivens.worlds.api.World
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What stands under the name of a world and of a server. */
class PackWorldsLinesTest {

    private val world = World("New World", "New World", lastPlayedEpochMillis = 1_786_586_971_000L, mode = GameMode.Survival, gameVersion = "1.21.1")

    private fun lines(world: World, tag: String) = worldLines(world, words(tag), ZoneOffset.UTC)

    @Test
    fun `the date is in the interface's language`() {
        val russian = lines(world, "ru").first()
        assertTrue("авг" in russian, russian)
        assertTrue("Aug" in lines(world, "en").first())
        assertFalse("Aug" in lines(world, "ja").first())
    }

    @Test
    fun `the folder is named only where it is not the name again`() {
        assertFalse("New World" in lines(world, "en").first())
        assertTrue(lines(world.copy(name = "Base"), "en").first().endsWith("  ·  New World"))
    }

    @Test
    fun `what is not known leaves no empty line`() {
        assertEquals(emptyList(), lines(World("a", "a"), "en"))
        assertEquals(listOf("1.21.1"), lines(World("a", "a", gameVersion = "1.21.1"), "en"))
    }

    @Test
    fun `a server says its address once, and that it was joined by it`() {
        val s = words("en")
        assertEquals(listOf("play.example.org"), serverLines(Server("Mine", "play.example.org"), s))
        assertEquals(listOf(s.text("worldsServerDirect")), serverLines(Server("10.0.0.1", "10.0.0.1", direct = true), s))
    }
}
