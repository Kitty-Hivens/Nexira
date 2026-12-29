package dev.hivens.worlds.api

import dev.hivens.module.ApiVersion
import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceKey
import dev.hivens.services.ScopeLevel
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/** The worlds API: the worlds and the servers of each installed pack ([WorldsKeys]), and the widget that shows them ([WorldsWidgets]). */
object WorldsApi {
    const val ID: String = "nexira.worlds"

    /**
     * A minor step only adds, a major step removes or changes. Equal to the `nexira.worldsApi` Gradle property.
     *
     * 1.1: how many play on a server and who ([WorldsKeys.Statuses]).
     */
    val VERSION: ApiVersion = ApiVersion(1, 1)
}

/** The keys of the worlds, at app level. */
object WorldsKeys {
    const val PACKS_ID: String = "worlds.packs"
    const val READ_ID: String = "worlds.read"
    const val STATUSES_ID: String = "worlds.servers.statuses"
    const val ASK_ID: String = "worlds.servers.ask"

    /**
     * What each pack holds, by pack id. A pack nobody asked about with [Read] is absent. One that was is read again when
     * its game ends, and leaves with the pack.
     */
    val Packs: SourceKey<Map<String, PackWorlds>> = SourceKey(PACKS_ID, ScopeLevel.App)

    /** Reads the pack with this id, again where it was read before. The answer lands in [Packs]. */
    val Read: CommandKey<String> = CommandKey(READ_ID, ScopeLevel.App)

    /** What the servers asked about with [Ask] answered last, by [Server.address]. One nobody asked about is absent. */
    val Statuses: SourceKey<Map<String, ServerStatus>> = SourceKey(STATUSES_ID, ScopeLevel.App)

    /**
     * Asks the servers of these addresses, over the network, what the game asks them for its own list. Fire it for what
     * is on screen and no more: each server learns that somebody at this address asked. One asked moments ago is left
     * alone, so a view may fire it as often as it likes. One still waiting its turn is dropped where the next question
     * does not name it, so an empty question, fired as the view goes, stops the rest.
     */
    val Ask: CommandKey<List<String>> = CommandKey(ASK_ID, ScopeLevel.App)
}

/** What one pack holds, the worlds and the servers apart: one of the two can fail alone. */
data class PackWorlds(
    /** The last played first. */
    val worlds: Shelf<World> = Shelf.Unread,
    /** In the order of the game's own list. */
    val servers: Shelf<Server> = Shelf.Unread,
)

/** Things read off the disk. */
sealed interface Shelf<out T> {
    data object Unread : Shelf<Nothing>

    /** They are there and could not be read. */
    data object Unreadable : Shelf<Nothing>

    /** Everything there was, which can be nothing. */
    data class Read<T>(val items: List<T>) : Shelf<T>
}

/** A world of the single player game. What its file does not say is null. */
data class World(
    /** The name of its folder, which is unlike that of any other world of the pack. */
    val folder: String,
    /** What the player called it, [folder] where nothing says. */
    val name: String,
    val lastPlayedEpochMillis: Long? = null,
    val mode: GameMode? = null,
    /** The game it was last saved by, as the game writes it: `1.21.1`, `24w14a`. */
    val gameVersion: String? = null,
    /** The path of its picture, null where it has none. */
    val icon: String? = null,
    /** False where neither its file nor the copy the game keeps of it could be read, and only the folder is known. */
    val readable: Boolean = true,
)

enum class GameMode { Survival, Creative, Adventure, Spectator }

/** An entry of the game's server list. */
data class Server(
    /** What the player called it, [address] where they did not. */
    val name: String,
    /** A host with an optional port, as it was typed. */
    val address: String,
    /** The picture the server sent last, a PNG in base64. */
    val icon: String? = null,
    /** The player joined it by its address without adding it to the list, so the game keeps it and does not show it. */
    val direct: Boolean = false,
)

/** What a server says of itself when it is asked. */
sealed interface ServerStatus {
    /** Asked for the first time, and not answered yet. */
    data object Asking : ServerStatus

    /** No answer: it is down, out of reach, there is none at the address, or it is older than 1.7 and speaks another protocol. */
    data object Silent : ServerStatus

    data class Online(
        /** Null where it does not say. */
        val players: Int?,
        /** How many it takes, as it says. */
        val most: Int,
        /** Some of those who play, where the server names any. Many name none, and a large one never names all. */
        val named: List<String>,
        val latencyMillis: Int,
    ) : ServerStatus
}

/** Widget kinds for the worlds, which a page places by kind. */
object WorldsWidgets {
    /** The worlds and the servers of one pack, with [PackWorldsProps]. */
    val Pack: WidgetKind = WidgetKind("worlds.pack")
}

/** Props of [WorldsWidgets.Pack]. */
@Serializable
data class PackWorldsProps(@PropLabel("widget.worlds.pack.id") val packId: String = "")

/** The widget instance [id] showing the pack [packId], for a page that draws it by kind in its own layout. */
fun packWorldsWidget(id: String, packId: String): WidgetInstance =
    WidgetInstance(WorldsWidgets.Pack, id, props = Json.encodeToJsonElement(PackWorldsProps.serializer(), PackWorldsProps(packId)).jsonObject)
