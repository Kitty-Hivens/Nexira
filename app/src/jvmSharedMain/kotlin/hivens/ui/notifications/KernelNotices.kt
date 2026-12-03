package hivens.ui.notifications

import hivens.notices.api.Kind
import hivens.notices.api.NotifAction
import hivens.notices.api.Notices
import hivens.notices.api.Severity
import hivens.widget.api.Notice
import hivens.widget.api.NoticeSeverity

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
