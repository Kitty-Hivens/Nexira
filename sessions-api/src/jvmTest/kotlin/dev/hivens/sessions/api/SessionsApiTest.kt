package dev.hivens.sessions.api

import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.ScopeLevel
import kotlin.test.Test
import kotlin.test.assertEquals

class SessionsApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.sessionsApi")) { "the build did not pass nexira.sessionsApi" }
        assertEquals(SessionsApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `the key carries the id its constant names, at the app level`() {
        assertEquals(SessionKeys.ACTIVE_ID, SessionKeys.Active.id)
        assertEquals(ScopeLevel.App, SessionKeys.Active.level)
    }
}
