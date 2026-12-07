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
    /** What a manifest names this API by, and what a document names the module by to bring it in. */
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
     * 3.1: [SkinUploader] and [AccountAppearances], the two things an account service does that a module
     * used to do for itself. The upload was the engine's own class handed over by type, and how an
     * account looks was a page of that service's site parsed inside a module that draws. Why a cape is
     * permitted stays with the service: one of them gates it on leading a clan, and that word appears
     * nowhere here.
     */
    val VERSION: ApiVersion = ApiVersion(3, 1)
}
