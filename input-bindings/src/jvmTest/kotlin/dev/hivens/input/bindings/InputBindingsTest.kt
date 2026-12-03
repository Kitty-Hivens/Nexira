// The test makes the levels a host would.
@file:OptIn(HostApi::class)

package dev.hivens.input.bindings

import dev.hivens.services.HostApi
import dev.hivens.widget.api.InputEvent
import dev.hivens.services.LevelServices
import dev.hivens.services.LevelServicesHost
import dev.hivens.widget.api.WidgetCommandRegistry
import dev.hivens.widget.api.WidgetDataRegistry
import dev.hivens.widget.api.WidgetScope
import dev.hivens.widget.api.command
import dev.hivens.widget.model.CommandKey
import dev.hivens.widget.model.ScopeLevel
import kotlinx.coroutines.Dispatchers
import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the input widget makes of the window's input: each binding fires its command, at the level the command lives at. */
class InputBindingsTest {

    private val fired = ArrayList<String>()
    private val toggle = CommandKey<Unit>("test.toggle", ScopeLevel.Composition)
    private val debug = CommandKey<Unit>("test.debug")
    private val back = CommandKey<Unit>("test.back", ScopeLevel.Composition)

    private val composition: WidgetScope = run {
        val commands = WidgetCommandRegistry().apply {
            register(debug, command { fired += "debug" })
            declare(toggle)
            registerFactory(back) { command { fired += "back" } }
        }
        WidgetScope.app(WidgetDataRegistry(), NoServices, Dispatchers.Unconfined, commands).child(ScopeLevel.Composition).also {
            val _ = it.provideCommand(toggle, command { fired += "toggle" })
        }
    }

    private fun bindings(vararg pairs: Pair<String, String>, overModal: Set<String> = emptySet()) =
        pairs.mapNotNull { (input, command) -> Bound.of(InputBinding(input, command, overModal = input in overModal)) }

    private fun key(name: String, down: Boolean, ctrl: Boolean = false, shift: Boolean = false, modal: Boolean = false) =
        InputEvent.Key(name, down, ctrl = ctrl, shift = shift, modal = modal)

    @Test
    fun `a key fires as it is let go, and both its halves are taken`() {
        val bound = bindings("ctrl+e" to "test.toggle")
        assertTrue(fire(key("e", down = true, ctrl = true), bound, composition))
        assertEquals(emptyList(), fired, "not on the press, which a held key repeats")
        assertTrue(fire(key("e", down = false, ctrl = true), bound, composition))
        assertEquals(listOf("toggle"), fired)
    }

    @Test
    fun `the modifiers held are part of the key`() {
        val bound = bindings("ctrl+e" to "test.toggle")
        assertFalse(fire(key("e", down = false), bound, composition))
        assertFalse(fire(key("e", down = false, ctrl = true, shift = true), bound, composition))
        assertEquals(emptyList(), fired)
    }

    @Test
    fun `a command is fired at the level it lives at, an app command and one a factory makes among them`() {
        val bound = bindings("f9" to "test.debug", "mouse.back" to "test.back", "back" to "test.back")
        fire(key("f9", down = false), bound, composition)
        assertTrue(fire(InputEvent.Button("back"), bound, composition))
        assertTrue(fire(InputEvent.Back(), bound, composition))
        assertEquals(listOf("debug", "back", "back"), fired)
    }

    @Test
    fun `under a modal only what is bound over it fires, and the rest is left`() {
        val bound = bindings("f9" to "test.debug", "ctrl+e" to "test.toggle", overModal = setOf("f9"))
        assertFalse(fire(key("e", down = false, ctrl = true, modal = true), bound, composition))
        assertTrue(fire(key("f9", down = false, modal = true), bound, composition))
        assertEquals(listOf("debug"), fired)
    }

    @Test
    fun `input whose command nothing answers is left to whoever else takes it`() {
        assertFalse(fire(key("z", down = true, ctrl = true), bindings("ctrl+z" to "test.undo"), composition))
    }

    @Test
    fun `a binding that names nothing is not read`() {
        assertNull(Bound.of(InputBinding("", "test.toggle")))
        assertNull(Bound.of(InputBinding("ctrl+e", "")))
        assertNull(Bound.of(InputBinding("hyper+e", "test.toggle")))
        assertNull(Bound.of(InputBinding("mouse.", "test.toggle")))
    }
}

private object NoServices : LevelServicesHost {
    override val services: LevelServices = object : LevelServices {
        override fun <T : Any> find(type: KClass<T>): T? = null
        override fun <T : Any> get(type: KClass<T>): T = throw NoSuchElementException("no ${type.qualifiedName} here")
    }

    override fun child(level: ScopeLevel): LevelServicesHost = this

    override fun close() = Unit
}
