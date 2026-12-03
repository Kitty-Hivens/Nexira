package dev.hivens.boot.api

import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.ScopeLevel
import kotlin.test.Test
import kotlin.test.assertEquals

class BootApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.bootApi")) { "the build did not pass nexira.bootApi" }
        assertEquals(BootApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `the screen's key carries the id its constant names, at the app level`() {
        assertEquals(BootKeys.SCREEN_ID, BootKeys.Screen.id)
        assertEquals(ScopeLevel.App, BootKeys.Screen.level)
    }
}
