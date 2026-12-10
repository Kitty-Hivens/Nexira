package dev.hivens.ui.update

import dev.hivens.notices.api.NoticesKeys
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import dev.hivens.app.information.api.AppInformation
import dev.hivens.ui.i18n.nexiraStrings
import dev.hivens.notices.api.Kind
import dev.hivens.notices.api.NotifAction
import dev.hivens.notices.api.NotifGlyph
import dev.hivens.notices.api.Severity
import dev.hivens.ui.puppet.PuppetClick
import dev.hivens.update.api.UpdateKeys
import dev.hivens.update.api.UpdatePhase
import dev.hivens.update.api.UpdateUrgency
import dev.hivens.update.api.UpdateView
import dev.hivens.scope.rememberScopedAction
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.widget.model.Widget

/** Stable, so a newer state replaces the card rather than stacking another. */
private const val UPDATE_SOURCE_KEY = "launcher.update"

/** The launcher's own update on screen: a notification where it has something to say, and the dialog that acts on it. */
@Widget(id = "update.manager", displayName = "widget.update.manager", enter = "none")
@Composable
fun UpdateManagerWidget() = UpdateManager()

/**
 * Says what the update has for the person, from [UpdateKeys.State]: a newer version that waits for their word, and a
 * version made and ready for the next start, each once per version as a notification that opens the dialog or acts at
 * once. A critical or mandatory update skips the card and opens the dialog. Anything that asks for the details through
 * [UpdateKeys.ShowDetails] opens the same one.
 *
 * Draws nothing where the update module is not brought in, or the launcher takes no update of its own.
 */
@Composable
fun UpdateManager() {
    val view = rememberScopedSource(UpdateKeys.State).valueOrNull() ?: return
    if (view.phase is UpdatePhase.Unavailable) return
    val center = rememberScopedSource(NoticesKeys.Board).valueOrNull()
    val asked = rememberScopedSource(UpdateKeys.DetailsAsked).valueOrNull()
    val restart = rememberScopedAction(UpdateKeys.Restart)
    val s = nexiraStrings()

    var showDialog by remember { mutableStateOf(false) }
    val current by rememberUpdatedState(view)

    // What the card says now, one card per version and moment, so a recomposition or a counter moving inside a phase
    // does not push it again.
    val moment = moment(view)
    LaunchedEffect(moment) {
        val target = current.target
        when {
            moment == null || target == null -> center?.dismiss(UPDATE_SOURCE_KEY)
            current.urgency != UpdateUrgency.Normal -> {
                center?.dismiss(UPDATE_SOURCE_KEY)
                showDialog = true
            }
            moment.ready -> center?.push(
                sourceKey = UPDATE_SOURCE_KEY,
                sender    = AppInformation.found.name,
                iconUrl   = null,
                severity  = Severity.Info,
                kind      = Kind.ActionRequired,
                title     = s.text("updateReadyTitle"),
                body      = s.text("updateReadyBody", "v$target"),
                glyph     = NotifGlyph.Update,
                actions   = listOfNotNull(
                    restart?.let { NotifAction("restart", s.text("updateInstall"), it) },
                    NotifAction("later", s.text("updateLater")) {},
                ),
            )
            else -> center?.push(
                sourceKey = UPDATE_SOURCE_KEY,
                sender    = AppInformation.found.name,
                iconUrl   = null,
                severity  = Severity.Info,
                kind      = Kind.ActionRequired,
                title     = s.text("updateTitle"),
                body      = s.text("updateVersion", target),
                glyph     = NotifGlyph.Update,
                actions   = listOf(
                    NotifAction("details", s.text("updateDetails")) { showDialog = true },
                    NotifAction("later", s.text("updateLater")) {},
                ),
            )
        }
    }

    // Each step of the count is one ask. The count as this first reads it is asks made before it was drawn, which are
    // not answered now.
    var seenAsks by remember { mutableStateOf(asked) }
    LaunchedEffect(asked) {
        val before = seenAsks
        seenAsks = asked
        if (asked != null && before != null && asked > before && current.target != null) {
            center?.dismiss(UPDATE_SOURCE_KEY)
            showDialog = true
        }
    }

    // The card is not a puppet target, so its actions are reached here while it is up.
    PuppetClick("updateNotification.details", enabled = moment != null && !showDialog) {
        center?.dismiss(UPDATE_SOURCE_KEY)
        showDialog = true
    }
    PuppetClick("updateNotification.later", enabled = moment != null && !showDialog) {
        center?.dismiss(UPDATE_SOURCE_KEY)
    }

    if (showDialog && view.target != null) {
        UpdateDialog(view = view, onDismiss = { showDialog = false })
    }
}

/** When the update has something to tell: a version waiting for the word, or one ready. */
private data class Moment(val target: String, val ready: Boolean)

private fun moment(view: UpdateView): Moment? {
    val target = view.target ?: return null
    return when (view.phase) {
        UpdatePhase.Available -> Moment(target, ready = false)
        UpdatePhase.Ready -> Moment(target, ready = true)
        else -> null
    }
}
