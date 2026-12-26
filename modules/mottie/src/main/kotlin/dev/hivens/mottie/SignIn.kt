@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.hivens.mottie

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.DeviceCodeSignIn
import dev.hivens.accounts.api.PasswordSignIn
import dev.hivens.accounts.api.ProviderView
import dev.hivens.accounts.api.SignInCode
import dev.hivens.accounts.api.SignInError
import dev.hivens.accounts.api.SignInFlow
import dev.hivens.clipboard.api.Clipboard
import dev.hivens.opener.api.Opener
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull

/** The ways in that are drawn here, out of those this build has. */
internal fun ways(providers: List<ProviderView>): List<ProviderView> =
    providers.filter { it.kind == ProviderView.PASSWORD || it.kind == ProviderView.DEVICE_CODE }

/** What went wrong, in the launcher's words, with the provider's own beside them where the launcher has none for that reason. */
internal fun SignInError.line(provider: String): String = when (code) {
    SignInError.EMPTY, SignInError.UNKNOWN_LOGIN, SignInError.WRONG_PASSWORD, SignInError.NOT_ACTIVATED,
    SignInError.WRONG_CODE, SignInError.SECOND_FACTOR_EXPIRED, SignInError.SECOND_FACTOR_UNSUPPORTED,
    SignInError.DECLINED, SignInError.DEVICE_CODE_EXPIRED, SignInError.NO_GAME, SignInError.NO_PROFILE, SignInError.REGION, SignInError.CHILD_ACCOUNT,
    SignInError.UNREACHABLE, SignInError.UNAVAILABLE -> listOfNotNull(Words["error.$code"], page).joinToString(": ")
    SignInError.REJECTED -> listOfNotNull("$provider ${Words["error.rejected"]}", message?.takeIf { it.isNotBlank() }).joinToString(": ")
    else -> listOfNotNull(Words["error.failed"], message?.takeIf { it.isNotBlank() }).joinToString(": ")
}

/** Signing in, one provider at a time. [onDone] is called once it worked, and [onBack] is null where there is nothing to go back to. */
@Composable
internal fun SignIn(onDone: () -> Unit, onBack: (() -> Unit)?) {
    val offered = ways(rememberScopedSource(AccountKeys.Providers).valueOrNull().orEmpty())
    val flows = rememberScopedSource(AccountKeys.SignIns).valueOrNull().orEmpty()
    val cancel = rememberScopedCommand(AccountKeys.CancelSignIn)
    // One already under way is gone on with, where the card was closed over it and opened again.
    var key by remember { mutableStateOf<String?>(null) }
    val provider = offered.firstOrNull { it.key == key } ?: offered.firstOrNull { it.key in flows } ?: offered.firstOrNull() ?: return
    val flow = flows[provider.key]

    // A sign-in that worked leaves no flow behind it, and neither does one given up, so what was asked for is kept here.
    var asked by remember { mutableStateOf(false) }
    val session = rememberScopedSource(AccountKeys.Session).valueOrNull()
    val accounts = rememberScopedSource(AccountKeys.Accounts).valueOrNull()
    LaunchedEffect(flow, session, accounts) {
        if (flow != null) key = provider.key
        if (flow is SignInFlow.Failed) asked = false else if (flow != null) asked = true else if (asked) onDone()
    }
    fun giveUp() {
        asked = false
        cancel?.invoke(provider.key)
    }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (onBack != null) IconButton(onClick = { giveUp(); onBack() }, shapes = IconButtonDefaults.shapes()) { Icon("arrow_back") }
        Text(Words["signin.title"], style = MaterialTheme.typography.headlineMedium)
    }
    if (offered.size > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        offered.forEachIndexed { i, way ->
            val here = way.key == provider.key
            ToggleButton(
                checked = here, onCheckedChange = { if (!here) { giveUp(); key = way.key } }, modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    offered.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
            ) { Text(way.name, style = MaterialTheme.typography.titleMedium, maxLines = 1) }
        }
    }
    when {
        flow is SignInFlow.SecondFactor -> SecondFactor(provider, flow, onGiveUp = ::giveUp)
        provider.kind == ProviderView.DEVICE_CODE -> DeviceCode(provider, flow, onGiveUp = ::giveUp)
        else -> Password(provider, flow, onEdited = { if (flow is SignInFlow.Failed) giveUp() })
    }
}

@Composable
private fun Password(provider: ProviderView, flow: SignInFlow?, onEdited: () -> Unit) {
    val signIn = rememberScopedCommand(AccountKeys.SignInPassword)
    val keep = rememberScopedSource(AccountKeys.Remember).valueOrNull() ?: true
    val login = rememberTextFieldState()
    val password = rememberTextFieldState()
    var seen by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val first = remember { FocusRequester() }
    val working = flow == SignInFlow.Working
    fun go() {
        if (!working) signIn?.invoke(PasswordSignIn(provider.key, login.text.toString().trim(), password.text.toString(), remember = keep))
    }
    TypeAtOnce(first)
    // The fields are held and not turned off while the provider is asked, since a field turned off lets go of the keyboard.
    // What went wrong has been read once the person types over it.
    LaunchedEffect(login.text, password.text) { onEdited() }

    OutlinedTextField(
        login, Modifier.fillMaxWidth().typedIn().focusRequester(first), readOnly = working, label = { Text(Words["signin.login"]) },
        lineLimits = TextFieldLineLimits.SingleLine, shape = FIELD, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        onKeyboardAction = { focus.moveFocus(FocusDirection.Down) },
    )
    OutlinedSecureTextField(
        password, Modifier.fillMaxWidth().typedIn(), label = { Text(Words["signin.password"]) }, shape = FIELD,
        textObfuscationMode = if (seen) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
        trailingIcon = { IconButton(onClick = { seen = !seen }, shapes = IconButtonDefaults.shapes()) { Icon(if (seen) "visibility_off" else "visibility") } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done), onKeyboardAction = { go() },
    )
    Keep(keep)
    (flow as? SignInFlow.Failed)?.let { Trouble(it.error.line(provider.name)) }
    Go(Words["signin"], working, onClick = ::go)
    val register = provider.registerUrl
    if (register != null && Opener.found != null) TextButton(onClick = { Opener.found?.open(register) }, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) {
        Text(Words["signin.register"])
    }
}

@Composable
private fun SecondFactor(provider: ProviderView, flow: SignInFlow.SecondFactor, onGiveUp: () -> Unit) {
    val answer = rememberScopedCommand(AccountKeys.SignInCode)
    val code = rememberTextFieldState()
    val field = remember { FocusRequester() }
    fun go() {
        if (!flow.checking && code.text.isNotBlank()) answer?.invoke(SignInCode(provider.key, code.text.toString().trim()))
    }
    TypeAtOnce(field)
    LaunchedEffect(flow.error) { if (flow.error != null) code.clearText() }
    Text(Words["code.line"], style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    OutlinedTextField(
        code, Modifier.fillMaxWidth().typedIn().focusRequester(field), readOnly = flow.checking, label = { Text(Words["code"]) }, isError = flow.error != null,
        lineLimits = TextFieldLineLimits.SingleLine, shape = FIELD, textStyle = MaterialTheme.typography.headlineSmall,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done), onKeyboardAction = { go() },
    )
    flow.error?.let { Trouble(it.line(provider.name)) }
    Go(Words["code.send"], flow.checking, enabled = code.text.isNotBlank(), onClick = ::go)
    TextButton(onClick = onGiveUp, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) { Text(Words["cancel"]) }
}

/** A code to type on the provider's own page, so no password is ever entered here. */
@Composable
private fun DeviceCode(provider: ProviderView, flow: SignInFlow?, onGiveUp: () -> Unit) {
    val signIn = rememberScopedCommand(AccountKeys.SignInDeviceCode)
    val keep = rememberScopedSource(AccountKeys.Remember).valueOrNull() ?: true
    val scheme = MaterialTheme.colorScheme
    if (flow !is SignInFlow.DeviceCode) {
        Text(Words["device.line"], style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
        Keep(keep)
        (flow as? SignInFlow.Failed)?.let { Trouble(it.error.line(provider.name)) }
        Go(Words["device.get"], flow == SignInFlow.Working) { signIn?.invoke(DeviceCodeSignIn(provider.key, remember = keep)) }
        return
    }
    Surface(shape = RoundedCornerShape(24.dp), color = scheme.tertiaryContainer, contentColor = scheme.onTertiaryContainer) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 16.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(flow.userCode, Modifier.weight(1f), style = MaterialTheme.typography.displaySmall, maxLines = 1)
            Clipboard.found?.let { board ->
                IconButton(onClick = { board.put(flow.userCode) }, shapes = IconButtonDefaults.shapes()) { Icon("content_copy") }
            }
        }
    }
    // The address is written out as well, since nobody can be sure a page opened.
    Text("${Words["device.enter"]} ${flow.verificationUri}", style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
    val failed = flow.error
    if (failed != null) Trouble(failed.line(provider.name)) else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        LoadingIndicator(Modifier.size(32.dp))
        Text(Words["device.waiting"], style = MaterialTheme.typography.bodyLarge)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (Opener.found != null) Button(onClick = { Opener.found?.open(flow.verificationUri) }, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
            Text(Words["device.open"], style = MaterialTheme.typography.titleMedium)
        }
        FilledTonalButton(onClick = onGiveUp, shapes = ButtonDefaults.shapes(), modifier = Modifier.heightIn(min = 52.dp)) { Text(Words["cancel"], style = MaterialTheme.typography.titleMedium) }
    }
}

/** Whether the account is there at the next start. Kept the moment it is turned, since the choice outlives the form. */
@Composable
private fun Keep(on: Boolean) {
    val set = rememberScopedCommand(AccountKeys.SetRemember)
    // The row is pressed and not the switch in it: pressed itself, it draws the press from where the pointer is on the
    // whole switch, in the room of its thumb alone, and the ring stands beside the thumb.
    Row(Modifier.fillMaxWidth().clip(CircleShape).toggleable(on, role = Role.Switch) { set?.invoke(it) }.padding(start = 12.dp, end = 8.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(Words["signin.keep"], Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(on, onCheckedChange = null)
    }
    if (on && rememberScopedSource(AccountKeys.KeptInFile).valueOrNull() == true) {
        Text(Words["signin.file"], Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Go(word: String, working: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, shapes = ButtonDefaults.shapes(), enabled = enabled && !working, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        if (working) LoadingIndicator(Modifier.size(28.dp)) else Text(word, style = MaterialTheme.typography.titleMedium)
    }
}

/** Something that went wrong, where the person is looking. */
@Composable
internal fun Trouble(line: String) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(20.dp), color = scheme.errorContainer, contentColor = scheme.onErrorContainer, modifier = Modifier.fillMaxWidth()) {
        Text(line, Modifier.padding(horizontal = 18.dp, vertical = 12.dp), style = MaterialTheme.typography.bodyLarge)
    }
}

internal val FIELD = RoundedCornerShape(20.dp)
