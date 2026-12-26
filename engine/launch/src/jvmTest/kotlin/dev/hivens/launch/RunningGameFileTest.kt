package dev.hivens.launch

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.jupiter.api.io.TempDir

class RunningGameFileTest {

    @TempDir
    lateinit var dir: Path

    /** A game that takes its time to go ended after the next one had started, and took the record of that one with it. */
    @Test
    fun `a game that is over takes its own record and not the one of a game started since`() {
        val file = RunningGameFile(dir)
        val slow = GameProcess(pid = 7, startedAtMillis = 1_000)
        val next = RunningGame("next", GameProcess(pid = 8, startedAtMillis = 9_000))
        file.write(RunningGame("slow", slow))
        file.write(next)

        file.clear(slow)
        assertEquals(next, file.read())
        file.clear(next.process)
        assertNull(file.read())
    }
}
