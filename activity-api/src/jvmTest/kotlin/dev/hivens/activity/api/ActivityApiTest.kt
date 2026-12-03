package dev.hivens.activity.api

import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.ScopeLevel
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
    fun `every key carries the id its constant names, at the app level`() {
        assertEquals(ActivityKeys.FEED_ID, ActivityKeys.Feed.id)
        assertEquals(ActivityKeys.PERFORM_ID, ActivityKeys.Perform.id)
        assertEquals(ActivityKeys.SELECTION_ID, ActivityKeys.Selection.id)
        listOf(ActivityKeys.Feed.level, ActivityKeys.Perform.level, ActivityKeys.Selection.level).forEach { assertEquals(ScopeLevel.App, it) }
    }

    @Test
    fun `only work in flight is not terminal`() {
        assertFalse(ActivityPhase.Running(1, 2).isTerminal)
        assertTrue(ActivityPhase.Succeeded.isTerminal)
        assertTrue(ActivityPhase.Failed().isTerminal)
        assertTrue(ActivityPhase.Cancelled.isTerminal)
    }
}
