package dev.hivens.packs.notices

import dev.hivens.i18n.api.Strings
import dev.hivens.notices.api.Kind
import dev.hivens.notices.api.NotifAction
import dev.hivens.notices.api.NotifGlyph
import dev.hivens.notices.api.Notices
import dev.hivens.notices.api.Severity
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackRepository
import dev.hivens.packs.api.PackUpdateView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Posts on [board] what [statuses] say of each pack's update: one that landed or failed each time it does, a waiting
 * build once per version, since a pass finds the same one again, and a held one never. The person chose to stay on the
 * build they have, and the card and the builds page still show the newer one.
 */
internal class UpdateNotices(
    private val statuses: StateFlow<Map<String, PackUpdateView>>,
    private val packs: PackRepository,
    private val board: Notices,
    /** The picture of a pack, where it has one. */
    private val iconOf: (PackInstance) -> String?,
    /** Shows the builds of the pack of this id. */
    private val openBuilds: (packId: String) -> Unit,
    /** The module's own strings, asked for at each notice, so it is in the language of that moment. */
    private val strings: () -> Strings,
) {
    private val lastStatus = HashMap<String, PackUpdateView>()
    private val announced = HashMap<String, String>()

    fun start(scope: CoroutineScope) {
        scope.launch {
            statuses.collect { all ->
                all.forEach { (id, status) -> if (lastStatus.put(id, status) != status) post(id, status) }
                lastStatus.keys.retainAll(all.keys)
                announced.keys.retainAll(all.keys)
            }
        }
    }

    private suspend fun post(id: String, status: PackUpdateView) {
        val s = strings()
        val pack = packs.get(id)
        val name = pack?.displayName ?: id
        fun push(severity: Severity, kind: Kind, title: String, body: String? = null, actions: List<NotifAction> = emptyList()) {
            val _ = board.push(
                sourceKey = "pack-update:$id",
                sender = name,
                iconUrl = pack?.let(iconOf),
                severity = severity,
                kind = kind,
                title = title,
                body = body,
                actions = actions,
                glyph = NotifGlyph.Update,
            )
        }
        val builds = NotifAction("open-versions", s.text("notifActionOpenVersions")) { openBuilds(id) }
        when (status) {
            PackUpdateView.Checking -> Unit
            PackUpdateView.UpToDate -> announced -= id
            is PackUpdateView.Updated -> {
                announced -= id
                push(Severity.Success, Kind.OneShot, s.text("notifPackUpdated", name, status.toVersion))
            }
            is PackUpdateView.Pending -> {
                if (status.held || announced.put(id, status.toVersion) == status.toVersion) return
                push(Severity.Info, Kind.ActionRequired, s.text("notifPackUpdatePending", name, status.toVersion), actions = listOf(builds))
            }
            is PackUpdateView.Failed ->
                push(Severity.Critical, Kind.Sticky, s.text("notifPackUpdateFailed", name), status.reason.ifBlank { null }, listOf(builds))
        }
    }
}
