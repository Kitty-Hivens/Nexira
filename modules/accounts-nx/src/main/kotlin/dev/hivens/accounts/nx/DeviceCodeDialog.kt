package dev.hivens.accounts.nx

import dev.hivens.ui.nx.NxSpinner
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.layout.Arrangement
import dev.hivens.ui.nx.NxSelectable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hivens.i18n.api.strings
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxDialog
import dev.hivens.ui.press.TextButton
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.Status

/**
 * The code of a sign-in at [service]: shows the verification URL + the user code to
 * enter on another device (selectable, with an open-browser shortcut), and a
 * spinner while the launcher polls for confirmation. Pure presentation: the poll and
 * the session it brings are the accounts module's, and [DeviceCodePanel] cancels
 * the sign-in when this dialog is dismissed.
 */
@Composable
fun DeviceCodeDialog(
    service: String,
    userCode: String,
    verificationUri: String,
    onOpenBrowser: () -> Unit,
    onCancel: () -> Unit,
    errorMessage: String? = null,
) {
    val s = strings(AccountsNxModule.ID)

    NxDialog(onDismissRequest = onCancel, defaultWidth = false, paneTitle = s.text("deviceCodeTitle", service)) {
        NxSurface(
            kind = SurfaceKind.Dialog,
            modifier = Modifier.width(420.dp),
            shape = NxShapes.sheet,
        ) {
            Column(
                Modifier.fillMaxWidth().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                NxText(
                    s.text("deviceCodeTitle", service),
                    style = NxType.titleMedium,
                    color = NxInk.main,
                )
                NxText(
                    s.text("deviceCodeInstruction"),
                    style = NxType.bodyMedium,
                    color = NxInk.quiet,
                )
                NxText(
                    verificationUri,
                    style = NxType.bodyMedium,
                    color = NxColor.lead(),
                )

                // Selectable so the code can be highlighted + copied by hand, not
                // only via the copy button.
                NxSelectable {
                    NxText(
                        userCode,
                        fontFamily = NxType.mono,
                        fontSize = 26.sp,
                        letterSpacing = 4.sp,
                        textAlign = TextAlign.Center,
                        color = NxInk.main,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (errorMessage != null) {
                    NxText(
                        errorMessage,
                        color = NxColor.status(Status.Error),
                        style = NxType.bodySmall,
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NxSpinner(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = NxColor.lead(),
                        )
                        Spacer(Modifier.width(10.dp))
                        NxText(
                            s.text("deviceCodeWaiting"),
                            style = NxType.bodySmall,
                            color = NxInk.quiet,
                        )
                    }
                }

                // No copy button -- the code above is selectable, and a dedicated
                // copy went unnoticed anyway. Cancel + open fit one row comfortably.
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onCancel) {
                        NxText(s.text("auth2faCancel"), color = NxInk.quiet)
                    }
                    Spacer(Modifier.width(8.dp))
                    NxButton(label = s.text("deviceCodeOpenPage"), onClick = onOpenBrowser)
                }
            }
        }
    }
}
