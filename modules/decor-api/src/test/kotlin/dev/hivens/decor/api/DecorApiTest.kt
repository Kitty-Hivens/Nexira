package dev.hivens.decor.api

import dev.hivens.module.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals

class DecorApiTest {

    @Test
    fun `the version a jar is stamped with is the version of the API`() {
        val stamped = requireNotNull(System.getProperty("nexira.decorApi")) { "the build did not pass nexira.decorApi" }
        assertEquals(DecorApi.VERSION, ApiVersion.parse(stamped))
    }
}
