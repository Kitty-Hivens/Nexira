package dev.hivens.packs.notices

import dev.hivens.i18n.I18nEngine
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.take
import dev.hivens.notices.api.Kind
import dev.hivens.notices.api.NotifAction
import dev.hivens.notices.api.NotifGlyph
import dev.hivens.notices.api.Notices
import dev.hivens.notices.api.NotificationGroup
import dev.hivens.notices.api.Severity
import dev.hivens.packs.PacksModule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal class PostedNotice(val sourceKey: String, val sender: String, val severity: Severity, val kind: Kind, val title: String, val body: String?, val actions: List<NotifAction>)

/** A board that keeps what was posted, in order. */
internal class PostedNotices : Notices {
    val posted = mutableListOf<PostedNotice>()
    val dismissed = mutableListOf<String>()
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
        posted += PostedNotice(sourceKey, sender, severity, kind, title, body, actions)
        return sourceKey
    }

    override fun dismiss(sourceKey: String) {
        dismissed += sourceKey
    }
}

/** The module's own strings in [language]. */
internal fun packStrings(language: String): Strings =
    I18nEngine(null, language).apply { take(PacksModule.id, PacksModule.strings) }.current.value.strings(PacksModule.id)
