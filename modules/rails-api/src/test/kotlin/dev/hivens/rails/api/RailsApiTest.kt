package dev.hivens.rails.api

import dev.hivens.module.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals

class RailsApiTest {

    @Test
    fun `the version a jar is stamped with is the version of the API`() {
        val stamped = requireNotNull(System.getProperty("nexira.railsApi")) { "the build did not pass nexira.railsApi" }
        assertEquals(RailsApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `the command the shipped document binds a chord to keeps its id`() {
        assertEquals("appshell.rail.right.toggle", RailsKeys.ToggleRight.id)
    }
}
