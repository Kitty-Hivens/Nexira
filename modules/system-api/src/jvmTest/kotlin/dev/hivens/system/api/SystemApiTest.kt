package dev.hivens.system.api

import dev.hivens.module.ApiVersion
import dev.hivens.services.ScopeLevel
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
        assertEquals(HostSystemKeys.SCREEN_ID, HostSystemKeys.Screen.id)
        assertEquals(HostSystemKeys.SCREENS_ID, HostSystemKeys.Screens.id)
        assertEquals(ScopeLevel.App, HostSystemKeys.Screens.level)
        assertEquals(ScopeLevel.App, HostSystemKeys.Actions.level)
        assertEquals(ScopeLevel.App, HostSystemKeys.Facts.level)
        assertEquals(ScopeLevel.App, HostSystemKeys.Screen.level)
    }

    @Test
    fun `a screen nobody reported says nothing rather than a size of its own`() {
        assertEquals(0, ScreenFacts.unknown.widthPx)
        assertEquals(0, ScreenFacts.unknown.heightPx)
        assertEquals(0f, ScreenFacts.unknown.refreshHz)
        // One, not zero: a reader multiplying by it would otherwise get nothing at all back.
        assertEquals(1f, ScreenFacts.unknown.scale)
    }

    @Test
    fun `a host that supplies nothing offers nothing`() {
        assertFalse(NoHostActions.menuEntrySupported || NoHostActions.dataDirMoveSupported || NoHostActions.restartSupported)
        assertTrue(NoHostActions.installMenuEntry().isFailure)
        assertFalse(NoHostActions.scheduleDataDirMove("a", "b"))
    }
}
