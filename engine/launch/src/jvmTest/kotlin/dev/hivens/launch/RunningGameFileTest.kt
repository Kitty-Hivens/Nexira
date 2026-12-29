package dev.hivens.launch

import java.io.OutputStream
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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

    @Test
    fun `an application that starts no game sees the one another left running, until it is over`(): Unit = runBlocking {
        val over = CompletableDeferred<Int>()
        val handle = object : LaunchHandle {
            override suspend fun awaitExit(): Int = over.await()
            override fun terminate() = Unit
            override val stdin: OutputStream = OutputStream.nullOutputStream()
        }
        val process = GameProcess(pid = 7, startedAtMillis = 1_000)
        val scope = CoroutineScope(Job())
        try {
            assertEquals(LaunchState.Idle, LeftGame(dir, scope) { handle }.states.value, "nothing is on record")
            RunningGameFile(dir).write(RunningGame("pack", process))
            assertEquals(LaunchState.Idle, LeftGame(dir, scope) { null }.states.value, "the process is gone")

            val left = LeftGame(dir, scope) { handle.takeIf { _ -> it == process } }
            assertIs<LaunchState.GameRunning>(left.states.value)
            val _ = over.complete(0)
            val _ = withTimeout(5.seconds) { left.states.first { it == LaunchState.Idle } }
        } finally {
            scope.cancel()
        }
    }
}
