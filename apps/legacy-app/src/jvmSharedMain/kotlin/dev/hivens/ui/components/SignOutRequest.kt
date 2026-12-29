package dev.hivens.ui.components

import dev.hivens.ui.nx.DestructiveConfirmDialog
import androidx.compose.runtime.Composable
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.ui.i18n.nexiraStrings
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull

/**
 * Draws the window's open sign-out question, and answers it with the person's choice.
 *
 * Drawn once per window, by whoever draws the window's content, inside its theme and its layers.
 */
@Composable
fun SignOutPrompt() {
    val asked = rememberScopedSource(AccountKeys.SignOutAsked).valueOrNull() ?: return
    val answer = rememberScopedCommand(AccountKeys.AnswerSignOut) ?: return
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
