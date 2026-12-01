package hivens.ui.widgets.residents

import hivens.notices.api.NoticesKeys
import hivens.widget.api.valueOrNull
import hivens.widget.api.rememberScopedSource
import hivens.widget.api.rememberScopedCommand
import hivens.widget.api.ScopedSource
import hivens.net.api.NetKeys
import androidx.compose.runtime.Composable
import hivens.ui.components.CertificatePromptHost
import hivens.ui.components.SignOutPrompt
import hivens.ui.components.TwoFactorPromptHost
import hivens.ui.notifications.render.NotificationStack
import hivens.widget.model.Widget

// What stands over the whole window rather than in a place of the arrangement: the notices and the questions asked of
// the person, each a resident of the composition the document places, so a document that leaves one out has none of it.
// They draw nothing until there is something to show or ask, and the questions open on the window's layers.

/** The notices the launcher posts, stacked over the window and aged out. */
@Widget(id = "notifications.stack", displayName = "widget.notifications.stack", enter = "none")
@Composable
fun NotificationStackWidget() {
    val notices = rememberScopedSource(NoticesKeys.Board).valueOrNull() ?: return
    NotificationStack(notices)
}

/** The question whether to sign out, asked by whichever widget offered it. */
@Widget(id = "account.signout.prompt", displayName = "widget.account.signout.prompt", enter = "none")
@Composable
fun SignOutPromptWidget() = SignOutPrompt()

/** The code a second factor asks for, when a sign-in or a launch runs into it. */
@Widget(id = "account.twofactor.prompt", displayName = "widget.account.twofactor.prompt", enter = "none")
@Composable
fun TwoFactorPromptWidget() = TwoFactorPromptHost()

/** The certificate a server was refused for, for the person to answer once. */
@Widget(id = "net.certificate.prompt", displayName = "widget.net.certificate.prompt", enter = "none")
@Composable
fun CertificatePromptWidget() {
    val question = rememberScopedSource(NetKeys.CertificateQuestion) as? ScopedSource.Present ?: return
    val trust = rememberScopedCommand(NetKeys.TrustCertificate) ?: return
    val decline = rememberScopedCommand(NetKeys.DeclineCertificate) ?: return
    CertificatePromptHost(question.value, { until -> trust(until.toEpochMilli()) }, { decline(Unit) })
}
