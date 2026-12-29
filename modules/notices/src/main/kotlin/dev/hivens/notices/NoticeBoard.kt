package dev.hivens.notices

import dev.hivens.notices.api.Severity
import dev.hivens.notices.api.Kind
import dev.hivens.notices.api.NotifGlyph
import dev.hivens.notices.api.PersistedNotification
import dev.hivens.notices.api.NotifAction
import dev.hivens.notices.api.NotificationEvent
import dev.hivens.notices.api.NotificationGroup
import dev.hivens.redaction.Redactor
import dev.hivens.notices.api.Notices
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.time.Instant
import java.util.UUID

/**
 * The notices on the board, one group a source, at most [historyPerGroup] of each and [maxGroups] groups. Every notice
 * posted is handed to [archive] as well. Safe to post on from any thread.
 */
class NoticeBoard(
    private val historyPerGroup: Int = DEFAULT_HISTORY_PER_GROUP,
    private val maxGroups: Int = DEFAULT_MAX_GROUPS,
    private val clock: () -> Instant = Instant::now,
    private val archive: (PersistedNotification) -> Unit = {},
) : Notices {
    private val _groups = MutableStateFlow<List<NotificationGroup>>(emptyList())
    override val groups: StateFlow<List<NotificationGroup>> = _groups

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
        // The body is where a failure's reason lands, an exception message that
        // the HTTP layer may have filled with a response body. The activity surface
        // redacts the same text on its way in, and the archive below writes it to
        // disk, so it is redacted here once. The title is a display name.
        val cleanBody = body?.let(Redactor::redact)
        val event = NotificationEvent(
            id        = UUID.randomUUID(),
            severity  = severity,
            kind      = kind,
            title     = title,
            body      = cleanBody,
            progress  = progress,
            actions   = actions,
            createdAt = clock(),
        )
        archive(
            PersistedNotification(
                sourceKey      = sourceKey,
                sender         = sender,
                iconUrl        = iconUrl,
                glyph          = glyph,
                severity       = severity,
                kind           = kind,
                title          = title,
                body           = cleanBody,
                createdAtEpoch = event.createdAt.epochSecond,
            )
        )
        _groups.update { current ->
            val existingIndex = current.indexOfFirst { it.sourceKey == sourceKey }
            val newList = if (existingIndex < 0) {
                listOf(
                    NotificationGroup(
                        sourceKey = sourceKey,
                        sender    = sender,
                        iconUrl   = iconUrl,
                        glyph     = glyph,
                        events    = listOf(event),
                    )
                ) + current
            } else {
                val existing = current[existingIndex]
                // Coalesce a run of live progress: while the group head is a
                // Progress event and the incoming one is too, REPLACE it rather
                // than stacking. A ~10/sec download tick would otherwise bury the
                // group in identical "Syncing X" rows. A terminal (non-Progress)
                // event prepends normally, so history keeps the outcome plus the
                // last progress snapshot.
                val coalesce = kind == Kind.Progress && existing.latest.kind == Kind.Progress
                val mergedEvents = if (coalesce) {
                    listOf(event) + existing.events.drop(1)
                } else {
                    (listOf(event) + existing.events).take(historyPerGroup)
                }
                val merged = existing.copy(
                    sender  = sender,
                    iconUrl = iconUrl,
                    glyph   = glyph,
                    events  = mergedEvents,
                )
                val others = current.toMutableList().also { it.removeAt(existingIndex) }
                listOf(merged) + others
            }
            // Drop oldest groups beyond cap; symmetric to historyPerGroup.
            // Without it a future driver pushing N distinct sourceKeys grows
            // _groups unboundedly while the visible stack stays at 4.
            newList.take(maxGroups)
        }
        return sourceKey
    }

    override fun dismiss(sourceKey: String) {
        _groups.update { current -> current.filterNot { it.sourceKey == sourceKey } }
    }

    companion object {
        const val DEFAULT_HISTORY_PER_GROUP = 20
        const val DEFAULT_MAX_GROUPS = 32
    }
}
