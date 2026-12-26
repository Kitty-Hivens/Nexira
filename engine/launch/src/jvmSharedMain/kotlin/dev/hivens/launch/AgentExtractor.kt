package dev.hivens.launch

import dev.hivens.accounts.provider.api.GameAgent
import dev.hivens.files.AtomicFiles
import dev.hivens.transfer.DigestAlgorithm
import dev.hivens.transfer.of
import org.slf4j.LoggerFactory
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path

/**
 * Makes `-javaagent` jars available on disk so the launcher can pass
 * `-javaagent:<path>` to the game JVM: the launcher's own profiler and what the
 * provider of a session brings. Each jar ships as an opaque resource (bundled by
 * the build, never on the compile classpath) and is extracted once to
 * `<dataDir>/runtime/`.
 *
 * The on-disk name carries a short content hash, so a launcher update that
 * changes an agent re-extracts under a new name instead of silently reusing the
 * stale jar. Returns null when the resource isn't bundled (e.g. a dev run before
 * the build wiring lands) -- the caller then launches without the agent rather
 * than failing.
 */
class AgentExtractor(private val dataDir: Path) {

    private val log = LoggerFactory.getLogger(AgentExtractor::class.java)

    /** Heap-profiler agent for adaptive memory; null if not bundled / extraction fails. */
    fun ensureProfilerAgent(): Path? = extract("profiler-agent") { javaClass.getResourceAsStream(PROFILER_RESOURCE) }

    /** An agent the provider of a session brings, or null where the build carries none or it could not be unpacked. */
    fun ensure(agent: GameAgent): Path? = extract(agent.name, agent.open)

    private fun extract(namePrefix: String, open: () -> InputStream?): Path? {
        val bytes = open()?.use { it.readBytes() }
            ?: run {
                log.warn("Agent {} is not in this build, launching without it", namePrefix)
                return null
            }
        val target = dataDir.resolve(DIRECTORY).resolve("$namePrefix-${shortHash(bytes)}.jar")
        // Content, not length. The name carries a hash of the bundled bytes, but
        // matching it against the file's SIZE let anything of the right length pass
        // as the agent -- and a jar is a zip, so padding one to an exact byte count
        // is a comment field. The launcher would then hand `-javaagent:` a stranger's
        // code and the game a session token. Re-reading the file costs a few hundred
        // KB per launch; the alternative is trusting an attacker-writable path.
        val expected = DigestAlgorithm.SHA256.of(bytes)
        if (Files.exists(target) && runCatching { DigestAlgorithm.SHA256.of(target) }.getOrNull() == expected) {
            return target
        }
        return try {
            AtomicFiles.writeBytes(target, bytes)
            target
        } catch (e: Exception) {
            log.error("Failed to extract agent to {}; launching without it", target, e)
            null
        }
    }

    private fun shortHash(bytes: ByteArray): String = DigestAlgorithm.SHA256.of(bytes).substring(0, 12)

    companion object {
        /** Where under the data directory the agents are unpacked to. This is what unpacks them. */
        const val DIRECTORY = "runtime"

        const val PROFILER_RESOURCE = "/runtime/profiler-agent.jar"
    }
}
