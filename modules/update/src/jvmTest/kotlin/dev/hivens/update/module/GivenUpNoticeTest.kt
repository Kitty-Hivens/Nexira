package dev.hivens.update.module

import dev.hivens.i18n.I18nEngine
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.take
import dev.hivens.notices.api.Kind
import dev.hivens.notices.api.NoticeCall
import dev.hivens.notices.api.NotifAction
import dev.hivens.notices.api.NotifGlyph
import dev.hivens.notices.api.Notices
import dev.hivens.notices.api.NotificationGroup
import dev.hivens.notices.api.Severity
import dev.hivens.update.api.UpdateKeys
import dev.hivens.update.api.UpdatePhase
import dev.hivens.update.sets.GivenUp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What is posted of an update that did not start, in the language of the interface. */
class GivenUpNoticeTest {

    private class Board : Notices {
        val posted = mutableListOf<Triple<String, String?, List<NotifAction>>>()
        override val groups: StateFlow<List<NotificationGroup>> = MutableStateFlow(emptyList())

        override fun push(
            sourceKey: String,
            sender: String,
            iconUrl: String?,
            severity: Severity,
            kind: Kind,
            title: String,
            body: String?,
            progress: Float?,
            actions: List<NotifAction>,
            glyph: NotifGlyph?,
        ): String {
            posted += Triple(title, body, actions)
            return sourceKey
        }

        override fun dismiss(sourceKey: String) = Unit
    }

    private fun strings(language: String): Strings =
        I18nEngine(null, language).apply { take(UpdateModule.id, UpdateModule.strings) }.current.value.strings(UpdateModule.id)

    @Test
    fun `the notice names the version, the reason and the one that runs, in every language`() {
        for (language in listOf("en", "ru", "de", "ja")) {
            val board = Board()
            val notice = GivenUpNotice("2.5.0") { strings(language) }.apply { postOn(board) }

            assertTrue(notice.post(UpdatePhase.RolledBack("2.5.1", notice.reason(GivenUp(GivenUp.Cause.Exited, "141")))), language)

            val (title, body, actions) = board.posted.single()
            assertTrue("2.5.1" in title, "$language: $title")
            assertTrue("141" in body.orEmpty() && "2.5.0" in body.orEmpty(), "$language: $body")
            assertEquals(NoticeCall(UpdateKeys.DETAILS_ID), actions.single().call)
        }
    }

    @Test
    fun `every cause has words in every language`() {
        for (language in listOf("en", "ru", "de", "ja")) {
            val notice = GivenUpNotice("2.5.0") { strings(language) }
            for (cause in GivenUp.Cause.entries) for (detail in listOf(null, "7")) {
                val said = notice.reason(GivenUp(cause, detail))
                assertFalse("update.cause" in said, "$language, $cause: $said")
                assertFalse("null" in said, "$language, $cause: $said")
            }
        }
    }

    @Test
    fun `with no board nothing is posted and that is answered`() {
        assertFalse(GivenUpNotice("2.5.0") { strings("en") }.post(UpdatePhase.RolledBack("2.5.1", "why")))
    }
}
