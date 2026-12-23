package dev.hivens.accounts.nx

import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.PasswordSignIn
import dev.hivens.accounts.api.SignInCode
import dev.hivens.accounts.api.SignInFlow
import dev.hivens.i18n.api.strings
import dev.hivens.ui.nx.NxField
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxInk
import dev.hivens.widget.api.SystemKeys
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull

/**
 * The SmartyCraft sign-in form, with the Microsoft button under it where [showMicrosoft].
 *
 * Everything it does goes through the accounts module's keys: the sign-in, the second
 * factor the provider may ask for and the remember choice. It keeps the
 * fields and nothing else, and draws where the module says the sign-in stands. Once a
 * sign-in works the module signs the launcher in, so the form has nothing to hand on.
 * Where no accounts module is brought in it draws nothing.
 */
@Composable
fun LoginPanel(
    showMicrosoft: Boolean = true,
    /** Drawn inside a card that names the provider and offers the other ways in itself: no title and no margins. */
    inCard: Boolean = false,
    /** Told when the person gives up a sign-in that asks for a code. */
    onGiveUp: () -> Unit = {},
    /** Told whether the password is the field being typed in. */
    onSecret: (Boolean) -> Unit = {},
) {
    val flows = rememberScopedSource(AccountKeys.SignIns).valueOrNull() ?: return
    val providers = rememberScopedSource(AccountKeys.Providers).valueOrNull() ?: return
    val rememberMe = rememberScopedSource(AccountKeys.Remember).valueOrNull() ?: return
    val signIn = rememberScopedCommand(AccountKeys.SignInSmartyCraft) ?: return
    val answerCode = rememberScopedCommand(AccountKeys.SignInCode) ?: return
    val cancel = rememberScopedCommand(AccountKeys.CancelSignIn) ?: return
    val openUrl = rememberScopedCommand(SystemKeys.OpenUrl)
    val s            = strings(AccountsNxModule.ID)
    val focusManager = LocalFocusManager.current

    var login        by remember { mutableStateOf("") }
    var password     by remember { mutableStateOf("") }

    val provider = AccountKeys.SMARTYCRAFT
    val flow = flows[provider]
    val registerUrl = providers.firstOrNull { it.key == provider }?.registerUrl
    val isLoading = flow == SignInFlow.Working
    val errorMessage = (flow as? SignInFlow.Failed)?.error?.words(s)

    // Typing over a failure says it was read: the form stops showing it.
    fun edited() {
        if (flow is SignInFlow.Failed) cancel(provider)
    }

    fun doLogin() {
        // The button is off while one is in flight, and Enter in the password field was not.
        // The module holds one sign-in at a time as well, since on SmartyCraft each login
        // retires the uid the one before it got.
        if (isLoading) return
        if (login.isNotBlank() && password.isNotBlank()) focusManager.clearFocus()
        signIn(PasswordSignIn(login, password, remember = rememberMe))
    }

    // The 2FA prompt renders only while the provider waits for a code. Decoupled
    // from the login form below so the form keeps its fields for the resume path.
    // Dismissal gives the sign-in up without clearing the form, letting the user retry.
    (flow as? SignInFlow.SecondFactor)?.let { asked ->
        ConfirmCodeDialog(
            onDismiss = { onGiveUp(); cancel(provider) },
            onSubmit = { code -> answerCode(SignInCode(provider, code)) },
            errorMessage = asked.error?.words(s),
            isSubmitting = asked.checking,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (inCard) Modifier else Modifier.padding(horizontal = 16.dp, vertical = 20.dp)),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!inCard) NxText(
            text       = s.text("loginTitle"),
            style      = NxType.titleMedium,
            fontWeight = FontWeight.Bold,
            color      = NxInk.main
        )

        // ── Regular error ─────────────────────────────────────────────────
        if (errorMessage != null) Trouble(errorMessage)

        // ── Fields ────────────────────────────────────────────────────────
        NxField(
            value            = login,
            onValueChange    = { login = it; edited() },
            placeholder      = s.text("loginUsername"),
            modifier         = Modifier.fillMaxWidth(),
            textStyle        = fieldText,
            inset            = FIELD_INSET,
            keyboardOptions  = KeyboardOptions(imeAction = ImeAction.Next),
            onKeyboardAction = KeyboardActionHandler { focusManager.moveFocus(FocusDirection.Down) },
        )

        NxField(
            value            = password,
            onValueChange    = { password = it; edited() },
            placeholder      = s.text("loginPassword"),
            modifier         = Modifier.fillMaxWidth().onFocusChanged { onSecret(it.hasFocus) },
            textStyle        = fieldText,
            inset            = FIELD_INSET,
            secure           = true,
            revealLabel      = s.text("loginShowPassword"),
            concealLabel     = s.text("loginHidePassword"),
            keyboardOptions  = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            onKeyboardAction = KeyboardActionHandler { doLogin() },
        )

        // The choice outlives the panel, so it is kept on the flip rather than at a
        // sign-in, and turning it off stops future saves and nothing else.
        KeepRow(s.text("loginRemember"))

        // LOG IN
        MainAction(s.text("loginButton"), onClick = ::doLogin, working = isLoading)

        // REGISTER
        if (registerUrl != null && openUrl != null) {
            TextAction(s.text("loginRegister")) { openUrl(registerUrl) }
        }

        // SIGN IN WITH MICROSOFT -- present only when a client id is configured
        // (the provider registers and advertises device-code capability then).
        if (showMicrosoft) {
            MicrosoftSignInButton()
        }
    }
}
