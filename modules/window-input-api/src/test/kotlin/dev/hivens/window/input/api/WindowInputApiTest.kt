package dev.hivens.window.input.api

import dev.hivens.module.ApiVersion
import dev.hivens.services.HostApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(HostApi::class)
class WindowInputApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() =
        assertEquals(WindowInputApi.VERSION, ApiVersion.parse(requireNotNull(System.getProperty("nexira.windowInputApi"))))

    @Test
    fun `the last to start taking is asked first, and nobody after the one that takes`() {
        val input = WindowInputs()
        val heard = ArrayList<String>()
        input.take { heard += "first"; true }
        val second = input.take { heard += "second"; true }

        assertTrue(input.deliver(InputEvent.Back()))
        second.close()
        assertTrue(input.deliver(InputEvent.Back()))
        assertEquals(listOf("second", "first"), heard)
    }

    @Test
    fun `what nobody takes is said to be left`() = assertFalse(WindowInputs().apply { take { false } }.deliver(InputEvent.Back()))
}
