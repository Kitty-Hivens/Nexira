package dev.hivens.accounts.nx

import androidx.compose.runtime.Composable
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.SignInError
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings
import dev.hivens.scope.rememberScopedAction
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.widget.model.Widget

/**
 * Asks for the code a launch waits on, as the accounts module puts the question.
 *
 * Signing the account in for the launch, saving what comes of it and handing the
 * session back to the launch are that module's. This draws the question and fires the
 * answer, and draws nothing where no accounts module is brought in.
 */
@Widget(id = "account.twofactor.prompt", displayName = "widget.account.twofactor.prompt", enter = "none")
@Composable
fun LaunchCodeWidget() {
    val question = rememberScopedSource(AccountKeys.SecondFactor).valueOrNull() ?: return
    val answer = rememberScopedCommand(AccountKeys.AnswerSecondFactor) ?: return
    val dismiss = rememberScopedAction(AccountKeys.DismissSecondFactor) ?: return
    val s = strings(AccountsNxModule.ID)

    ConfirmCodeDialog(
        onDismiss = dismiss,
        onSubmit = answer,
        errorMessage = question.error?.askedAgain(s),
        isSubmitting = question.checking,
    )
}

/** Why a launch asks for a code again. One that came too late needs no new sign-in here: the launch has made it already. */
internal fun SignInError.askedAgain(s: Strings): String =
    if (code == SignInError.SECOND_FACTOR_EXPIRED) s.text("auth2faLate") else words(s)
