package dev.hivens.accounts.provider.api

import dev.hivens.module.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals

class AccountProviderApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.accountProviderApi")) { "the build did not pass nexira.accountProviderApi" }
        assertEquals(AccountProviderApi.VERSION, ApiVersion.parse(stamped))
    }
}
