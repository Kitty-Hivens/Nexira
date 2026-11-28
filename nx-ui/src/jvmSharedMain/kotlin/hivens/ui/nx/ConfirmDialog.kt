package hivens.ui.nx

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import hivens.ui.press.TextButton
import hivens.ui.theme.NxColor
import hivens.ui.theme.NxInk
import hivens.ui.theme.OnFill
import hivens.ui.theme.Status

/**
 * Confirm gate for an action worth a second look.
 *
 * [confirmLabel] is the action's own verb rather than "OK", so the button says what will happen, and [dismissLabel]
 * is the way out, both in the caller's words. [confirmColor] carries how much it matters: the accent for an ordinary
 * action, the error colour for one that cannot be undone. The caller owns the open flag: draw this only while it is
 * pending and pass clearing it as [onDismiss], which also runs right after [onConfirm] so the caller clears it once.
 */
@Composable
fun ConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmColor: Color = NxColor.lead(),
) {
    val container = NxColor.depth(NxColor.floating)
    OnFill(container) {
        NxAlertDialog(
            onDismissRequest  = onDismiss,
            paneTitle         = title,
            title             = { Text(title) },
            text              = { Text(body, style = MaterialTheme.typography.bodyMedium) },
            confirmButton     = {
                TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirmLabel, color = confirmColor) }
            },
            dismissButton     = { TextButton(onClick = onDismiss) { Text(dismissLabel) } },
            containerColor    = container,
            titleContentColor = NxInk.main,
            textContentColor  = NxInk.quiet,
        )
    }
}

/** Confirm gate for an irreversible action: [ConfirmDialog] with the error colour on its action, the whole difference. */
@Composable
fun DestructiveConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    ConfirmDialog(
        title        = title,
        body         = body,
        confirmLabel = confirmLabel,
        dismissLabel = dismissLabel,
        onConfirm    = onConfirm,
        onDismiss    = onDismiss,
        confirmColor = NxColor.status(Status.Error),
    )
}
