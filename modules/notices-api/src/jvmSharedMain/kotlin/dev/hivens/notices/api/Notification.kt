package dev.hivens.notices.api

import java.time.Instant
import java.util.UUID

/** A button on a notice, shown as [label]. A press runs [call] and takes the notice away, and with none it only does that. */
data class NotifAction(val label: String, val call: NoticeCall? = null)

/**
 * A command as data: its id, and the string it is run with, or null for one that takes nothing. Whatever draws the
 * notice runs it from where it stands, so a command of its composition or its window is reached as one of the app is.
 *
 * [otherwise] is run where nothing there answers [command]. Some are answered only while a widget that a person may have
 * taken out is drawn, and a button must not do nothing.
 */
data class NoticeCall(val command: String, val argument: String? = null, val otherwise: NoticeCall? = null)

/** One notice. [progress] is null for no bar, 0 to 1 for a share done, NaN for a bar with no end known. */
data class NotificationEvent(
    val id: UUID,
    val severity: Severity,
    val kind: Kind,
    val title: String,
    val body: String? = null,
    val progress: Float? = null,
    val actions: List<NotifAction> = emptyList(),
    val createdAt: Instant,
)

/** The notices of one source, newest first. With neither [iconUrl] nor [glyph] a neutral placeholder is drawn. */
data class NotificationGroup(
    val sourceKey: String,
    val sender: String,
    val iconUrl: String?,
    val glyph: NotifGlyph? = null,
    val events: List<NotificationEvent>,
) {
    init {
        require(events.isNotEmpty()) {
            "NotificationGroup($sourceKey) must contain at least one event"
        }
    }

    val latest: NotificationEvent get() = events.first()

    /** The most urgent of its notices, so a past [Severity.Critical] stays marked after a later [Severity.Info]. */
    val severity: Severity get() = events.maxOf { it.severity }

    /** The latest notice's. How long a [Kind.OneShot] group stays still follows [severity]. */
    val kind: Kind get() = latest.kind

    val count: Int get() = events.size
}
