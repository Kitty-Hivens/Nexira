package dev.hivens.accounts.api

import dev.hivens.module.ApiVersion

/**
 * The accounts module's API: what another module compiles against to read and fire
 * the keys in [AccountKeys].
 *
 * A module built against it names [ID] and the version it was built against in its
 * manifest, and the loader refuses it where this launcher carries a version that
 * does not serve that one (see [ApiVersion.serves]).
 */
object AccountsApi {
    /** What a manifest names this API by, and what a requirement names the module by. */
    const val ID: String = "nexira.accounts"

    /**
     * The version of this API. A minor step only adds. A major step removes or
     * changes a key or a value type, which also covers a new case of a sealed value,
     * since a module that matched on the old ones has no branch for it.
     *
     * The module builds stamp their manifests from the `nexira.accountsApi` Gradle
     * property, which a test holds equal to this.
     *
     * 1.1: `outcomeOf`, how an upload asked of [AccountKeys.UploadSkin] ended, waited for on [AccountKeys.SkinUploads].
     *
     * 1.2: the window's sign-out question, [AccountKeys.SignOutAsked], [AccountKeys.AskSignOut] and
     * [AccountKeys.AnswerSignOut].
     *
     * 2.0: the API moved into the package dev.hivens, beside the domain the project has.
     *
     * 3.0: an upload that was not taken says why in a word rather than in a sentence
     * ([SkinUploadStatus.Failed.code], with the provider's own reason beside it in
     * [SkinUploadStatus.Failed.detail]). Whoever shows one says it in the reader's language, which the
     * sentence it replaced could not be: it arrived in English from the launcher's own innards.
     *
     * 3.1: [AccountKeys.PlayAs], which account of a provider is its active one, named by [AccountRef].
     *
     * 4.0: [SkinUpload.slim], the arms a skin is drawn for, and [AccountKeys.ChooseCape], a cape the service gave
     * rather than one a person brings.
     *
     * 5.0: [AccountView] has no balance and no clan. They are SmartyCraft's alone and have an API of their own,
     * `nexira.smartycraft`.
     *
     * 5.1: [AccountKeys.ShowAccounts].
     *
     * 6.0: [SecondFactorQuestion.error] is a [SignInError] rather than the provider's sentence, and a refused sign-in
     * has a code for each reason a person can act on, [SignInError.WRONG_PASSWORD] among them. No provider is named: a
     * sign-in is a command per kind, [AccountKeys.SignInPassword] and [AccountKeys.SignInDeviceCode], with the provider's
     * key in its value. [AccountAppearances] is how an account looks, asked of its service.
     * [AccountKeys.KeptInFile]. [AccountKeys.ShowSignIn] shows the sign-in with one provider, and [ProviderView.licensed]
     * with [toPlayWith] says which one a game needs. Which provider fronts the launcher is no choice of its own any more, and its two keys are
     * gone: [AccountKeys.PlayAs] says who plays.
     *
     * 7.0: nobody is signed in under a name alone. `SignInOffline`, the `offline` key and kind and `SessionView.offline` are
     * gone. A game is started offline as an account, which is the launch's to say.
     */
    val VERSION: ApiVersion = ApiVersion(7, 0)
}
