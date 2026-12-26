package dev.hivens.launch

import io.mockk.mockk
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** A game found again by the process it runs as, against a real process. Unix only, for the sleep it stands on. */
class FindGameTest {

    private val unix = !System.getProperty("os.name").lowercase().contains("win")
    private val host = ProcessGameHost(javaManager = mockk(), logHandler = mockk())

    @Test
    fun `a game is found while it runs, by its process and when that started, and can be stopped`(): Unit = runBlocking {
        if (!unix) return@runBlocking
        val process = ProcessBuilder("sleep", "60").start()
        try {
            val known = assertNotNull(ProcessLaunchHandle(process).process)
            assertEquals(process.pid(), known.pid)
            assertNull(host.find(known.copy(startedAtMillis = known.startedAtMillis - 60_000)), "another process that got the id")

            val found = assertNotNull(host.find(known))
            found.terminate()
            assertTrue(process.waitFor(10, TimeUnit.SECONDS), "a stop reaches it")
            assertEquals(0, found.awaitExit())
            assertNull(host.find(known), "it is over")
        } finally {
            val _ = process.destroyForcibly()
        }
    }
}
