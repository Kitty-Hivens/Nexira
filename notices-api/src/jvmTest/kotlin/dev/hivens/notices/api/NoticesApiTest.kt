package dev.hivens.notices.api

import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.ScopeLevel
import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class NoticesApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.noticesApi")) { "the build did not pass nexira.noticesApi" }
        assertEquals(NoticesApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `every key carries the id its constant names, at the app level`() {
        val keys = listOf(
            NoticesKeys.HISTORY_ID to NoticesKeys.History.id,
            NoticesKeys.DO_NOT_DISTURB_ID to NoticesKeys.DoNotDisturb.id,
            NoticesKeys.SET_DO_NOT_DISTURB_ID to NoticesKeys.SetDoNotDisturb.id,
            NoticesKeys.CLEAR_HISTORY_ID to NoticesKeys.ClearHistory.id,
            NoticesKeys.DISMISS_HISTORY_ID to NoticesKeys.DismissHistory.id,
            NoticesKeys.BOARD_ID to NoticesKeys.Board.id,
        )
        keys.forEach { (constant, id) -> assertEquals(constant, id) }
        listOf(NoticesKeys.History.level, NoticesKeys.DoNotDisturb.level, NoticesKeys.SetDoNotDisturb.level, NoticesKeys.ClearHistory.level, NoticesKeys.DismissHistory.level, NoticesKeys.Board.level)
            .forEach { assertEquals(ScopeLevel.App, it) }
    }

    @Test
    fun `a group keeps the loudest severity it ever held and follows its latest kind`() {
        val critical = NotificationEvent(UUID.randomUUID(), Severity.Critical, Kind.Sticky, "a", createdAt = Instant.EPOCH)
        val info = NotificationEvent(UUID.randomUUID(), Severity.Info, Kind.OneShot, "b", createdAt = Instant.EPOCH)
        val group = NotificationGroup("s", "sender", null, events = listOf(info, critical))
        assertEquals(Severity.Critical, group.severity)
        assertEquals(Kind.OneShot, group.kind)
        assertFailsWith<IllegalArgumentException> { NotificationGroup("s", "sender", null, events = emptyList()) }
    }
}
