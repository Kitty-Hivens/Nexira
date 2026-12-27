package dev.hivens.launch.runtime

import dev.hivens.launch.api.loader.MojangArguments
import dev.hivens.packs.api.LaunchTarget
import dev.hivens.packs.api.LaunchTargets
import dev.hivens.server.address.ServerAddress
import dev.hivens.server.address.ServerRecord
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/**
 * How one version of the game is told where to go as it starts.
 *
 * From 1.20 on its version file names an argument for a server and one for a world, each behind a feature of whatever
 * starts it. The versions before that name neither, and take `--server` and `--port` for as long as they start through the
 * game's own main class, which is since 1.6. What is older starts through another and takes nothing.
 */
class TargetArguments private constructor(
    private val server: List<String>,
    private val world: List<String>,
    private val hostAndPort: Boolean,
) {
    val targets: LaunchTargets get() = LaunchTargets(server = hostAndPort || server.isNotEmpty(), world = world.isNotEmpty())

    /**
     * What the game is called with to go to [target], nothing where this version has no way there or the address is none.
     *
     * An address goes to the newer versions as it is in the pack's list: they find the entry by that text and write a
     * second one where it differs. The older ones take a host and a port, and up to 1.16.5 connect to just that, so the
     * server is looked for with [standsAt] first, over the network, as the game does for its own list.
     */
    fun to(target: LaunchTarget, standsAt: (ServerAddress) -> ServerAddress = { ServerRecord.follow(it) }): List<String> = when (target) {
        is LaunchTarget.World -> world.map { it.replace(WORLD, target.folder) }
        is LaunchTarget.Server -> {
            val typed = ServerAddress.of(target.address)
            when {
                typed == null -> emptyList()
                server.isNotEmpty() -> server.map { it.replace(SERVER, target.address) }
                hostAndPort -> standsAt(typed).let { listOf("--server", it.written(), "--port", (it.port ?: ServerAddress.DEFAULT_PORT).toString()) }
                else -> emptyList()
            }
        }
    }

    companion object {
        private const val SERVER = $$"${quickPlayMultiplayer}"
        private const val WORLD = $$"${quickPlaySingleplayer}"

        fun of(version: MojangVersion): TargetArguments {
            val server = version.arguments.behind("is_quick_play_multiplayer")
            return TargetArguments(
                server = server,
                world = version.arguments.behind("is_quick_play_singleplayer"),
                hostAndPort = server.isEmpty() && version.mainClass == RuntimeProvisioner.VANILLA_MAIN_CLASS,
            )
        }

        /** The arguments of the game that stand behind [feature], with their placeholders. */
        private fun MojangArguments?.behind(feature: String): List<String> =
            this?.game.orEmpty().filterIsInstance<JsonObject>().firstOrNull { it.asksFor(feature) }?.get("value").tokens()

        private fun JsonObject.asksFor(feature: String): Boolean = (get("rules") as? JsonArray).orEmpty().any { rule ->
            (((rule as? JsonObject)?.get("features") as? JsonObject)?.get(feature) as? JsonPrimitive)?.booleanOrNull == true
        }

        private fun JsonElement?.tokens(): List<String> = when (this) {
            is JsonPrimitive -> listOfNotNull(contentOrNull)
            is JsonArray -> mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            else -> emptyList()
        }

        /** Forge up to 1.12.2 puts the port behind the host with a colon, so an IPv6 one is told in brackets, which every version reads. */
        private fun ServerAddress.written(): String = if (':' in host) "[$host]" else host
    }
}
