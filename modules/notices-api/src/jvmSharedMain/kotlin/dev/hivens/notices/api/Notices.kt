package dev.hivens.notices.api

import kotlinx.coroutines.flow.StateFlow

/**
 * Where notices are posted, one group a source, and what is on it now. Every notice posted is also kept in
 * [NoticesKeys.History].
 */
interface Notices {
    /** The groups on the board, newest first. */
    val groups: StateFlow<List<NotificationGroup>>

    /** Whether the popups are muted, which [NoticesKeys.DoNotDisturb] reads as well. */
    val doNotDisturb: StateFlow<Boolean>

    /**
     * Posts a notice in the group [sourceKey], from [sender], and answers the group's key. A notice of [Kind.Progress]
     * replaces the one before it while that was progress too. [body] is cleaned of what looks like a secret before it is
     * shown or kept.
     */
    fun push(
        sourceKey: String,
        sender: String,
        iconUrl: String?,
        severity: Severity,
        kind: Kind,
        title: String,
        body: String? = null,
        progress: Float? = null,
        actions: List<NotifAction> = emptyList(),
        glyph: NotifGlyph? = null,
    ): String

    /** Takes the group [sourceKey] off the board. Its notices stay in the history. */
    fun dismiss(sourceKey: String)
}
