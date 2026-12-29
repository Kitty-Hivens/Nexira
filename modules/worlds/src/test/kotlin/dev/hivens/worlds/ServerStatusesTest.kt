package dev.hivens.worlds

import dev.hivens.worlds.api.ServerStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class ServerStatusesTest {

    private val asked = ArrayList<String>()
    private var players: Int? = 3
    private fun online(count: Int) = ServerStatus.Online(count, 20, emptyList(), 10)

    private fun TestScope.statuses() = ServerStatuses(backgroundScope, StandardTestDispatcher(testScheduler), testScheduler.timeSource) {
        asked += it
        online(players ?: throw IOException("down"))
    }

    @Test
    fun `a server is asked only when somebody asks, and stands as asked until it answers`() = runTest {
        val statuses = statuses()
        runCurrent()
        assertEquals(emptyMap(), statuses.all.value)
        statuses.ask(listOf("a", "a", ""))
        assertEquals(mapOf<String, ServerStatus>("a" to ServerStatus.Asking), statuses.all.value)
        runCurrent()
        assertEquals(mapOf<String, ServerStatus>("a" to online(3)), statuses.all.value)
        assertEquals(listOf("a"), asked)
    }

    @Test
    fun `one that waits its turn is not asked twice, and not at all once nobody wants it`() = runTest {
        val statuses = statuses()
        statuses.ask(listOf("a", "b"))
        statuses.ask(listOf("b"))
        runCurrent()
        assertEquals(listOf("b"), asked)
        assertEquals(mapOf<String, ServerStatus>("b" to online(3)), statuses.all.value)
        statuses.ask(listOf("c"))
        statuses.ask(emptyList())
        runCurrent()
        assertEquals(listOf("b"), asked)
    }

    @Test
    fun `asked again at once it is left alone, and later its answer stays until the next`() = runTest {
        val statuses = statuses()
        statuses.ask(listOf("a"))
        runCurrent()
        statuses.ask(listOf("a"))
        runCurrent()
        assertEquals(1, asked.size)

        advanceTimeBy(ServerStatuses.FRESH)
        players = null
        statuses.ask(listOf("a"))
        assertEquals(online(3), statuses.all.value["a"])
        runCurrent()
        assertEquals(ServerStatus.Silent, statuses.all.value["a"])
    }
}
