package dev.hivens.loader.cleanroom

import dev.hivens.launch.api.LaunchApi
import dev.hivens.launch.api.loader.LoaderContribution
import dev.hivens.launch.api.loader.LoaderResolver
import dev.hivens.launch.api.loader.LoaderSetup
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.services.LevelServices

/**
 * Cleanroom as the application carries it: compiled in, and brought in by a document that names [ID] like any jar
 * would be. A document that does not name it has no Cleanroom, and a pack asking for one is refused by name.
 */
object CleanroomModule : CompiledModule {
    const val ID: String = "nexira.loader.cleanroom"

    override val id: String = ID
    override val name: String = "loader.cleanroom.name"
    override val strings: ModuleStrings = ModuleStrings.resources(CleanroomModule::class.java, ID)

    /** The loader contract it answers, without which there is nothing for it to be brought in for. */
    override val requires: Map<String, ApiVersion> = mapOf(LaunchApi.ID to LaunchApi.VERSION)

    override val contributions: List<ModuleContribution> = listOf(CleanroomLoader)
}

/** Cleanroom, which modernises Minecraft 1.12.2 onto LWJGL3 and a current Java. */
internal object CleanroomLoader : LoaderContribution {
    override val id: String = "cleanroom"
    override val label: String = "Cleanroom"
    override val loader: String = "cleanroom"

    /** Its builds are on its release page, which a launch does not read, so a pack names the one it wants. */
    override val needsVersion: Boolean = true

    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver = CleanroomResolver(setup)
}
