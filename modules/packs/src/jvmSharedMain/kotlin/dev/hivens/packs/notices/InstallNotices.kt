package dev.hivens.packs.notices

import dev.hivens.i18n.api.Strings
import dev.hivens.notices.api.Kind
import dev.hivens.notices.api.Notices
import dev.hivens.notices.api.Severity
import dev.hivens.packs.InstallPhase
import dev.hivens.packs.InstallSnapshot
import dev.hivens.packs.api.ArchiveFault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Posts how each of [installs] ended on [board], so an install started on one page is heard of on any other. Its
 * progress is the activity list's and is not posted.
 *
 * [installs] is published whole on every tick, so a phase already posted is remembered by its key and not posted again.
 */
internal class InstallNotices(
    private val installs: StateFlow<Map<String, InstallSnapshot>>,
    private val board: Notices,
    /** The module's own strings, asked for at each notice, so it is in the language of that moment. */
    private val strings: () -> Strings,
) {
    private val lastPhase = HashMap<String, InstallPhase>()

    fun start(scope: CoroutineScope) {
        scope.launch {
            installs.collect { all ->
                all.values.forEach { snapshot ->
                    if (lastPhase.put(snapshot.key, snapshot.phase) != snapshot.phase) post(snapshot)
                }
                // A key the service dropped starts over, so the same pack installed again is posted again.
                lastPhase.keys.retainAll(all.keys)
            }
        }
    }

    private fun post(snapshot: InstallSnapshot) {
        val s = strings()
        when (val phase = snapshot.phase) {
            is InstallPhase.Running -> Unit
            is InstallPhase.Succeeded -> push(snapshot, Severity.Success, Kind.OneShot, s.text("notifInstallDone", snapshot.title))
            is InstallPhase.Failed ->
                push(snapshot, Severity.Critical, Kind.Sticky, s.text("notifInstallFailed", snapshot.title), s.reasonOf(phase))
            InstallPhase.Cancelled -> push(snapshot, Severity.Info, Kind.OneShot, s.text("notifInstallCancelled", snapshot.title))
        }
    }

    private fun push(snapshot: InstallSnapshot, severity: Severity, kind: Kind, title: String, body: String? = null) {
        val _ = board.push(
            sourceKey = "install:${snapshot.key}",
            sender = snapshot.title,
            iconUrl = snapshot.iconUrl,
            severity = severity,
            kind = kind,
            title = title,
            body = body,
        )
    }
}

/** Why the install failed: a cause known beforehand in the person's language, any other in the machine's own words. */
private fun Strings.reasonOf(failed: InstallPhase.Failed): String? {
    val refused = failed.refusedLoader
    return when {
        refused != null -> text("notifInstallLoaderRefused", loaderName(refused))
        failed.archive == ArchiveFault.Damaged -> text("notifInstallArchiveDamaged")
        failed.archive == ArchiveFault.NotAPack -> text("notifInstallNotAPack")
        else -> failed.message.ifBlank { null }
    }
}

/** Only a loader with an installer of its own is ever refused, which is Forge and NeoForge. */
private fun loaderName(loader: String): String = if (loader == "neoforge") "NeoForge" else loader.replaceFirstChar(Char::uppercase)
