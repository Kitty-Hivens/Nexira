package dev.hivens.look.cursor.system

import androidx.compose.ui.input.pointer.PointerIcon
import dev.hivens.look.cursor.api.Cursor
import dev.hivens.look.cursor.api.CursorAnswers
import dev.hivens.look.cursor.api.CursorApi
import dev.hivens.look.cursor.api.CursorRole
import dev.hivens.look.manager.api.LookAnswers
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.manager.api.LookContext
import dev.hivens.look.manager.api.LookProvider
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.module.ApiVersion

/**
 * The system cursor provider as the application carries it: compiled in, and brought in by the look manager
 * where the person's choice names system for cursor, or a provider that stands on it. It answers the cursor
 * axis ([SystemCursorProvider]) and keeps nothing of the person's: the system's pointers are set in the
 * system.
 */
object CursorSystemModule : CompiledModule {
    /** What a requirement names this module by, and what a module that stands on it requires. */
    const val ID: String = "nexira.look.cursor.system"

    /** The family it answers the cursor axis as, which a pack names it by. */
    const val FAMILY: String = "system"

    override val id: String = ID
    override val name: String = "cursor.system.name"
    override val strings: ModuleStrings = ModuleStrings.resources(CursorSystemModule::class.java, ID)
    override val version: ApiVersion = ApiVersion(1, 0)
    override val requires: Map<String, ApiVersion> = mapOf(LookApi.ID to LookApi.VERSION, CursorApi.ID to CursorApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(SystemCursorProvider)
}

/**
 * The system family of the cursor axis. What is pressed is under the arrow, as in every native interface.
 * Every other role is asked of the system by what it MEANS, so what appears is drawn from the person's own
 * cursor theme and no pointer is swapped for a picture of ours. Which glyph a meaning is, and what stands in
 * where the windowing system has none, belongs to the host's cursor provider and is not decided here.
 */
internal object SystemCursorProvider : LookProvider<CursorAnswers> {
    override val axis: String = Cursor.id
    override val family: String = CursorSystemModule.FAMILY
    override val contract = CursorApi.VERSION
    override val label: String = "cursor.system.provider"

    override fun open(context: LookContext): LookAnswers<CursorAnswers> = LookAnswers.of(ANSWERS)

    val ANSWERS: CursorAnswers = CursorAnswers.build { pointer = { role -> held.pointer(role) } }

    private val held: SystemPointers by lazy { systemPointers() }
}

/** What the system has for the roles of the cursor axis. */
internal interface SystemPointers {
    /**
     * The system's pointer for [role], the same instance on every ask, null where this platform has nothing to ask
     * for at all. Not null for a role whose picture the windowing system happens to lack: that one is still asked for,
     * and standing something in for it is the host provider's job.
     */
    fun pointer(role: CursorRole): PointerIcon?
}

/** The pointers of the system the launcher runs on. */
internal expect fun systemPointers(): SystemPointers
