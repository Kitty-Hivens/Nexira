package dev.hivens.profile.page

import dev.hivens.ui.press.NxButtonDefaults
import dev.hivens.ui.nx.NxSpinner
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.PasswordSignIn
import dev.hivens.accounts.api.ProviderView
import dev.hivens.accounts.api.SignInCode
import dev.hivens.accounts.api.SignInFlow
import dev.hivens.i18n.api.strings
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxField
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.nx.NxSwitch
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.press.Button
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.Status
import dev.hivens.widget.api.SystemKeys
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull

/**
 * The SmartyCraft sign-in form, with offline play where the build carries a provider
 * of it and, where [showMicrosoft], the Microsoft button under it.
 *
 * Everything it does goes through the accounts module's keys: the sign-in, the second
 * factor the provider may ask for, offline play and the remember choice. It keeps the
 * fields and nothing else, and draws where the module says the sign-in stands. Once a
 * sign-in works the module signs the launcher in, so the form has nothing to hand on.
 * Where no accounts module is brought in it draws nothing.
 */
@Composable
fun LoginPanel(
    showMicrosoft: Boolean = true,
) {
    val flows = rememberScopedSource(AccountKeys.SignIns).valueOrNull() ?: return
    val providers = rememberScopedSource(AccountKeys.Providers).valueOrNull() ?: return
    val rememberMe = rememberScopedSource(AccountKeys.Remember).valueOrNull() ?: return
    val signIn = rememberScopedCommand(AccountKeys.SignInSmartyCraft) ?: return
    val signInOffline = rememberScopedCommand(AccountKeys.SignInOffline) ?: return
    val answerCode = rememberScopedCommand(AccountKeys.SignInCode) ?: return
    val cancel = rememberScopedCommand(AccountKeys.CancelSignIn) ?: return
    val setRemember = rememberScopedCommand(AccountKeys.SetRemember) ?: return
    val openUrl = rememberScopedCommand(SystemKeys.OpenUrl)
    val s            = strings(ProfilePageModule.ID)
    val focusManager = LocalFocusManager.current

    var login        by remember { mutableStateOf("") }
    var password     by remember { mutableStateOf("") }

    val provider = AccountKeys.SMARTYCRAFT
    val flow = flows[provider]
    val offlineFlow = flows[AccountKeys.OFFLINE]
    val registerUrl = providers.firstOrNull { it.key == provider }?.registerUrl
    val isLoading = flow == SignInFlow.Working
    // What went wrong, the sign-in's own failure first and then offline play's.
    val errorMessage = listOfNotNull(flow, offlineFlow)
        .filterIsInstance<SignInFlow.Failed>()
        .firstOrNull()
        ?.error?.words(s)

    // Typing over a failure says it was read: the form stops showing it.
    fun edited() {
        if (flow is SignInFlow.Failed) cancel(provider)
        if (offlineFlow is SignInFlow.Failed) cancel(AccountKeys.OFFLINE)
    }

    fun doLogin() {
        // The button is off while one is in flight, and Enter in the password field was not.
        // The module holds one sign-in at a time as well, since on SmartyCraft each login
        // retires the uid the one before it got.
        if (isLoading) return
        if (login.isNotBlank() && password.isNotBlank()) focusManager.clearFocus()
        signIn(PasswordSignIn(login, password, remember = rememberMe))
    }

    fun playOffline() {
        if (login.isNotBlank()) focusManager.clearFocus()
        signInOffline(login)
    }

    // The 2FA prompt renders only while the provider waits for a code. Decoupled
    // from the login form below so the form keeps its fields for the resume path.
    // Dismissal gives the sign-in up without clearing the form, letting the user retry.
    (flow as? SignInFlow.SecondFactor)?.let { asked ->
        ConfirmCodeDialog(
            onDismiss = { cancel(provider) },
            onSubmit = { code -> answerCode(SignInCode(provider, code)) },
            errorMessage = asked.error?.words(s),
            isSubmitting = asked.checking,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        NxText(
            text       = s.text("loginTitle"),
            style      = NxType.titleMedium,
            fontWeight = FontWeight.Bold,
            color      = NxInk.main
        )

        // ── Regular error ─────────────────────────────────────────────────
        if (errorMessage != null) {
            NxText(
                text     = errorMessage,
                style    = NxType.bodySmall,
                color    = NxColor.status(Status.Error),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = NxColor.status(Status.Error).copy(alpha = 0.08f),
                        shape = NxShapes.card
                    )
                    .padding(8.dp)
            )
        }

        // ── Fields ────────────────────────────────────────────────────────
        NxField(
            value            = login,
            onValueChange    = { login = it; edited() },
            placeholder      = s.text("loginUsername"),
            modifier         = Modifier.fillMaxWidth(),
            textStyle        = NxType.bodyMedium.copy(color = NxInk.main),
            keyboardOptions  = KeyboardOptions(imeAction = ImeAction.Next),
            onKeyboardAction = KeyboardActionHandler { focusManager.moveFocus(FocusDirection.Down) },
        )

        NxField(
            value            = password,
            onValueChange    = { password = it; edited() },
            placeholder      = s.text("loginPassword"),
            modifier         = Modifier.fillMaxWidth(),
            textStyle        = NxType.bodyMedium.copy(color = NxInk.main),
            secure           = true,
            revealLabel      = s.text("loginShowPassword"),
            concealLabel     = s.text("loginHidePassword"),
            keyboardOptions  = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            onKeyboardAction = KeyboardActionHandler { doLogin() },
        )

        // The choice outlives the panel, so it is kept on the flip rather than at a
        // sign-in, and turning it off stops future saves and nothing else.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            NxText(
                text     = s.text("loginRemember"),
                style    = NxType.bodySmall,
                color    = NxInk.quiet,
                modifier = Modifier.weight(1f),
            )
            NxSwitch(checked = rememberMe, onCheckedChange = setRemember)
        }

        // LOG IN
        if (isLoading) {
            Button(
                onClick   = {},
                enabled   = false,
                modifier  = Modifier.fillMaxWidth().height(42.dp),
                shape     = NxShapes.control,
                colors    = NxButtonDefaults.buttonColors(
                    disabledContainerColor = NxColor.lead().copy(alpha = 0.5f)
                ),
                elevation = ButtonDefaults.buttonElevation(0.dp)
            ) {
                NxSpinner(
                    color       = Color.White,
                    modifier    = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )
            }
        } else {
            NxButton(
                label     = s.text("loginButton"),
                onClick   = { doLogin() },
                modifier  = Modifier.fillMaxWidth(),
                style     = NxButtonStyle.Primary,
                minHeight = 42.dp,
            )
        }

        // REGISTER
        if (registerUrl != null && openUrl != null) {
            NxButton(
                label     = s.text("loginRegister"),
                onClick   = { openUrl(registerUrl) },
                modifier  = Modifier.fillMaxWidth(),
                style     = NxButtonStyle.Tertiary,
                minHeight = 42.dp,
            )
        }

        // PLAY OFFLINE -- offline identity, no network. Reuses the username field
        // as the offline name, which the module keeps for next time.
        if (providers.any { it.kind == ProviderView.OFFLINE }) {
            NxButton(
                label     = s.text("loginPlayOffline"),
                onClick   = { playOffline() },
                modifier  = Modifier.fillMaxWidth(),
                style     = NxButtonStyle.Tertiary,
                minHeight = 42.dp,
            )
        }

        // SIGN IN WITH MICROSOFT -- present only when a client id is configured
        // (the provider registers and advertises device-code capability then).
        if (showMicrosoft) {
            MicrosoftSignInButton(rememberAccount = rememberMe)
        }
    }
}
