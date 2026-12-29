package dev.hivens.mottie

import dev.hivens.launch.api.JavaRuntime
import dev.hivens.launch.api.JavaRuntimes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KeptTest {
    private val file: Path = Files.createTempDirectory("mottie-kept").resolve("mottie.json")

    @Test
    fun `what was set is there at the next start, and what a newer one wrote stays`() {
        Files.writeString(file, """{"fromTomorrow":[1,2],"light":false}""")
        Kept(file).apply { light(true); hides(false); scale(400); opensOn("browse"); opensOn(null); leftOn("wardrobe") }
        val next = Kept(file)
        assertTrue(next.light)
        assertFalse(next.hides)
        assertEquals(150, next.scale)
        assertEquals(null, next.opensOn)
        assertEquals("wardrobe", next.leftOn)
        assertTrue("fromTomorrow" in Files.readString(file))
    }

    @Test
    fun `a file that cannot be read is a first start`() {
        Files.writeString(file, "{ broken")
        assertFalse(Kept(file).light)
        assertTrue(Kept(file).hides)
    }

    private class Shelf : JavaRuntimes {
        val on = sortedMapOf(8 to "1.8.0_472")
        override val majors = listOf(8, 17)
        override suspend fun installed() = on.map { (major, version) -> JavaRuntime(major, version, Path.of("$major"), 1) }
        override suspend fun install(major: Int, onPercent: (Int) -> Unit) { onPercent(50); on[major] = "$major.0.1" }
        override suspend fun remove(major: Int) { if (major == 8) throw IOException("a game runs on it") else on.remove(major) }
    }

    @Test
    fun `a Java is brought and taken away, and one that would not go says so`() {
        val javas = Javas(Shelf(), CoroutineScope(Dispatchers.Unconfined))
        javas.bring(17)
        assertEquals(setOf(8, 17), javas.here?.keys)
        assertFalse(javas.isBusy(17))
        javas.remove(17)
        javas.remove(8)
        assertEquals(setOf(8), javas.here?.keys)
        assertEquals(setOf(8), javas.failed.keys.toSet())
    }

    @Test
    fun `the home folder is short and room is in the larger unit`() {
        val home = Path.of("/home/steve")
        assertEquals("~/.local/share/nexira", atHome(home.resolve(".local/share/nexira"), home))
        val games = Path.of("/mnt/games")
        assertEquals(games.toString(), atHome(games, home))
        assertEquals(listOf("384 МБ", "1,5 ГБ"), listOf(384L, 1536L).map { room(it * 1024 * 1024) })
    }
}
