package dev.hivens.app.information.api

import dev.hivens.module.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AppInformationApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.appInformationApi")) { "the build did not pass nexira.appInformationApi" }
        assertEquals(AppInformationApi.VERSION, ApiVersion.parse(stamped))
    }

    /** The id is what a manifest names, so it is held here rather than left to a reading of the source. */
    @Test
    fun `the api is named by the id a manifest uses`() {
        assertEquals("nexira.app.information", AppInformationApi.ID)
    }

    /**
     * This module's own class path carries no provider, which is an assembly put together wrong, and
     * the contract says so by name rather than inventing an identity to hand back.
     */
    @Test
    fun `with no provider on the class path the contract refuses and names itself`() {
        val refused = assertFailsWith<IllegalStateException> { AppInformation.found }
        assertTrue(AppInformationApi.ID in refused.message.orEmpty(), "the refusal says which contract went unanswered")
    }
}
