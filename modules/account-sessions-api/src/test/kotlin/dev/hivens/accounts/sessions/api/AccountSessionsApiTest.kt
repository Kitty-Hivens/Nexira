package dev.hivens.accounts.sessions.api

import dev.hivens.module.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals

class AccountSessionsApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.accountSessionsApi")) { "the build did not pass nexira.accountSessionsApi" }
        assertEquals(AccountSessionsApi.VERSION, ApiVersion.parse(stamped))
    }
}
