package dev.hivens.update.module

import dev.hivens.i18n.api.Strings
import dev.hivens.notices.api.Kind
import dev.hivens.notices.api.NoticeCall
import dev.hivens.notices.api.NotifAction
import dev.hivens.notices.api.NotifGlyph
import dev.hivens.notices.api.Notices
import dev.hivens.notices.api.Severity
import dev.hivens.update.api.UpdateKeys
import dev.hivens.update.api.UpdatePhase
import dev.hivens.update.sets.GivenUp

/** The notice of an update that did not start, for a launcher that runs [running]. */
internal class GivenUpNotice(
    private val running: String,
    /** The module's own strings, asked for at each notice, so it is in the language of that moment. */
    private val strings: () -> Strings,
) {
    @Volatile private var board: Notices? = null

    fun postOn(board: Notices) {
        this.board = board
    }

    /** [why] in the person's language. */
    fun reason(why: GivenUp): String {
        val s = strings()
        val detail = why.detail ?: return s.text("update.cause.unknown")
        return when (why.cause) {
            GivenUp.Cause.Exited -> s.text("update.cause.exited", detail)
            GivenUp.Cause.Silent -> s.text("update.cause.silent", detail)
            GivenUp.Cause.Unstarted -> s.text("update.cause.unstarted", detail)
            GivenUp.Cause.Refused -> s.text("update.cause.refused", detail)
            GivenUp.Cause.Unknown -> s.text("update.cause.unknown")
        }
    }

    /** Posts the notice of [back] and answers whether there was a board for it. */
    fun post(back: UpdatePhase.RolledBack): Boolean {
        val board = board ?: return false
        val s = strings()
        val _ = board.push(
            sourceKey = SOURCE_KEY,
            sender = s.text("update.name"),
            iconUrl = null,
            severity = Severity.Warn,
            kind = Kind.Sticky,
            title = s.text("update.given.up.title", back.from),
            body = s.text("update.given.up.body", back.reason, running),
            actions = listOf(NotifAction(s.text("update.given.up.details"), NoticeCall(UpdateKeys.DETAILS_ID))),
            glyph = NotifGlyph.Update,
        )
        return true
    }

    /** Takes the notice back, for an update that is tried again. */
    fun withdraw() {
        board?.dismiss(SOURCE_KEY)
    }

    private companion object {
        const val SOURCE_KEY = "launcher.update.given-up"
    }
}
