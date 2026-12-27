package dev.hivens.packs.api

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InstanceRuntimeTest {

    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    @Test
    fun `it answers the launch questions off its defaults`() {
        val runtime = InstanceRuntime()
        assertEquals(InstanceRuntime.WINDOW_WIDTH, runtime.windowWidth)
        assertEquals(InstanceRuntime.WINDOW_HEIGHT, runtime.windowHeight)
        assertFalse(runtime.fixedMemory)
    }

    /**
     * The record is on disk, so its fields stay at the top level of what is encoded.
     * Nesting them under a composed value would push them a level down and an instance
     * written before that would come back having forgotten its heap.
     */
    @Test
    fun `the launch fields stay at the top level of the encoded record`() {
        val runtime = json.encodeToString(InstanceRuntime.serializer(), InstanceRuntime(memoryMb = 8192)).let {
            json.parseToJsonElement(it).jsonObject
        }
        assertEquals("8192", runtime.getValue("memoryMb").jsonPrimitive.content)
        assertTrue("windowWidth" in runtime.keys)
        assertTrue("fullScreen" in runtime.keys)
    }

    /**
     * A fresh record pins no heap. The launch path sizes an unpinned instance from the
     * machine and then from what the adaptive sizer measured, so a number here would be
     * one nothing reads.
     */
    @Test
    fun `it is not born pinning a heap`() {
        assertEquals(InstanceRuntime.NO_PINNED_MEMORY, InstanceRuntime().memoryMb)
        assertFalse(InstanceRuntime().fixedMemory)
    }

    @Test
    fun `it goes to no server until one is chosen, a record from before the choice included`() {
        assertNull(json.decodeFromString(InstanceRuntime.serializer(), """{"memoryMb":0}""").server)
        val chosen = InstanceRuntime(server = "play.example.org:25570")
        assertEquals(chosen, json.decodeFromString(InstanceRuntime.serializer(), json.encodeToString(InstanceRuntime.serializer(), chosen)))
    }
}
