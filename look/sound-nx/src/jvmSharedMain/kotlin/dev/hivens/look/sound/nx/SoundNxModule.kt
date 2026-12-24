package dev.hivens.look.sound.nx

import dev.hivens.look.manager.api.LookAnswers
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.manager.api.LookContext
import dev.hivens.look.manager.api.LookProvider
import dev.hivens.look.sound.api.Sound
import dev.hivens.look.sound.api.SoundAnswers
import dev.hivens.look.sound.api.SoundApi
import dev.hivens.sound.api.SoundApi as ClipsApi
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings

/** The nx family of the sound axis, [NxSounds]. It keeps nothing of the person's. */
object SoundNxModule : CompiledModule {
    const val ID: String = "nexira.look.sound.nx"

    /** The family it answers the sound axis as, which a pack names it by. */
    const val FAMILY: String = "nx"

    override val id: String = ID
    override val name: String = "sound.nx.name"
    override val strings: ModuleStrings = ModuleStrings.resources(SoundNxModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(LookApi.ID to LookApi.VERSION, SoundApi.ID to SoundApi.VERSION)

    // The clips it makes are the sound API's. Without what plays them nothing is heard.
    override val uses: Map<String, ApiVersion> = mapOf(ClipsApi.ID to ClipsApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(NxSoundProvider)
}

internal object NxSoundProvider : LookProvider<SoundAnswers> {
    override val axis: String = Sound.id
    override val family: String = SoundNxModule.FAMILY
    override val contract = SoundApi.VERSION
    override val label: String = "sound.nx.provider"

    override fun open(context: LookContext): LookAnswers<SoundAnswers> = LookAnswers.of(NxSounds.answers)
}
