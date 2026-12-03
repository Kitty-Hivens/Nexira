package dev.hivens.village

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.hivens.background.api.BackgroundApi
import dev.hivens.background.api.BackgroundFrame
import dev.hivens.background.api.BackgroundSource
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.model.ApiVersion
import java.time.LocalDateTime

/**
 * The village as the application carries it: compiled in, brought in by a document that names [ID], bringing one
 * background source, the launcher's default.
 */
object VillageModule : CompiledModule {
    const val ID: String = "nexira.village"

    override val id: String = ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(VillageModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(BackgroundApi.ID to BackgroundApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(VillageSource)

    private const val NAME = "village.name"
}

/** A village at dusk, lit by a sun and a moon that keep the local time, in winter dress from December to February. */
object VillageSource : BackgroundSource {
    override val id: String = "village"
    override val label: String = "village.name"

    /** The scene behind and the layer in front share one world. One window draws the village at a time. */
    private val stage = Stage()

    /** The moment the village is lit for: the local clock, unless a host sets its own. */
    var clock: () -> LocalDateTime = LocalDateTime::now

    @Composable
    override fun Draw(frame: BackgroundFrame, modifier: Modifier) = VillageScene(frame, modifier, stage) { clock() }

    @Composable
    override fun DrawOver(frame: BackgroundFrame, modifier: Modifier) = VillageOverlay(modifier, stage)
}
