package dev.hivens.activity.api

import dev.hivens.module.ApiVersion
import dev.hivens.services.ScopeLevel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ActivityApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.activityApi")) { "the build did not pass nexira.activityApi" }
        assertEquals(ActivityApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `every key carries the id its constant names, the work at the app level and a selection at its window's`() {
        assertEquals(ActivityKeys.FEED_ID to ScopeLevel.App, ActivityKeys.Feed.let { it.id to it.level })
        assertEquals(ActivityKeys.PERFORM_ID to ScopeLevel.App, ActivityKeys.Perform.let { it.id to it.level })
        assertEquals(ActivityKeys.SELECTION_ID to ScopeLevel.Window, ActivityKeys.Selection.let { it.id to it.level })
        assertEquals(ActivityKeys.ACT_ON_SELECTION_ID to ScopeLevel.Window, ActivityKeys.ActOnSelection.let { it.id to it.level })
    }

    @Test
    fun `only work in flight is not terminal`() {
        assertFalse(ActivityPhase.Running(1, 2).isTerminal)
        assertTrue(ActivityPhase.Succeeded.isTerminal)
        assertTrue(ActivityPhase.Failed().isTerminal)
        assertTrue(ActivityPhase.Cancelled.isTerminal)
    }
}
