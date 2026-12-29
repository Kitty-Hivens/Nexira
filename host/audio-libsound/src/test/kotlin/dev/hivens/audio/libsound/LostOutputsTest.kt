package dev.hivens.audio.libsound

import dev.hivens.libsound.AudioDevice
import dev.hivens.libsound.DeviceId
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Future
import kotlin.test.Test
import kotlin.test.assertEquals

/** When an output that goes away was sounding, in the arrangements a desktop has. */
class LostOutputsTest {
    private var devices = emptyList<AudioDevice>()
    private var losses = 0
    private val waiting = ArrayDeque<Work>()
    private val outputs = LostOutputs({ devices }, ::later) { losses++ }

    private class Work(val run: () -> Unit) : CompletableFuture<Unit>()

    private fun later(delayMs: Long, work: () -> Unit): Future<*> = Work(work).also { waiting += it }

    /** What was put off, run as its time comes. */
    private fun settle() {
        while (waiting.isNotEmpty()) waiting.removeFirst().let { if (!it.isCancelled) it.run() }
    }

    private fun shows(vararg now: AudioDevice) {
        devices = now.toList()
        outputs.look()
        settle()
    }

    private fun device(name: String, default: Boolean = false, awake: Boolean = false, volume: Float? = 1f) =
        AudioDevice(DeviceId(name), name, isDefault = default, volume = volume, isSuspended = !awake)

    @Test
    fun `headphones that were the default output are a loss`() {
        shows(device("headphones", default = true, awake = true), device("speakers"))
        shows(device("speakers", default = true, awake = true))
        assertEquals(1, losses)
    }

    @Test
    fun `headphones behind an effects processor are a loss, though the default output stays`() {
        shows(device("effects", default = true, awake = true), device("headphones", awake = true))
        shows(device("effects", default = true, awake = true))
        assertEquals(1, losses)
    }

    @Test
    fun `an output that wakes with no word from the server is seen awake after a while`() {
        devices = listOf(device("effects", default = true), device("headphones"))
        outputs.look()
        devices = listOf(device("effects", default = true, awake = true), device("headphones", awake = true))
        settle()
        shows(device("effects", default = true, awake = true))
        assertEquals(1, losses)
    }

    @Test
    fun `a monitor that slept is no loss`() {
        shows(device("headphones", default = true, awake = true), device("monitor"))
        shows(device("headphones", default = true, awake = true))
        assertEquals(0, losses)
    }

    @Test
    fun `another output chosen is no loss`() {
        shows(device("headphones", default = true, awake = true), device("speakers"))
        shows(device("headphones"), device("speakers", default = true, awake = true))
        assertEquals(0, losses)
    }

    @Test
    fun `headphones that change their profile and come back are no loss`() {
        shows(device("headphones", default = true, awake = true), device("speakers"))
        devices = listOf(device("speakers", default = true))
        outputs.look()
        devices = listOf(device("speakers"), device("headphones", default = true, awake = true))
        settle()
        assertEquals(0, losses)
    }

    @Test
    fun `a server that does not answer is no loss, and what it had is remembered`() {
        shows(device("headphones", default = true, awake = true), device("speakers"))
        shows()
        assertEquals(0, losses)
        shows(device("speakers", default = true, awake = true))
        assertEquals(1, losses)
    }

    @Test
    fun `where a device says nothing of itself only the default one counts`() {
        shows(device("headphones", default = true, awake = true, volume = null), device("monitor", awake = true, volume = null))
        shows(device("headphones", default = true, awake = true, volume = null))
        assertEquals(0, losses)
        shows(device("speakers", default = true, awake = true, volume = null))
        assertEquals(1, losses)
    }
}
