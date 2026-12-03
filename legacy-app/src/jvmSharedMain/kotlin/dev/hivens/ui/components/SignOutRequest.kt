package dev.hivens.ui.components

import dev.hivens.ui.nx.DestructiveConfirmDialog
import androidx.compose.runtime.Composable
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.ui.i18n.nexiraStrings
import dev.hivens.ui.puppet.PuppetClick
import dev.hivens.widget.api.rememberScopedAction
import dev.hivens.widget.api.rememberScopedCommand
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull

/**
 * Sign-out the way a widget offers it: the returned call asks the person first, in the window it is drawn in, and the
 * accounts module signs out only on a yes. Null where no accounts module is brought in.
 *
 * The question belongs to the window, not to the caller ([AccountKeys.SignOutAsked]), and [SignOutPrompt] puts it on
 * the window's layers.
 */
@Composable
fun rememberSignOutRequest(): (() -> Unit)? = rememberScopedAction(AccountKeys.AskSignOut)

/**
 * Draws the window's open sign-out question, and answers it with the person's choice.
 *
 * Drawn once per window, by whoever draws the window's content, inside its theme and its layers.
 *
 * Automation answers through `logout.confirm`, registered for as long as this is drawn rather than only while the
 * dialog is: it signs out at once, the question open or not, the way the two-step sign-out was always driven.
 */
@Composable
fun SignOutPrompt() {
    val asked = rememberScopedSource(AccountKeys.SignOutAsked).valueOrNull() ?: return
    val answer = rememberScopedCommand(AccountKeys.AnswerSignOut) ?: return
    PuppetClick("logout.confirm") { answer(true) }
    if (asked) {
        val s = nexiraStrings()
        DestructiveConfirmDialog(
            title        = s.text("logoutConfirmTitle"),
            body         = s.text("logoutConfirmBody"),
            confirmLabel = s.text("navLogout"),
            dismissLabel = s.text("editorCancel"),
            onConfirm    = { answer(true) },
            onDismiss    = { answer(false) },
        )
    }
}
