package dev.hivens.ui.nx

import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.hivens.ui.press.TextButton
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.OnFill

/**
 * Confirm gate for an action worth a second look, both of its answers in plain text.
 *
 * [confirmLabel] is the action's own verb rather than "OK", so the button says what will happen, and [dismissLabel]
 * is the way out, both in the caller's words. One that cannot be undone is asked about by [DestructiveConfirmDialog].
 * The caller owns the open flag: draw this only while it is pending and pass clearing it as [onDismiss], which also
 * runs right after [onConfirm] so the caller clears it once.
 */
@Composable
fun ConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) = Question(
    title     = title,
    body      = body,
    onDismiss = onDismiss,
    confirm   = { TextButton(onClick = { onConfirm(); onDismiss() }) { NxText(confirmLabel, color = NxColor.lead()) } },
    dismiss   = { TextButton(onClick = onDismiss) { NxText(dismissLabel) } },
)

/**
 * Confirm gate for an irreversible action: [ConfirmDialog] with the action on a filled button and the way out in plain
 * text, so the two are told apart by more than their hues, which some themes bring close together. A question with a
 * body or answers of its own takes the same two styles, [NxButtonStyle.Destructive] and [NxButtonStyle.Tertiary].
 */
@Composable
fun DestructiveConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) = Question(
    title     = title,
    body      = body,
    onDismiss = onDismiss,
    confirm   = { NxButton(confirmLabel, onClick = { onConfirm(); onDismiss() }, style = NxButtonStyle.Destructive) },
    dismiss   = { NxButton(dismissLabel, onClick = onDismiss, style = NxButtonStyle.Tertiary) },
)

@Composable
private fun Question(title: String, body: String, onDismiss: () -> Unit, confirm: @Composable () -> Unit, dismiss: @Composable () -> Unit) {
    val container = NxColor.depth(NxColor.floating)
    OnFill(container) {
        NxAlertDialog(
            onDismissRequest  = onDismiss,
            paneTitle         = title,
            title             = { NxText(title) },
            text              = { NxText(body, Modifier.verticalScroll(rememberScrollState()), style = NxType.bodyMedium) },
            confirmButton     = confirm,
            dismissButton     = dismiss,
            containerColor    = container,
            titleContentColor = NxInk.main,
            textContentColor  = NxInk.quiet,
        )
    }
}
