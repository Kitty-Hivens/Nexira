package dev.hivens.look.shape.rounded

import dev.hivens.look.manager.api.LookAnswers
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.manager.api.LookContext
import dev.hivens.look.manager.api.LookProvider
import dev.hivens.look.shape.api.Shape
import dev.hivens.look.shape.api.ShapeAnswers
import dev.hivens.look.shape.api.ShapeApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.module.ApiVersion

/** The rounded shape provider as the application carries it: compiled in, and brought in by the look manager where it is chosen. */
object ShapeRoundedModule : CompiledModule {
    /** What a requirement names this module by. */
    const val ID: String = "nexira.look.shape.rounded"

    /** The family it answers the shape axis as, which a pack and the person's choice name it by. */
    const val FAMILY: String = "rounded"

    override val id: String = ID
    override val name: String = "shape.rounded.name"
    override val strings: ModuleStrings = ModuleStrings.resources(ShapeRoundedModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(LookApi.ID to LookApi.VERSION, ShapeApi.ID to ShapeApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(RoundedShapeProvider)
}

/** Answers with [roundedShapeAnswers], which depend on nothing the person chose, so the boot window is cut as the shell is. */
internal object RoundedShapeProvider : LookProvider<ShapeAnswers> {
    override val axis: String = Shape.id
    override val family: String = ShapeRoundedModule.FAMILY
    override val contract = ShapeApi.VERSION
    override val label: String = "shape.rounded.provider"

    override fun open(context: LookContext): LookAnswers<ShapeAnswers> = LookAnswers.of(roundedShapeAnswers())
}
