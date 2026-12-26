package dev.hivens.look.motion.nx

import dev.hivens.look.manager.api.LookAnswers
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.manager.api.LookContext
import dev.hivens.look.manager.api.LookProvider
import dev.hivens.look.motion.api.Motion
import dev.hivens.look.motion.api.MotionAnswers
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.module.ApiVersion

/**
 * The nx motion provider as the application carries it: compiled in, and brought in by the look
 * manager where the person's choice names nx for motion. It answers the motion axis
 * ([NxMotionProvider]) and has no settings.
 */
object MotionNxModule : CompiledModule {
    /** What a requirement names this module by. */
    const val ID: String = "nexira.look.motion.nx"

    /** The family it answers the motion axis as, which a pack names it by. */
    const val FAMILY: String = "nx"

    override val id: String = ID
    override val name: String = "motion.nx.name"
    override val strings: ModuleStrings = ModuleStrings.resources(MotionNxModule::class.java, ID)
    override val version: ApiVersion = ApiVersion(1, 0)
    override val uses: Map<String, ApiVersion> = mapOf(LookApi.ID to LookApi.VERSION, MotionApi.ID to MotionApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(NxMotionProvider)
}

/** The nx family of the motion axis: nx's durations and curves ([nxMotionAnswers]), the same before the host is up and after. */
internal object NxMotionProvider : LookProvider<MotionAnswers> {
    override val axis: String = Motion.id
    override val family: String = MotionNxModule.FAMILY
    override val contract = MotionApi.VERSION
    override val label: String = "motion.nx.provider"

    override fun open(context: LookContext): LookAnswers<MotionAnswers> = LookAnswers.of(nxMotionAnswers())
}
