package dev.hivens.notices

import dev.hivens.notices.api.Kind
import dev.hivens.notices.api.NotifAction
import dev.hivens.notices.api.NoticeCall
import dev.hivens.notices.api.Notices
import dev.hivens.notices.api.Severity
import dev.hivens.scope.CommandKey
import dev.hivens.services.ScopeLevel
import dev.hivens.widget.api.Notice
import dev.hivens.widget.api.NoticeSeverity
import java.util.concurrent.ConcurrentHashMap

/**
 * Puts a notice told through the kernel on [board]. What its buttons do is code there and a command here, so the code
 * of each notice still standing is held under the button's own name, and [Run] runs it.
 */
internal class KernelNotices(private val board: Notices) {
    private val offered = ConcurrentHashMap<String, List<() -> Unit>>()

    fun post(notice: Notice) {
        if (notice.actions.isEmpty()) offered.remove(notice.sourceKey) else offered[notice.sourceKey] = notice.actions.map { it.run }
        val _ = board.push(
            sourceKey = notice.sourceKey,
            sender = notice.sender,
            iconUrl = null,
            severity = when (notice.severity) {
                NoticeSeverity.Info -> Severity.Info
                NoticeSeverity.Warning -> Severity.Warn
                NoticeSeverity.Critical -> Severity.Critical
            },
            kind = if (notice.lasting) Kind.Sticky else Kind.OneShot,
            title = notice.title,
            body = notice.body,
            actions = notice.actions.mapIndexed { i, action -> NotifAction(action.label, NoticeCall(Run.id, "$i:${notice.sourceKey}")) },
        )
    }

    fun withdraw(sourceKey: String) {
        offered.remove(sourceKey)
        board.dismiss(sourceKey)
    }

    fun run(button: String) {
        val index = button.substringBefore(':').toIntOrNull() ?: return
        offered[button.substringAfter(':')]?.getOrNull(index)?.invoke()
    }

    companion object {
        /** The module's own, in no API: what a button of a kernel's notice is. */
        val Run: CommandKey<String> = CommandKey("notices.kernel.run", ScopeLevel.App)
    }
}
