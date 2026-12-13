package dev.hivens.ui.components

import dev.hivens.ui.press.NxButtonDefaults
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.hivens.core.diag.ActionRing
import dev.hivens.ui.i18n.nexiraStrings
import dev.hivens.ui.nx.NxAlertDialog
import dev.hivens.ui.press.Button
import dev.hivens.ui.press.TextButton
import dev.hivens.ui.puppet.PuppetClick
import java.time.Instant
import java.time.temporal.ChronoUnit
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.OnFill
import dev.hivens.ui.theme.Status

/**
 * Answers a read that was refused by a certificate.
 *
 * The decision is the user's and it is the same one the login form used to own: trust
 * this host for an hour, for a month, or until they say otherwise. What changed is
 * who may ask -- anything that reads the host now can, so the server roster and the
 * news are readable without signing in, which is what they never needed in the first
 * place.
 *
 * [question] is the host waiting for an answer, null while none waits. [trust] trusts it until the time it is handed,
 * [decline] turns it down.
 *
 * MUST be composed inside the window's look: the prompt is a layer of the
 * window that takes its theme from where it is opened, and one raised from outside the
 * theme finds none of what the theme sets and draws in Material's own colours.
 */
@Composable
fun CertificatePromptHost(question: String?, trust: (Instant) -> Unit, decline: () -> Unit) {
    val s = nexiraStrings()

    fun accept(unit: ChronoUnit, amount: Long, label: String) {
        ActionRing.record("SSL bypass accepted by user -- granted: $label")
        trust(Instant.now().plus(amount, unit))
    }

    // Automation reaches the decision without the dialog: a scenario that cannot get
    // past an untrusted certificate cannot check anything behind it.
    PuppetClick("certificate.trust.always", enabled = question != null) {
        accept(ChronoUnit.DAYS, ALWAYS_DAYS, "always (100y)")
    }
    PuppetClick("certificate.trust.dismiss", enabled = question != null) { decline() }

    val host = question ?: return
    // Material draws the dialog body, so the plane its words sit on is named by hand: the
    // dialog step of the ladder, which is what a modal is anywhere else in the app.
    val body = NxColor.depth(NxColor.floating)
    NxAlertDialog(
        onDismissRequest = decline,
        paneTitle        = s.text("sslWarningTitle"),
        title = { OnFill(body) { NxText(s.text("sslWarningTitle"), color = NxInk.main, fontWeight = FontWeight.Bold) } },
        text = {
            OnFill(body) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    NxText(s.text("sslWarningBody"), style = NxType.bodyMedium, color = NxInk.quiet)
                    NxText(host, style = NxType.labelMedium, color = NxInk.main)
                    NxText(s.text("sslWarningTrustPrompt"), style = NxType.bodySmall, color = NxInk.quiet)
                }
            }
        },
        confirmButton = {
            OnFill(body) {
                // The three durations read as one row of equal choices, the way they do in
                // the login form: the risk is the same whichever is picked, only its length
                // differs.
                val warn = NxColor.status(Status.Warning)
                val onWarn = NxColor.on(warn)
                val colors = NxButtonDefaults.buttonColors(containerColor = warn, contentColor = onWarn)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { accept(ChronoUnit.HOURS, 1, "1 hour") },
                        modifier = Modifier.weight(1f),
                        shape = NxShapes.control,
                        colors = colors,
                    ) { NxText(s.text("sslWarningTrustHour"), color = onWarn) }
                    Button(
                        onClick = { accept(ChronoUnit.DAYS, 30, "30 days") },
                        modifier = Modifier.weight(1f),
                        shape = NxShapes.control,
                        colors = colors,
                    ) { NxText(s.text("sslWarningTrust30Days"), color = onWarn) }
                    Button(
                        onClick = { accept(ChronoUnit.DAYS, ALWAYS_DAYS, "always (100y)") },
                        modifier = Modifier.weight(1f),
                        shape = NxShapes.control,
                        colors = colors,
                    ) { NxText(s.text("sslWarningTrustAlways"), color = onWarn) }
                }
            }
        },
        dismissButton = {
            OnFill(body) {
                TextButton(onClick = decline) {
                    NxText(s.text("sslWarningCancel"), color = NxInk.quiet)
                }
            }
        },
        containerColor = body,
    )
}

/**
 * A hundred years for "always": far enough that nobody outlives it, near enough that
 * the stored instant still formats as ISO-8601, which `Instant.MAX` does not.
 */
private const val ALWAYS_DAYS = 36500L
