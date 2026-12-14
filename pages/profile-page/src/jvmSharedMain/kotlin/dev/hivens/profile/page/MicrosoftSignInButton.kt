package dev.hivens.profile.page

import dev.hivens.ui.nx.NxSpinner
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.DeviceCodeSignIn
import dev.hivens.accounts.api.ProviderView
import dev.hivens.accounts.api.SignInError
import dev.hivens.accounts.api.SignInFlow
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.puppet.PuppetClick
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.Status
import dev.hivens.widget.api.SystemKeys
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull

/**
 * Microsoft device-code sign-in as a self-contained control: the button, and the
 * [DeviceCodeDialog] the sign-in drives. Renders nothing unless the accounts module
 * lists a device-code provider, which it does only when a Microsoft client id is
 * configured: resolved by what the provider does, never by its id.
 *
 * The sign-in itself is the accounts module's: the request, the wait, keeping the
 * account when [rememberAccount] asks for it, and signing the launcher in once it
 * works. This fires it and draws where it stands.
 *
 * The device-code request can fail before the dialog ever opens (a bad client id,
 * an Azure app that doesn't allow personal accounts, no network), so that error
 * surfaces inline under the button, and the dialog only carries errors from the
 * wait that follows.
 */
@Composable
fun MicrosoftSignInButton(
    modifier: Modifier = Modifier,
    rememberAccount: Boolean = true,
    label: String? = null,
    puppetId: String = "login.microsoft",
) {
    val providers = rememberScopedSource(AccountKeys.Providers).valueOrNull() ?: return
    if (providers.none { it.kind == ProviderView.DEVICE_CODE }) return
    val flows = rememberScopedSource(AccountKeys.SignIns).valueOrNull() ?: return
    val signIn = rememberScopedCommand(AccountKeys.SignInMicrosoft) ?: return
    val cancel = rememberScopedCommand(AccountKeys.CancelSignIn) ?: return
    val openUrl = rememberScopedCommand(SystemKeys.OpenUrl)
    val s = strings(ProfilePageModule.ID)
    val flow = flows[AccountKeys.MICROSOFT]

    // A press while one is under way does nothing: the module holds one at a time.
    fun start() = signIn(DeviceCodeSignIn(remember = rememberAccount))

    (flow as? SignInFlow.DeviceCode)?.let { shown ->
        DeviceCodeDialog(
            userCode = shown.userCode,
            verificationUri = shown.verificationUri,
            onOpenBrowser = { openUrl?.invoke(shown.verificationUri) },
            onCancel = { cancel(AccountKeys.MICROSOFT) },
            errorMessage = shown.error?.let { it.message ?: s.text("loginErrorGeneric") },
        )
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        NxButton(
            label = label ?: s.text("loginMicrosoft"),
            onClick = { start() },
            modifier = Modifier.fillMaxWidth(),
            style = NxButtonStyle.Tertiary,
            minHeight = 42.dp,
        )
        when (flow) {
            SignInFlow.Working -> Row(verticalAlignment = Alignment.CenterVertically) {
                NxSpinner(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = NxColor.lead(),
                )
                Spacer(Modifier.width(8.dp))
                NxText(s.text("msaWaiting"), style = NxType.bodySmall, color = NxInk.quiet)
            }
            // Errors from the request itself (before any dialog) show here. The
            // dialog owns errors from the wait once it is open.
            is SignInFlow.Failed -> NxText(
                text = flow.error.words(s),
                style = NxType.bodySmall,
                color = NxColor.status(Status.Error),
            )
            else -> Unit
        }
    }
    PuppetClick(puppetId) { start() }
}

/** What a failed sign-in step says, in the person's words where the provider gave none. */
internal fun SignInError.words(s: Strings): String = when (code) {
    SignInError.EMPTY -> s.text("loginErrorEmpty")
    SignInError.WRONG_CODE -> s.text("auth2faInvalid")
    SignInError.SECOND_FACTOR_EXPIRED -> s.text("auth2faExpired")
    // Nothing the launcher ships reaches this: the provider that asks for a code is the one that
    // completes it. A provider from a jar can still ask for one it cannot finish, and saying so is
    // the difference between a refusal a person can act on and a form that goes quiet.
    SignInError.SECOND_FACTOR_UNSUPPORTED -> s.text("auth2faUnsupportedHere")
    else -> message ?: s.text("loginErrorGeneric")
}
