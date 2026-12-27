package dev.hivens.accounts.api

import dev.hivens.scope.CommandKey
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.SourceKey

/**
 * Every key the accounts module answers: the id as a constant, for `needs` and for
 * the document, and the typed key a widget reads or fires.
 *
 * All of them but the sign-out question, [ShowAccounts] and [ShowSignIn] live at the app level, because the
 * accounts are the app's: two windows show one session. Those live at the window level, the
 * window they were asked in. They exist only where the build carries the accounts module,
 * and a widget that needs one stands misplaced anywhere else.
 *
 * Nothing here carries a secret. A session reads as a [SessionView], an account as an
 * [AccountView], and a sign-in hands its password to the module, which never hands
 * it back.
 *
 * Commands are fire-and-forget. What came of one is read from a source: a sign-in
 * from [SignIns] and [Session], a sign-out from [Session], a skin upload from
 * [SkinUploads].
 */
object AccountKeys {
    /** The key of a name with no provider behind it. Every other key is its provider's own, listed in [Providers]. */
    const val OFFLINE: String = "offline"

    const val SESSION_ID: String = "app.state"
    const val ACCOUNTS_ID: String = "accounts.list"
    const val PROVIDERS_ID: String = "accounts.providers"
    const val REMEMBER_ID: String = "accounts.remember"
    const val KEPT_IN_FILE_ID: String = "accounts.remember.inFile"
    const val SIGN_INS_ID: String = "accounts.signIns"
    const val SECOND_FACTOR_ID: String = "accounts.secondFactor"
    const val SKIN_UPLOADS_ID: String = "accounts.skin.uploads"
    const val REMOVALS_ID: String = "accounts.removals"

    const val SIGN_IN_PASSWORD_ID: String = "auth.signIn.password"
    const val SIGN_IN_DEVICE_CODE_ID: String = "auth.signIn.deviceCode"
    const val SIGN_IN_OFFLINE_ID: String = "auth.signIn.$OFFLINE"
    const val SIGN_IN_CODE_ID: String = "auth.signIn.code"
    const val CANCEL_SIGN_IN_ID: String = "auth.signIn.cancel"
    const val SIGN_OUT_ID: String = "auth.signOut"
    const val REMOVE_ACCOUNT_ID: String = "accounts.remove"
    const val PLAY_AS_ID: String = "accounts.playAs"
    const val SET_REMEMBER_ID: String = "accounts.remember.set"
    const val ANSWER_SECOND_FACTOR_ID: String = "accounts.secondFactor.answer"
    const val DISMISS_SECOND_FACTOR_ID: String = "accounts.secondFactor.dismiss"
    const val UPLOAD_SKIN_ID: String = "accounts.skin.upload"
    const val CHOOSE_CAPE_ID: String = "accounts.cape.choose"
    const val SIGN_OUT_ASKED_ID: String = "accounts.signOut.asked"
    const val ASK_SIGN_OUT_ID: String = "accounts.signOut.ask"
    const val ANSWER_SIGN_OUT_ID: String = "accounts.signOut.answer"
    const val SHOW_ACCOUNTS_ID: String = "accounts.show"
    const val SHOW_SIGN_IN_ID: String = "accounts.show.signIn"

    /** Who the launcher is signed in as, that nobody is, or that startup is still finding out. */
    val Session: SourceKey<SessionState> = SourceKey(SESSION_ID)

    /**
     * Every stored account, in the order the store keeps them, or null until the store
     * has first answered, so a reader does not offer to sign in an account that is
     * signed in. An offline identity is not an account. A provider may have several
     * here and has one active, the first of its own: the one a launch, an upload or
     * [RemoveAccount] means where it names the provider alone. [PlayAs] changes it, and so
     * does a sign-in that is kept. Once it is removed, the one that was active before it is again.
     */
    val Accounts: SourceKey<List<AccountView>?> = SourceKey(ACCOUNTS_ID)

    /** The providers a person can sign in with in this build, offline included. */
    val Providers: SourceKey<List<ProviderView>> = SourceKey(PROVIDERS_ID)

    /** Whether a sign-in keeps its account for the next start, as the person last chose. Changed through [SetRemember]. */
    val Remember: SourceKey<Boolean> = SourceKey(REMEMBER_ID)

    /**
     * Whether what a sign-in keeps, a password or a token, goes to an encrypted file of the launcher's, which another
     * program of the person's could open, because no keyring of the system is in use. False until that is known. Say so
     * wherever a sign-in is offered that is going to be kept.
     */
    val KeptInFile: SourceKey<Boolean> = SourceKey(KEPT_IN_FILE_ID)

    /** The sign-ins under way or failed, by provider key. A provider with none is absent. */
    val SignIns: SourceKey<Map<String, SignInFlow>> = SourceKey(SIGN_INS_ID)

    /**
     * A launch waiting on a second factor, or null when none is. Answered through
     * [AnswerSecondFactor], given up through [DismissSecondFactor].
     */
    val SecondFactor: SourceKey<SecondFactorQuestion?> = SourceKey(SECOND_FACTOR_ID)

    /** The latest skin upload to each account, by provider key. Started by [UploadSkin]. */
    val SkinUploads: SourceKey<Map<String, SkinUploadView>> = SourceKey(SKIN_UPLOADS_ID)

    /** The latest removal of each provider's account and how it ended, by provider key. Started by [RemoveAccount]. */
    val Removals: SourceKey<Map<String, RemovalView>> = SourceKey(REMOVALS_ID)

    /**
     * Signs in with a name and a password at a provider of [ProviderView.PASSWORD]. Its progress is in [SignIns], and at a
     * provider the build does not carry it fails as `unavailable`.
     */
    val SignInPassword: CommandKey<PasswordSignIn> = CommandKey(SIGN_IN_PASSWORD_ID)

    /** Starts a sign-in with a code at a provider of [ProviderView.DEVICE_CODE]. Its code and progress are in [SignIns]. */
    val SignInDeviceCode: CommandKey<DeviceCodeSignIn> = CommandKey(SIGN_IN_DEVICE_CODE_ID)

    /** Signs in offline under this name, and keeps the name for the next start. */
    val SignInOffline: CommandKey<String> = CommandKey(SIGN_IN_OFFLINE_ID)

    /** Answers the second factor a sign-in in [SignIns] stopped for. */
    val SignInCode: CommandKey<SignInCode> = CommandKey(SIGN_IN_CODE_ID)

    /** Stops the sign-in with the provider of this key and forgets how it ended. */
    val CancelSignIn: CommandKey<String> = CommandKey(CANCEL_SIGN_IN_ID)

    /**
     * Signs out of everything: every stored account, who fronts the launcher and the
     * offline name. At once, so whatever offers it asks the person first.
     */
    val SignOut: CommandKey<Unit> = CommandKey(SIGN_OUT_ID)

    /**
     * Removes one provider's active account, and moves the launcher to the face that is left.
     * For the last account whatever offers it asks for [SignOut] instead, and where
     * the store gives no face for the accounts left, the outcome in [Removals] says so
     * and the launcher stays as it was, for the offerer to ask the same question.
     */
    val RemoveAccount: CommandKey<AccountRemoval> = CommandKey(REMOVE_ACCOUNT_ID)

    /**
     * Plays as this account: it becomes its provider's active one, the provider fronts the launcher, and the launcher
     * signs in as it at once. The active accounts of other providers stay as they are.
     */
    val PlayAs: CommandKey<AccountRef> = CommandKey(PLAY_AS_ID)

    /** Says whether a sign-in keeps its account. Accounts already kept stay. */
    val SetRemember: CommandKey<Boolean> = CommandKey(SET_REMEMBER_ID)

    /** Answers the launch's second factor with this code. */
    val AnswerSecondFactor: CommandKey<String> = CommandKey(ANSWER_SECOND_FACTOR_ID)

    /** Gives the waiting launch up: it does not happen. */
    val DismissSecondFactor: CommandKey<Unit> = CommandKey(DISMISS_SECOND_FACTOR_ID)

    /** Puts a skin or a cape on an account. The outcome is in [SkinUploads]. */
    val UploadSkin: CommandKey<SkinUpload> = CommandKey(UPLOAD_SKIN_ID)

    /** Wears a cape the account's service gave it, or takes the worn one off. The outcome is in [SkinUploads], as an upload's is. */
    val ChooseCape: CommandKey<CapeChoice> = CommandKey(CHOOSE_CAPE_ID)

    /**
     * Whether a sign-out asked in this window waits for the person's answer. The question belongs to the window, not to
     * whatever asked it, which is often a part the answer takes away. It closes itself once nobody is signed in.
     */
    val SignOutAsked: SourceKey<Boolean> = SourceKey(SIGN_OUT_ASKED_ID, ScopeLevel.Window)

    /**
     * Asks, in this window, whether to sign out of everything, the way a part offers [SignOut]. Asking again while the
     * question is open changes nothing. Whatever draws the question reads [SignOutAsked] and answers [AnswerSignOut].
     */
    val AskSignOut: CommandKey<Unit> = CommandKey(ASK_SIGN_OUT_ID, ScopeLevel.Window)

    /** Answers this window's question: yes signs out as [SignOut] does, no leaves everything as it is. Either closes it. */
    val AnswerSignOut: CommandKey<Boolean> = CommandKey(ANSWER_SIGN_OUT_ID, ScopeLevel.Window)

    /**
     * Shows the accounts and the sign-in in this window, for a part that needs somebody signed in. Answered by whatever
     * draws them there for as long as it is drawn, so a caller with no answer leads the person another way.
     */
    val ShowAccounts: CommandKey<Unit> = CommandKey(SHOW_ACCOUNTS_ID, ScopeLevel.Window)

    /**
     * Shows the sign-in with the provider of this key in this window, for a part that needs an account of that one. Answered
     * as [ShowAccounts] is. [toPlayWith] finds the provider a game needs.
     */
    val ShowSignIn: CommandKey<String> = CommandKey(SHOW_SIGN_IN_ID, ScopeLevel.Window)
}
