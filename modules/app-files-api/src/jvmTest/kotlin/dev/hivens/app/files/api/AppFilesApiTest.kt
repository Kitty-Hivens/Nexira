package dev.hivens.app.files.api

import dev.hivens.module.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals

class AppFilesApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.appFilesApi")) { "the build did not pass nexira.appFilesApi" }
        assertEquals(AppFilesApi.VERSION, ApiVersion.parse(stamped))
    }
}
