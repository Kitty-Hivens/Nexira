package dev.hivens.sessions.strip

import dev.hivens.widget.api.widgets
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the module brings: the strip, named in its own words, and how it writes how long a game has been up. */
class SessionsStripModuleTest {

    @Test
    fun `the module brings the strip, named in its own words`() {
        val widget = SessionsStripModule.widgets.all().values.single()
        assertEquals("appshell.topbar.sessions", widget.kind.value)
        assertTrue(widget.displayName in SessionsStripModule.strings.tables.getValue("en"))
    }

    @Test
    fun `an uptime is seconds, then minutes and seconds, then hours`() {
        assertEquals("42s", formatUptime(Duration.ofSeconds(42)))
        assertEquals("2:05", formatUptime(Duration.ofSeconds(125)))
        assertEquals("1:02:05", formatUptime(Duration.ofSeconds(3_725)))
    }
}
