package hivens.look.sound.api

import hivens.look.manager.api.LookApi
import hivens.widget.api.CompiledModule
import hivens.widget.api.ModuleContribution
import hivens.widget.api.ModuleStrings
import hivens.widget.model.ApiVersion

/**
 * The sound axis's API: what a module compiles against to ask the sound of what happens under the person's hand
 * ([Sound], [rememberSound]) and to answer it ([SoundAnswers]) as a provider of that axis.
 *
 * A module built against it names [ID] and the version it was built against in its manifest, and the loader refuses
 * it where this launcher carries a version that does not serve that one.
 */
object SoundApi {
    /** What a manifest names this API by. */
    const val ID: String = "nexira.look.sound"

    /** The id of the axis [Sound], which a pack, the person's choice and a provider name it by. */
    const val AXIS: String = "sound"

    /**
     * The version of this API and of the axis's contract. A minor step only adds a role. A major step removes or
     * changes one.
     *
     * A module build stamps its manifest from the `nexira.lookSoundApi` Gradle property, which a test holds equal to
     * this.
     *
     * 1.1: [SoundRole.Step], a value moved one step of many.
     */
    val VERSION: ApiVersion = ApiVersion(1, 1)
}

/**
 * The sound axis as the application carries it: compiled in, and read by the look manager whether a document names
 * it or not. It brings the axis [Sound] and nothing else: no keys, no settings, no provider. Which provider answers it
 * is the manager's to pick.
 */
object SoundModule : CompiledModule {
    override val id: String = SoundApi.ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(SoundModule::class.java, SoundApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(SoundApi.ID to SoundApi.VERSION)

    // The API's own object lives in the API artifact's package, so the package is read off it.
    override val apiPackages: Map<String, Set<String>> = mapOf(SoundApi.ID to setOf(SoundApi::class.java.name.substringBeforeLast('.')))
    override val requires: Map<String, ApiVersion> = mapOf(LookApi.ID to LookApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(Sound)

    internal const val NAME = "sound.name"
}
