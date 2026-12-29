package dev.hivens.decor

import dev.hivens.services.SettingsChange
import dev.hivens.services.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals

/** What an earlier build kept of the effects is there after the update, and never comes over what was set since. */
class CarryOverTest {

    @TempDir
    lateinit var dir: Path

    private class Store(initial: DecorSettings) : SettingsStore<DecorSettings> {
        override val value = MutableStateFlow(initial)
        override val readOnly: Boolean = false
        override fun update(change: SettingsChange<DecorSettings>) {
            value.value = change.apply(value.value)
        }
    }

    private fun carried(text: String?, initial: DecorSettings = DecorSettings()): DecorSettings {
        val file = dir.resolve(CARRIED_FILE)
        if (text != null) file.writeText(text)
        return Store(initial).also { carryOver(it, file) }.value.value
    }

    private val old = """{"disabled":{"off":""},"known":{"looks":["looks.a"]},"settings":{"looks/crt":{"enabled":"true","strength":"0.8"}}}"""

    @Test
    fun `the switch and the values of an effect are carried over`() {
        val settings = carried(old)
        assertEquals(true, settings.isOn("looks/crt"))
        assertEquals("0.8", settings.of("looks/crt")["strength"])
    }

    @Test
    fun `what was set since stays`() {
        val set = DecorSettings().with("looks/crt", "enabled", "false")
        assertEquals(set, carried(old, set))
    }

    @Test
    fun `an earlier file that is absent, holds nothing or cannot be read changes nothing`() {
        assertEquals(DecorSettings(), carried(null))
        assertEquals(DecorSettings(), carried("""{"known":{}}"""))
        assertEquals(DecorSettings(), carried("not json"))
    }
}
