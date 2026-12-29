package dev.hivens.notices.api

import kotlinx.serialization.Serializable

/** A notice as the history keeps it, without its actions and its progress. */
@Serializable
data class PersistedNotification(
    val sourceKey: String,
    val sender: String,
    val iconUrl: String? = null,
    val glyph: NotifGlyph? = null,
    val severity: Severity,
    val kind: Kind,
    val title: String,
    val body: String? = null,
    val createdAtEpoch: Long,
)
