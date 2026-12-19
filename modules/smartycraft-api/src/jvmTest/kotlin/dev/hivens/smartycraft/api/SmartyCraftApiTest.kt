package dev.hivens.smartycraft.api

import dev.hivens.module.ApiVersion
import dev.hivens.services.ScopeLevel
import kotlin.test.Test
import kotlin.test.assertEquals

class SmartyCraftApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.smartyCraftApi")) { "the build did not pass nexira.smartyCraftApi" }
        assertEquals(SmartyCraftApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `the key carries the id its constant names, at the app level`() {
        assertEquals(SmartyCraftKeys.STANDINGS_ID, SmartyCraftKeys.Standings.id)
        assertEquals(ScopeLevel.App, SmartyCraftKeys.Standings.level)
    }
}
