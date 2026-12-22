package dev.hivens.ui.accounts

import dev.hivens.accounts.AccountTrouble
import dev.hivens.accounts.AccountsHost
import dev.hivens.ui.notifications.CoreProblem
import dev.hivens.ui.notifications.CoreProblems
import dev.hivens.ui.utils.PreferenceWriter

/**
 * What the accounts module asks of the launcher around it, over the launcher's own
 * parts: the core problems say a failed sign-in or sign-out in the person's words, and
 * the preference writer saves a choice the way every other click is saved.
 */
class ClientAccountsHost(
    private val problems: CoreProblems,
    private val preferences: PreferenceWriter,
) : AccountsHost {

    override fun failed(trouble: AccountTrouble, cause: Throwable) = problems.report(
        when (trouble) {
            AccountTrouble.SignIn -> CoreProblem.SignInFailed(cause)
            AccountTrouble.SignOut -> CoreProblem.SignOutFailed(cause)
            AccountTrouble.NameKept -> CoreProblem.SignedOutNameKept(cause)
        },
    )

    override fun cleared(trouble: AccountTrouble) = problems.withdraw(
        when (trouble) {
            AccountTrouble.SignIn -> CoreProblem.SignInFailed::class
            AccountTrouble.SignOut -> CoreProblem.SignOutFailed::class
            AccountTrouble.NameKept -> CoreProblem.SignedOutNameKept::class
        },
    )

    override fun persist(what: String, write: () -> Unit) = preferences.write(what, write)
}
