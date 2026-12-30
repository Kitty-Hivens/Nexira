package dev.hivens.pack.mods.api

import dev.hivens.module.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals

class PackModsApiTest {
    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.packModsApi")) { "the build did not pass nexira.packModsApi" }
        assertEquals(PackModsApi.VERSION, ApiVersion.parse(stamped))
    }
}
