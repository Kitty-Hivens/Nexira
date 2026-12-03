package dev.hivens.ui.notifications

import dev.hivens.notices.api.Kind
import dev.hivens.notices.api.NotifAction
import dev.hivens.notices.api.Notices
import dev.hivens.notices.api.Severity
import dev.hivens.widget.api.Notice
import dev.hivens.widget.api.NoticeSeverity

/** Puts a notice told through the kernel on this board, as lasting or passing as it asks. */
internal fun Notices.post(notice: Notice) {
    val _ = push(
        sourceKey = notice.sourceKey,
        sender    = notice.sender,
        iconUrl   = null,
        severity  = when (notice.severity) {
            NoticeSeverity.Info -> Severity.Info
            NoticeSeverity.Warning -> Severity.Warn
            NoticeSeverity.Critical -> Severity.Critical
        },
        kind      = if (notice.lasting) Kind.Sticky else Kind.OneShot,
        title     = notice.title,
        body      = notice.body,
        actions   = notice.actions.mapIndexed { i, action -> NotifAction("${notice.sourceKey}.$i", action.label, action.run) },
    )
}
