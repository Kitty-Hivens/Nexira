package dev.hivens.accounts.api

/**
 * Who the launcher is signed in as, as a widget reads it. Plain data and nothing
 * secret: no token, no password, nothing a request could be signed with.
 */
data class SessionView(
    /** The player's name, as the game shows it. */
    val name: String,
    /** The player's uuid without dashes, or empty where the provider gave none. */
    val uuid: String,
    /** The provider the session came from, by [ProviderView.key], or [AccountKeys.OFFLINE]. */
    val providerKey: String,
    /** Whether it is an offline identity, a name with no provider behind it. */
    val offline: Boolean,
)

/** Where the launcher's session stands. */
sealed interface SessionState {
    /** The startup sign-in is still finding out who the launcher is. */
    data object Resolving : SessionState

    /** Nobody is signed in. */
    data object SignedOut : SessionState

    data class SignedIn(val session: SessionView) : SessionState
}

/** One stored account, as a widget reads it. Nothing secret, as [SessionView]. */
data class AccountView(
    val providerKey: String,
    /** The account's id within its provider: its uuid, or its name where it has none. */
    val accountId: String,
    val name: String,
    val uuid: String,
    /** Whether the account holds a session its provider issued, rather than a name alone. */
    val online: Boolean = false,
)

/** One stored account by name: its provider, and its id there as [AccountView.accountId] gives it. */
data class AccountRef(val providerKey: String, val accountId: String)

/**
 * A provider a person can sign in with. [kind] says how: `password` takes a name and
 * a password, `device-code` hands out a code to enter elsewhere, `offline` takes a
 * name alone. A reader treats a kind it does not know as one it cannot offer.
 */
data class ProviderView(
    val key: String,
    /** The provider's own name, the same in every language. */
    val name: String,
    val kind: String,
    /** Whether a sign-in may stop for a second factor, which [AccountKeys.SignInCode] answers. */
    val secondFactor: Boolean = false,
    /** Where a person makes an account with the provider, null where there is no such page. */
    val registerUrl: String? = null,
    /** Whether an account here is a licence of the game, which a pack that names no provider is played with. */
    val licensed: Boolean = false,
) {
    companion object {
        const val PASSWORD: String = "password"
        const val DEVICE_CODE: String = "device-code"
        const val OFFLINE: String = "offline"
    }
}

/**
 * The provider to sign in with for a game that is played by an account of [key], or by a licence where that is null. Null
 * where this build has no such provider, and where a licence may come from more than one, which is the person's to choose.
 */
fun List<ProviderView>.toPlayWith(key: String?): ProviderView? =
    if (key != null) firstOrNull { it.key == key } else singleOrNull { it.licensed }

/** Where one provider's sign-in stands. Absent from [AccountKeys.SignIns] when nothing is under way. */
sealed interface SignInFlow {
    /** Asking the provider. */
    data object Working : SignInFlow

    /**
     * The provider handed out [userCode] to enter at [verificationUri], and the
     * launcher waits for it. [error] is what the wait last failed with, null while
     * it goes on, and a reader shows its own words where the message is null.
     */
    data class DeviceCode(val userCode: String, val verificationUri: String, val error: SignInError? = null) : SignInFlow

    /**
     * The provider asks for a second factor, answered with [AccountKeys.SignInCode].
     * [checking] while a code is with the provider, [error] when the last one failed.
     */
    data class SecondFactor(val checking: Boolean = false, val error: SignInError? = null) : SignInFlow

    /** Not signed in, for [error]. Stays until the next sign-in or [AccountKeys.CancelSignIn]. */
    data class Failed(val error: SignInError) : SignInFlow
}

/**
 * Why a sign-in step failed. [code] says it in a word a widget can choose its own
 * text by, one of those below or another a newer build adds. [message] is the
 * provider's own words where there are any, in the provider's language: shown beside a
 * text for [REJECTED], [FAILED] and a code the reader does not know, and not needed for the rest. [page] is the address the person puts it right
 * at, where the provider has one.
 */
data class SignInError(val code: String, val message: String? = null, val page: String? = null) {
    companion object {
        /** A name or a password left blank. */
        const val EMPTY: String = "empty"

        /** The provider said no, for a reason that has no code of its own. */
        const val REJECTED: String = "rejected"

        /** The provider has no account of that name. */
        const val UNKNOWN_LOGIN: String = "unknown-login"
        const val WRONG_PASSWORD: String = "wrong-password"

        /** The account was made and its address was never confirmed. */
        const val NOT_ACTIVATED: String = "not-activated"

        /** The second factor was not taken. */
        const val WRONG_CODE: String = "wrong-code"

        /** The provider let the sign-in lapse before the second factor came. */
        const val SECOND_FACTOR_EXPIRED: String = "second-factor-expired"

        /** The provider asked for a second factor the launcher cannot answer there. */
        const val SECOND_FACTOR_UNSUPPORTED: String = "second-factor-unsupported"

        /** The person declined on the provider's own page. */
        const val DECLINED: String = "declined"

        /** The device code ran out before it was entered. */
        const val DEVICE_CODE_EXPIRED: String = "device-code-expired"

        /** The account does not own the game. */
        const val NO_GAME: String = "no-game"

        /** The account lacks a profile the game asks for, which the person makes with the service, at [page] where there is one. */
        const val NO_PROFILE: String = "no-profile"

        /** The provider does not serve the account's region. */
        const val REGION: String = "region"

        /** A child's account that is in no family group. */
        const val CHILD_ACCOUNT: String = "child-account"

        /** Nothing reached the provider, so nothing was judged. */
        const val UNREACHABLE: String = "unreachable"

        /** This build does not carry the provider. */
        const val UNAVAILABLE: String = "unavailable"

        /** Anything else. */
        const val FAILED: String = "failed"
    }
}

/**
 * A sign-in with a name and a password at [providerKey]. [remember] keeps the account for the
 * next start. Its text form leaves the password out, so a log line never carries it.
 */
data class PasswordSignIn(val providerKey: String, val login: String, val password: String, val remember: Boolean) {
    override fun toString(): String = "PasswordSignIn(providerKey=$providerKey, login=$login, password=<hidden>, remember=$remember)"
}

/**
 * The account of [providerKey] to remove. [ticket] is the caller's own, handed back
 * in [RemovalView] so it can tell its removal's outcome from another's.
 */
data class AccountRemoval(val providerKey: String, val ticket: String = "")

/** The latest removal of one provider's account and how it ended. */
data class RemovalView(val ticket: String, val outcome: RemovalOutcome)

/** How a removal ended. */
sealed interface RemovalOutcome {
    data object Removing : RemovalOutcome

    /** Removed, and the launcher fronts the account that is left, or whoever it did where that was another one. */
    data object Moved : RemovalOutcome

    /**
     * Removed, and no account is left that could front the launcher, which stays
     * signed in as it was. Whatever asked for the removal asks the person whether to
     * sign out of everything, the way it would for the last account.
     */
    data object NoFaceLeft : RemovalOutcome

    /** Not removed. [message] is the failure's own words, null where there were none. */
    data class Failed(val message: String? = null) : RemovalOutcome
}

/** A sign-in with a code at [providerKey]. [remember] keeps the account for the next start. */
data class DeviceCodeSignIn(val providerKey: String, val remember: Boolean = true)

/** The second factor of the sign-in under way with [providerKey]. */
data class SignInCode(val providerKey: String, val code: String)

/**
 * A launch waiting on a second factor, asked of the person for the account of
 * [providerKey]. [label] is what is being launched. [checking] while a code is with
 * the provider, [error] why it is asked again: [SignInError.WRONG_CODE] for one that was
 * not taken, [SignInError.SECOND_FACTOR_EXPIRED] for one that came too late, after which
 * the launch has signed in anew and waits for the next.
 */
data class SecondFactorQuestion(
    val label: String,
    val providerKey: String,
    val checking: Boolean = false,
    val error: SignInError? = null,
)

/**
 * A skin, or a cape with [cape], to put on the account of [providerKey], from the
 * PNG at [path]. [ticket] is the caller's own, handed back in [SkinUploadView] so it
 * can tell its upload's outcome from another's.
 *
 * [slim] is whether the skin is drawn for the narrow arms. Whoever asks reads it off the picture, since some
 * services have to be told and a provider does not look into what it sends.
 *
 * With [asSignedIn] it is signed with the session the launcher is signed in as,
 * which [providerKey] then names the provider of, rather than with the stored
 * account: a sign-in the person did not keep has no stored account to sign with.
 */
data class SkinUpload(
    val providerKey: String,
    val path: String,
    val cape: Boolean = false,
    val slim: Boolean = false,
    val ticket: String = "",
    val asSignedIn: Boolean = false,
)

/** The cape [capeId], by its service's own id, to wear on the account of [providerKey], or none. The rest is as [SkinUpload] has it. */
data class CapeChoice(val providerKey: String, val capeId: String?, val ticket: String = "", val asSignedIn: Boolean = false)

/** The latest upload to one account and where it stands. */
data class SkinUploadView(val ticket: String, val status: SkinUploadStatus)

/** Where an upload stands. */
sealed interface SkinUploadStatus {
    data object Uploading : SkinUploadStatus

    data object Done : SkinUploadStatus

    /**
     * Not taken, and why in a word, so whoever shows it chooses its own text in the reader's own language.
     * [detail] is what the provider said where it said anything of its own, which is shown beside a line
     * rather than instead of it: a server's reason is the server's words, in the server's language.
     *
     * A code this build does not know is a provider or a launcher newer than the surface reading it, and
     * whoever shows one falls back to what it says for a refusal.
     */
    data class Failed(val code: String = REFUSED, val detail: String? = null) : SkinUploadStatus {
        companion object {
            /** Nobody is signed in with that account, so there is no session to sign the upload with. */
            const val NO_SESSION: String = "no-session"

            /** The file could not be read. [detail] carries what went wrong where the system said. */
            const val UNREADABLE: String = "unreadable"

            /** The image is not a size the provider takes. */
            const val WRONG_SIZE: String = "wrong-size"

            /** The file is not an image the provider takes. */
            const val WRONG_FORMAT: String = "wrong-format"

            /** The account may not use a skin of that resolution. */
            const val HD_NOT_ALLOWED: String = "hd-not-allowed"

            /** The provider refused it, and [detail] is its own reason where it gave one. */
            const val REFUSED: String = "refused"
        }
    }
}
