package dev.hivens.worlds

import dev.hivens.nbt.Nbt
import dev.hivens.nbt.NbtCompound
import dev.hivens.nbt.NbtValue
import dev.hivens.worlds.api.Server
import org.slf4j.LoggerFactory
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.isRegularFile

/** The game's own server list in a pack's folder. */
internal object ServerList {
    private val log = LoggerFactory.getLogger(ServerList::class.java)

    /** The servers of the pack in [pack], in the list's order. Throws where there is a list and neither it nor the copy the game keeps can be read. */
    fun read(pack: Path): List<Server> {
        val files = listOf("servers.dat", "servers.dat_old").map(pack::resolve).filter { it.isRegularFile() }
        if (files.isEmpty()) return emptyList()
        var failure: IOException? = null
        for (file in files) {
            try {
                val root = Files.newInputStream(file).use { Nbt.read(it) }.value
                return root.list("servers")?.items.orEmpty().mapNotNull { (it as? NbtValue.Compound)?.value?.let(::server) }
            } catch (e: IOException) {
                log.warn("{} could not be read", file, e)
                if (failure == null) failure = e
            }
        }
        throw checkNotNull(failure)
    }

    private fun server(entry: NbtCompound): Server {
        val address = entry.string("ip").orEmpty()
        return Server(
            name = entry.string("name")?.takeIf { it.isNotBlank() } ?: address,
            address = address,
            icon = entry.string("icon")?.takeIf { it.isNotBlank() },
            direct = entry.byte("hidden")?.toInt() == 1,
        )
    }
}
