package dev.hivens.launcher.launch

import dev.hivens.core.data.FileManifest
import java.nio.file.Path

/**
 * The patched authlib for a bound join, where one can be had.
 *
 * A launch bound to a game server needs the server's own authlib rather than the vanilla one, which sends the join
 * to Mojang and is refused. Where the jar comes from is that server's business: for SmartyCraft it is taken from the
 * session's own [fileManifest], which is its client distribution. The launch asks for it by server id and points the
 * classpath entry at whatever comes back.
 *
 * A contract rather than the swapper itself, so starting a game does not name one server's distribution. Null where
 * the jar could not be had, which the caller turns into a refused launch when the swap is the chosen mechanism: the
 * vanilla authlib would be a guaranteed rejection.
 */
fun interface PatchedAuthlib {
    suspend fun forServer(serverId: String, fileManifest: FileManifest?): Path?
}

/**
 * What the content of an instance is missing, in lines a console can show.
 *
 * Read before a spawn and never acted on: the loader refuses such a pack minutes later with a crash that names the
 * mod only in its own report, if at all. Whoever reads the mods writes the sentence, because the sentence is about
 * mods rather than about launching, and a launch that knew how to phrase it would also have to know what a mod's
 * requirement looks like.
 *
 * Answers an empty list where nothing is wrong, and may throw: a folder that cannot be read is no reason to refuse
 * the launch, and the caller logs it and goes on.
 */
fun interface ContentAdvisory {
    suspend fun warnings(clientDir: Path, loader: String): List<String>
}
