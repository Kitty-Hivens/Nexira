package dev.hivens.tray

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A tray is one to be put away in only while something on the desktop shows its icon. */
class TrayHostTest {

    private val monitor = FakeMonitor()

    private fun await(expected: Boolean, host: TrayHost) {
        val until = System.nanoTime() + 5_000_000_000L
        while (host.present != expected && System.nanoTime() < until) Thread.sleep(5)
        assertEquals(expected, host.present)
    }

    @Test
    fun `a session with nothing to show icons is known once the first answer is in`() {
        monitor.say("Monitoring signals from all objects owned by org.kde.StatusNotifierWatcher")
        monitor.say(GONE)
        val host = TrayHost { monitor }
        host.follow(waitMs = 5_000)
        assertFalse(host.present)
    }

    @Test
    fun `a panel that starts later and one that goes are followed`() {
        monitor.say(GONE)
        val host = TrayHost { monitor }
        host.follow(waitMs = 5_000)
        monitor.say("The name org.kde.StatusNotifierWatcher is owned by :1.52")
        await(true, host)
        monitor.say(GONE)
        await(false, host)
    }

    @Test
    fun `a session that cannot be asked leaves the icon as it was`() {
        val host = TrayHost { throw IOException("no gdbus") }
        host.follow(waitMs = 5_000)
        assertTrue(host.present)
        assertTrue(TrayHost(null).apply { follow() }.present)
    }

    @Test
    fun `a monitor that ends leaves no answer standing`() {
        monitor.say(GONE)
        val host = TrayHost { monitor }
        host.follow(waitMs = 5_000)
        assertFalse(host.present)
        monitor.end()
        await(true, host)
    }

    @Test
    fun `closing it ends the monitor`() {
        monitor.say(GONE)
        val host = TrayHost { monitor }
        host.follow(waitMs = 5_000)
        host.close()
        assertTrue(monitor.ended)
    }

    @Test
    fun `only the owner of the name is read out of what the monitor says`() {
        assertNull(TrayHost.ownedIn("/StatusNotifierWatcher: org.kde.StatusNotifierWatcher.StatusNotifierItemRegistered (':1.9',)"))
        assertNull(TrayHost.ownedIn("The name org.example.Other does not have an owner"))
    }

    private class FakeMonitor : Process() {
        private val input = PipedInputStream(4096)
        private val output = PipedOutputStream(input)
        var ended = false
            private set

        fun say(line: String) {
            output.write("$line\n".toByteArray())
            output.flush()
        }

        fun end() = output.close()

        override fun getOutputStream(): OutputStream = OutputStream.nullOutputStream()
        override fun getInputStream(): InputStream = input
        override fun getErrorStream(): InputStream = InputStream.nullInputStream()
        override fun waitFor(): Int = 0
        override fun exitValue(): Int = 0
        override fun destroy() {
            ended = true
            end()
        }
    }

    private companion object {
        const val GONE = "The name org.kde.StatusNotifierWatcher does not have an owner"
    }
}
