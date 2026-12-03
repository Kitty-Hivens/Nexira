package hivens.look.cursor

import hivens.look.manager.api.LookApi
import hivens.look.cursor.api.Cursor
import hivens.look.cursor.api.CursorApi
import hivens.widget.api.CompiledModule
import hivens.widget.api.ModuleContribution
import hivens.widget.api.ModuleStrings
import hivens.widget.model.ApiVersion

/**
 * The cursor axis as the application carries it: compiled in, and read by the look manager whether a
 * document names it or not. It brings the axis [Cursor] and nothing else: no keys, no settings, no
 * provider. Which provider answers it is the manager's to pick.
 */
object CursorModule : CompiledModule {
    override val id: String = CursorApi.ID
    override val name: String = Cursor.label
    override val strings: ModuleStrings = ModuleStrings.resources(CursorModule::class.java, CursorApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(CursorApi.ID to CursorApi.VERSION)

    // The API's own object lives in the API's package, so the package is read off it.
    override val apiPackages: Map<String, Set<String>> = mapOf(CursorApi.ID to setOf(CursorApi::class.java.name.substringBeforeLast('.')))
    override val requires: Map<String, ApiVersion> = mapOf(LookApi.ID to LookApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(Cursor)
}
