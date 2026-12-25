package dev.hivens.accounts.nx

import dev.hivens.ui.nx.NxText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.DeviceCodeSignIn
import dev.hivens.accounts.api.ProviderView
import dev.hivens.accounts.api.SignInError
import dev.hivens.accounts.api.SignInFlow
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings
import dev.hivens.ui.theme.NxInk
import dev.hivens.system.api.SystemKeys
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
 * account and signing the launcher in once it works. This fires it and draws where it
 * stands. The account is always kept: a licensed pack starts as the one the store has,
 * so one that was not kept could start nothing.
 *
 * The device-code request can fail before the dialog ever opens (a bad client id,
 * an Azure app that doesn't allow personal accounts, no network), so that error
 * surfaces inline over the button, and the dialog only carries errors from the
 * wait that follows.
 */
@Composable
fun MicrosoftSignInButton(
    /** Told when the person gives the sign-in up. */
    onGiveUp: () -> Unit = {},
) {
    val providers = rememberScopedSource(AccountKeys.Providers).valueOrNull() ?: return
    if (providers.none { it.kind == ProviderView.DEVICE_CODE }) return
    val flows = rememberScopedSource(AccountKeys.SignIns).valueOrNull() ?: return
    val signIn = rememberScopedCommand(AccountKeys.SignInMicrosoft) ?: return
    val cancel = rememberScopedCommand(AccountKeys.CancelSignIn) ?: return
    val openUrl = rememberScopedCommand(SystemKeys.OpenUrl)
    val s = strings(AccountsNxModule.ID)
    val flow = flows[AccountKeys.MICROSOFT]

    // A press while one is under way does nothing: the module holds one at a time.
    fun start() = signIn(DeviceCodeSignIn(remember = true))

    (flow as? SignInFlow.DeviceCode)?.let { shown ->
        DeviceCodeDialog(
            userCode = shown.userCode,
            verificationUri = shown.verificationUri,
            onOpenBrowser = { openUrl?.invoke(shown.verificationUri) },
            onCancel = { onGiveUp(); cancel(AccountKeys.MICROSOFT) },
            errorMessage = shown.error?.words(s),
        )
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        NxText(s.text("msaHow"), fontSize = 16.sp, lineHeight = 23.sp, color = NxInk.quiet)
        // Errors from the request itself (before any dialog) show here. The dialog owns errors from the wait once it is open.
        if (flow is SignInFlow.Failed) Trouble(flow.error.words(s))
        MainAction(s.text("loginMicrosoft"), onClick = ::start, working = flow == SignInFlow.Working)
    }
}

/**
 * What a failed sign-in step says, in the person's language. The provider's own words stand beside it only where the
 * code has no text here, since they are in the provider's language.
 */
fun SignInError.words(s: Strings): String = when (code) {
    SignInError.EMPTY -> s.text("loginErrorEmpty")
    SignInError.WRONG_CODE -> s.text("auth2faInvalid")
    SignInError.SECOND_FACTOR_EXPIRED -> s.text("auth2faExpired")
    // Nothing the launcher ships reaches this: the provider that asks for a code is the one that
    // completes it. A provider from a jar can still ask for one it cannot finish, and saying so is
    // the difference between a refusal a person can act on and a form that goes quiet.
    SignInError.SECOND_FACTOR_UNSUPPORTED -> s.text("auth2faUnsupportedHere")
    SignInError.UNKNOWN_LOGIN -> s.text("loginErrorUnknownLogin")
    SignInError.WRONG_PASSWORD -> s.text("loginErrorWrongPassword")
    SignInError.NOT_ACTIVATED -> s.text("loginErrorNotActivated")
    SignInError.UNREACHABLE -> s.text("loginErrorUnreachable")
    SignInError.DECLINED -> s.text("loginErrorDeclined")
    SignInError.DEVICE_CODE_EXPIRED -> s.text("loginErrorDeviceCodeExpired")
    SignInError.NO_GAME -> s.text("loginErrorNoGame")
    SignInError.NO_XBOX_PROFILE -> s.text("loginErrorNoXboxProfile")
    SignInError.REGION -> s.text("loginErrorRegion")
    SignInError.CHILD_ACCOUNT -> s.text("loginErrorChildAccount")
    else -> listOfNotNull(s.text("loginErrorGeneric"), message?.takeIf { it.isNotBlank() }).joinToString(": ")
}
