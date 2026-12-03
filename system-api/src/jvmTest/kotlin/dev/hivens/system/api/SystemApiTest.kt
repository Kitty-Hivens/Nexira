package dev.hivens.system.api

import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.ScopeLevel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SystemApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.systemApi")) { "the build did not pass nexira.systemApi" }
        assertEquals(SystemApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `every key carries the id its constant names, at the app level`() {
        assertEquals(HostSystemKeys.ACTIONS_ID, HostSystemKeys.Actions.id)
        assertEquals(HostSystemKeys.FACTS_ID, HostSystemKeys.Facts.id)
        assertEquals(ScopeLevel.App, HostSystemKeys.Actions.level)
        assertEquals(ScopeLevel.App, HostSystemKeys.Facts.level)
    }

    @Test
    fun `a host that supplies nothing offers nothing`() {
        assertFalse(NoHostActions.menuEntrySupported || NoHostActions.dataDirMoveSupported || NoHostActions.restartSupported)
        assertTrue(NoHostActions.installMenuEntry().isFailure)
        assertFalse(NoHostActions.scheduleDataDirMove("a", "b"))
    }
}
