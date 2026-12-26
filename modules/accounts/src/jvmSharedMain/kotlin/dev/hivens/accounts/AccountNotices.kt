package dev.hivens.accounts

import dev.hivens.i18n.api.Strings
import dev.hivens.notices.api.Kind
import dev.hivens.notices.api.Notices
import dev.hivens.notices.api.Severity

/** What can go wrong with the session that the person is told about. */
enum class AccountTrouble {
    /** The startup sign-in threw, and the launcher stays signed out. */
    SignIn,

    /** The stored accounts could not be cleared, so the launcher stays signed in. */
    SignOut,

    /** Signed out, but the face choice and the offline name are still on disk. */
    NameKept,
}

/** Where the person is told what went wrong with their accounts. */
interface AccountTroubles {
    /** Tells that [trouble] happened, for [cause]. Every attempt that fails says so again. */
    fun failed(trouble: AccountTrouble, cause: Throwable)

    /** Takes back what was said about [trouble], once an attempt worked. */
    fun cleared(trouble: AccountTrouble)
}

/**
 * [AccountTroubles] on the notice board, each until it is read or taken back: every one says that something the person
 * relies on did not happen. What went wrong before the board was handed over is posted as it comes, since the sign-in of
 * the start may fail before anything reads a key. Where nothing keeps notices it is in the log, which whoever failed writes.
 */
internal class AccountNotices(private val strings: () -> Strings) : AccountTroubles {
    private val standing = LinkedHashMap<AccountTrouble, Throwable>()
    private var board: Notices? = null

    fun postOn(board: Notices): Unit = synchronized(this) {
        if (this.board === board) return
        this.board = board
        standing.forEach { (trouble, cause) -> board.post(trouble, cause) }
    }

    override fun failed(trouble: AccountTrouble, cause: Throwable) = synchronized(this) {
        standing[trouble] = cause
        board?.post(trouble, cause) ?: Unit
    }

    override fun cleared(trouble: AccountTrouble) = synchronized(this) {
        if (standing.remove(trouble) != null) board?.dismiss(trouble.key)
        Unit
    }

    private fun Notices.post(trouble: AccountTrouble, cause: Throwable) {
        val s = strings()
        val _ = push(
            sourceKey = trouble.key,
            sender = s.text("accounts.name"),
            iconUrl = null,
            severity = Severity.Critical,
            kind = Kind.Sticky,
            title = s.text(
                when (trouble) {
                    AccountTrouble.SignIn -> "trouble.signIn"
                    AccountTrouble.SignOut -> "trouble.signOut"
                    AccountTrouble.NameKept -> "trouble.nameKept"
                },
            ),
            body = if (trouble == AccountTrouble.NameKept) s.text("trouble.nameKept.next") else cause.message?.takeIf { it.isNotBlank() } ?: s.text("trouble.unknown"),
        )
    }

    private val AccountTrouble.key: String
        get() = when (this) {
            AccountTrouble.SignIn -> "accounts:sign-in"
            AccountTrouble.SignOut -> "accounts:sign-out"
            AccountTrouble.NameKept -> "accounts:sign-out:name"
        }
}
