package dev.hivens.notices

import dev.hivens.notices.api.Kind
import dev.hivens.notices.api.Severity
import dev.hivens.widget.api.Notice
import dev.hivens.widget.api.NoticeAction
import dev.hivens.widget.api.NoticeSeverity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** A notice told through the kernel, on the board as any other. */
class KernelNoticesTest {

    private val board = NoticeBoard()
    private val kernel = KernelNotices(board)
    private val ran = ArrayList<String>()

    private fun notice(vararg actions: String) = Notice("jar:x", "X", NoticeSeverity.Warning, "Title", "Body", lasting = true, actions = actions.map { NoticeAction(it) { ran += it } })

    @Test
    fun `it is posted as lasting as it asks, and its button runs what the poster gave it`() {
        kernel.post(notice("one", "two"))
        val shown = board.groups.value.single().latest
        assertEquals(Triple(Severity.Warn, Kind.Sticky, "Title"), Triple(shown.severity, shown.kind, shown.title))
        val call = assertNotNull(shown.actions[1].call)
        assertEquals(KernelNotices.Run.id, call.command)
        kernel.run(assertNotNull(call.argument))
        assertEquals(listOf("two"), ran)
    }

    @Test
    fun `a notice withdrawn, or posted again with no buttons, runs nothing any more`() {
        kernel.post(notice("one"))
        val button = assertNotNull(board.groups.value.single().latest.actions.single().call?.argument)
        kernel.withdraw("jar:x")
        assertTrue(board.groups.value.isEmpty())
        kernel.run(button)
        kernel.post(notice("one"))
        kernel.post(notice())
        kernel.run(button)
        assertEquals(emptyList(), ran)
    }
}
