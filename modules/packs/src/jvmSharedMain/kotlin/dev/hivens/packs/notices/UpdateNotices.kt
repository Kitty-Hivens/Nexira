package dev.hivens.packs.notices

import dev.hivens.i18n.api.Strings
import dev.hivens.notices.api.Kind
import dev.hivens.notices.api.NotifAction
import dev.hivens.notices.api.NotifGlyph
import dev.hivens.notices.api.NoticeCall
import dev.hivens.notices.api.Notices
import dev.hivens.notices.api.Severity
import dev.hivens.pack.versions.page.api.PackVersionsPage
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackRepository
import dev.hivens.packs.api.PackUpdateView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Posts on [board] what [statuses] say of each pack's update: one that landed or failed each time it does, a waiting
 * build once per version, since a pass finds the same one again, and never while its builds are on screen ([lookedAt]),
 * where the one posted before is taken back. A held one never: the person chose to stay on the
 * build they have, and the card and the builds page still show the newer one.
 */
internal class UpdateNotices(
    private val statuses: StateFlow<Map<String, PackUpdateView>>,
    private val lookedAt: StateFlow<Map<String, Int>>,
    private val packs: PackRepository,
    private val board: Notices,
    /** The picture of a pack, where it has one. */
    private val iconOf: (PackInstance) -> String?,
    /** The module's own strings, asked for at each notice, so it is in the language of that moment. */
    private val strings: () -> Strings,
) {
    private val lastStatus = HashMap<String, PackUpdateView>()
    private val announced = HashMap<String, String>()

    /** A page that opens while a build is being announced takes it back after it is posted and not before. */
    private val oneAtATime = Mutex()

    fun start(scope: CoroutineScope) {
        scope.launch {
            statuses.collect { all ->
                oneAtATime.withLock {
                    all.forEach { (id, status) -> if (lastStatus.put(id, status) != status) post(id, status) }
                    lastStatus.keys.retainAll(all.keys)
                    announced.keys.retainAll(all.keys)
                }
            }
        }
        scope.launch {
            var before = emptySet<String>()
            lookedAt.collect { now ->
                // Where a build waits. A failure that is the last word on a pack is not seen by looking at the builds.
                oneAtATime.withLock {
                    (now.keys - before).filter { statuses.value[it] is PackUpdateView.Pending }.forEach { board.dismiss(groupOf(it)) }
                }
                before = now.keys
            }
        }
    }

    private suspend fun post(id: String, status: PackUpdateView) {
        val s = strings()
        val pack = packs.get(id)
        val name = pack?.displayName ?: id
        fun push(severity: Severity, kind: Kind, title: String, body: String? = null, actions: List<NotifAction> = emptyList()) {
            val _ = board.push(
                sourceKey = groupOf(id),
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
        val builds = NotifAction(s.text("notifActionOpenVersions"), NoticeCall(PackVersionsPage.OPEN_ID, id))
        when (status) {
            PackUpdateView.Checking -> Unit
            PackUpdateView.UpToDate -> announced -= id
            is PackUpdateView.Updated -> {
                announced -= id
                push(Severity.Success, Kind.OneShot, s.text("notifPackUpdated", name, status.toVersion))
            }
            is PackUpdateView.Pending -> {
                if (status.held || announced.put(id, status.toVersion) == status.toVersion || id in lookedAt.value) return
                push(Severity.Info, Kind.ActionRequired, s.text("notifPackUpdatePending", name, status.toVersion), actions = listOf(builds))
            }
            is PackUpdateView.Failed ->
                push(Severity.Critical, Kind.Sticky, s.text("notifPackUpdateFailed", name), status.reason.ifBlank { null }, listOf(builds))
        }
    }

    private fun groupOf(id: String) = "pack-update:$id"
}
