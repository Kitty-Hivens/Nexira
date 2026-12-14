package dev.hivens.recovery.api

import dev.hivens.module.ApiVersion
import dev.hivens.services.ScopeLevel
import kotlin.test.Test
import kotlin.test.assertEquals

class RecoveryApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.recoveryApi")) { "the build did not pass nexira.recoveryApi" }
        assertEquals(RecoveryApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `the surface's key carries the id its constant names, at the app level`() {
        assertEquals(RecoveryKeys.SURFACE_ID, RecoveryKeys.Surface.id)
        assertEquals(ScopeLevel.App, RecoveryKeys.Surface.level)
    }
}
