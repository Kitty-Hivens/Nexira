package dev.hivens.settings.page

import dev.hivens.launch.api.JavaRuntime
import dev.hivens.launch.api.JavaRuntimes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import java.io.IOException
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Javas kept for games, as their rows show them. */
class JavaShelfTest {

    private class Kept : JavaRuntimes {
        val on = sortedMapOf(8 to "1.8.0_472")
        var asked = 0
        var going: CompletableDeferred<Unit>? = null
        var unreadable = false
        override val majors = listOf(8, 17)
        override suspend fun installed(): List<JavaRuntime> {
            if (unreadable) throw IOException("no such disk")
            return on.map { (major, version) -> JavaRuntime(major, version, Path.of("java-$major"), 1) }
        }
        override suspend fun install(major: Int, onPercent: (Int) -> Unit) {
            asked++
            onPercent(50)
            going?.await()
            on[major] = "$major.0.1"
        }
        override suspend fun remove(major: Int) {
            if (major == 8) throw IOException("a game runs on it")
            on.remove(major)
        }
    }

    private val kept = Kept()
    private val shelf = JavaShelf(kept, CoroutineScope(Dispatchers.Unconfined))
    private fun row(major: Int) = shelf.rows.value.single { it.major == major }

    @Test
    fun `every major has a row, which says nothing until the disk was looked at`() {
        assertEquals(listOf(JavaRow(8), JavaRow(17)), shelf.rows.value)
        shelf.look()
        assertEquals("1.8.0_472", row(8).here?.version)
        assertNull(row(17).here)
        assertTrue(row(17).looked)
    }

    @Test
    fun `one on its way says how far it is, and a second press asks for nothing`() {
        val arrival = CompletableDeferred<Unit>().also { kept.going = it }
        shelf.look()
        shelf.bring(17)
        shelf.bring(17)
        shelf.remove(17)
        assertEquals(50, row(17).percent)
        assertFalse(row(8).busy, "the others are not held up")
        assertEquals(1, kept.asked)

        arrival.complete(Unit)
        assertNull(row(17).percent)
        assertEquals("17.0.1", row(17).here?.version)
    }

    @Test
    fun `one that would not go is still there and says so, until the next press`() {
        shelf.look()
        shelf.remove(8)
        assertTrue(row(8).failed)
        assertFalse(row(8).busy)
        assertNotNull(row(8).here)
        shelf.bring(8)
        assertFalse(row(8).failed)
    }

    @Test
    fun `one that is taken away leaves its row`() {
        shelf.bring(17)
        shelf.remove(17)
        assertNull(row(17).here)
        assertEquals(listOf(8, 17), shelf.rows.value.map { it.major })
    }

    @Test
    fun `a disk that cannot be read leaves the rows as they were`() {
        shelf.look()
        kept.unreadable = true
        shelf.look()
        assertEquals("1.8.0_472", row(8).here?.version)
    }
}
