package dev.hivens.scope

import dev.hivens.scope.CommandKey
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CommandRegistryTest {

    private val clearKey = CommandKey<Unit>("clear")
    private val volumeKey = CommandKey<Int>("volume")

    @Test
    fun `register then dispatch runs the command`() {
        val reg = CommandRegistry()
        var ran = false
        reg.register(clearKey, command { ran = true })
        reg.dispatch(clearKey)
        assertTrue(ran)
    }

    @Test
    fun `dispatch passes the payload through`() {
        val reg = CommandRegistry()
        var seen = -1
        reg.register(volumeKey, command { level -> seen = level })
        reg.dispatch(volumeKey, 42)
        assertEquals(42, seen)
    }

    // A host may leave an app command out, a phone the launcher update check.
    @Test
    fun `dispatch of an unregistered key does nothing`() {
        val reg = CommandRegistry()
        reg.dispatch(clearKey)
        reg.dispatch(volumeKey, 1)
    }

    @Test
    fun `register rejects a duplicate id`() {
        val reg = CommandRegistry()
        reg.register(clearKey, command { })
        val ex = assertFailsWith<IllegalArgumentException> {
            reg.register(CommandKey<Unit>("clear"), command { })
        }
        assertTrue("clear" in (ex.message ?: ""))
    }

    @Test
    fun `find returns the command or null`() {
        val reg = CommandRegistry()
        val cmd = command<Unit> { }
        reg.register(clearKey, cmd)
        assertSame(cmd, reg.find(clearKey))
        assertNull(reg.find(volumeKey))
    }

    @Test
    fun `keys lists the registered ids`() {
        val reg = CommandRegistry()
        reg.register(clearKey, command { })
        reg.register(volumeKey, command { })
        assertEquals(setOf("clear", "volume"), reg.keys())
    }

    @Test
    fun `suspendCommand runs the suspend block fire-and-forget on the scope`() = runTest {
        val reg = CommandRegistry()
        var ran = false
        reg.register(clearKey, suspendCommand(this) { ran = true })
        reg.dispatch(clearKey)
        // The block is launched fire-and-forget; let the test scheduler drain it.
        advanceUntilIdle()
        assertTrue(ran)
    }
}
