package dev.hivens.look.type.nx

import dev.hivens.look.manager.api.LookAnswers
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.manager.api.LookContext
import dev.hivens.look.manager.api.LookProvider
import dev.hivens.look.type.api.Type
import dev.hivens.look.type.api.TypeAnswers
import dev.hivens.look.type.api.TypeApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.module.ApiVersion

/**
 * The nx type provider as the application carries it: compiled in, and brought in by the look
 * manager where the person's choice names nx for type. It answers the type axis
 * ([NxTypeProvider]) and keeps nothing of the person's: nx's faces have no setting.
 */
object TypeNxModule : CompiledModule {
    /** What a requirement names this module by. */
    const val ID: String = "nexira.look.type.nx"

    /** The family it answers the type axis as, which a pack names it by. */
    const val FAMILY: String = "nx"

    override val id: String = ID
    override val name: String = "type.nx.name"
    override val strings: ModuleStrings = ModuleStrings.resources(TypeNxModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(LookApi.ID to LookApi.VERSION, TypeApi.ID to TypeApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(NxTypeProvider)
}

/**
 * The nx family of the type axis: nx's faces ([nxTypeAnswers]). They
 * depend on nothing the person chose, so the window drawn before the host is up gets the same
 * answers as the shell, and they never change while open. The faces are read as it is opened, off the
 * thread that draws.
 */
internal object NxTypeProvider : LookProvider<TypeAnswers> {
    override val axis: String = Type.id
    override val family: String = TypeNxModule.FAMILY
    override val contract = TypeApi.VERSION
    override val label: String = "type.nx.provider"

    override fun open(context: LookContext): LookAnswers<TypeAnswers> {
        readFaces()
        return LookAnswers.of(nxTypeAnswers())
    }
}
