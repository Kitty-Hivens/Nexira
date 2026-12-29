package dev.hivens.launch.api

import dev.hivens.module.ApiVersion
import dev.hivens.services.ScopeLevel
import kotlin.test.Test
import kotlin.test.assertEquals

class LaunchApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.launchApi")) { "the build did not pass nexira.launchApi" }
        assertEquals(LaunchApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `the key carries the id its constant names, at the app level`() {
        assertEquals(LaunchKeys.LAUNCH_ID, LaunchKeys.Launch.id)
        assertEquals(ScopeLevel.App, LaunchKeys.Launch.level)
        assertEquals(LaunchKeys.LOADERS_ID, LaunchKeys.Loaders.id)
        assertEquals(LaunchKeys.DEFAULTS_ID, LaunchKeys.Defaults.id)
        assertEquals(LaunchKeys.UPDATE_DEFAULTS_ID, LaunchKeys.UpdateDefaults.id)
    }

    /**
     * The id a shipped document may already name. It was the packs API's key through its version 5, so a document
     * written then names this exact string, and changing it would leave such a widget misplaced with nothing
     * failing at build time.
     */
    @Test
    fun `the key keeps the id documents already name`() {
        assertEquals("launch.state", LaunchKeys.LAUNCH_ID)
    }

    @Test
    fun `the id a document names the module by is the api id`() {
        assertEquals("nexira.launch", LaunchApi.ID)
    }
}
