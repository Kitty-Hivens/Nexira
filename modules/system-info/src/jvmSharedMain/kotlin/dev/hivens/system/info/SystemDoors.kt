package dev.hivens.system.info

import dev.hivens.clipboard.api.Clipboard
import dev.hivens.opener.api.Opener
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.command
import dev.hivens.system.api.SystemKeys
import dev.hivens.system.api.isWebAddress
import java.nio.file.Files
import java.nio.file.Paths
import java.util.ServiceLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory

/**
 * The commands of [SystemKeys], over whatever opens an address and holds the clipboard on this system ([Opener],
 * [Clipboard]). One nothing on the class path can do is not answered at all.
 */
internal class SystemDoors(
    private val opener: () -> Opener? = { Opener.found },
    /** Null where there is no clipboard. Only a copy makes it: a provider may ask for the window system as it is made. */
    private val clipboard: (() -> Clipboard?)? = { Clipboard.found }.takeIf { brought(Clipboard::class.java) },
) : KeyContribution {
    override val id: String = "system.doors"
    override val label: String = "System"

    override fun declare(keys: ModuleKeys) {
        opener()?.let { opener ->
            keys.command(SystemKeys.OpenUrl) {
                command { url: String -> if (isWebAddress(url)) opener.open(url) else log.warn("Refusing to open an address that is not http(s): {}", url.take(120)) }
            }
            if (opener.opensFiles) {
                keys.command(SystemKeys.OpenFolder) {
                    command { folder: String ->
                        val path = Paths.get(folder)
                        val _ = runCatching { Files.createDirectories(path) }
                        opener.open(path)
                    }
                }
                keys.command(SystemKeys.OpenFile) { command { file: String -> opener.open(Paths.get(file)) } }
            }
        }
        // The clipboard is the window system's, whose thread the main dispatcher is on every host.
        clipboard?.let { held ->
            keys.command(SystemKeys.CopyText) { app -> command { text: String -> app.coroutineScope.launch(Dispatchers.Main.immediate) { held()?.put(text) } } }
        }
    }

    private companion object {
        val log = LoggerFactory.getLogger("System")

        /** Whether a provider of [contract] is there, without making it. */
        fun brought(contract: Class<*>): Boolean = ServiceLoader.load(contract, contract.classLoader).iterator().hasNext()
    }
}
