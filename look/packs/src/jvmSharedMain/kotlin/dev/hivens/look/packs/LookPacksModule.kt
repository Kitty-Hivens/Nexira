package dev.hivens.look.packs

import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.manager.api.LookPack
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.module.ApiVersion

/**
 * The packs that ship, as the application carries them: compiled in, and read by the look manager
 * whether a document names this module or not. Only a module compiled in may bring the default pack,
 * which is why it lives here and in no jar.
 */
object LookPacksModule : CompiledModule {
    const val ID: String = "nexira.look.packs"

    override val id: String = ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(LookPacksModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(LookApi.ID to LookApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(NexiraPack)

    private const val NAME = "packs.name"
}

/**
 * The default pack: Nexira's own look, the families every axis takes where the person chose no pack or
 * their pack names none for it. It names an axis only once that axis exists, so an axis added later
 * draws its base answers until its family is named here.
 */
object NexiraPack : LookPack {
    override val id: String = LookApi.DEFAULT_PACK
    override val label: String = "packs.nexira"

    // By id, as a pack knows no axis and no provider: every axis that exists, each answered by the nx family
    // but the corners, which are the rounded ones, and the icons, which are Google's.
    override val providers: Map<String, String> =
        listOf("colour", "motion", "stroke", "surface", "timing", "feedback", "type", "cursor").associateWith { "nx" } +
            mapOf("shape" to "rounded", "icon" to "google-rounded")
}
