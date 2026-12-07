package dev.hivens.auth.smartycraft

import dev.hivens.files.readUtf8
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import org.slf4j.LoggerFactory
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path

/**
 * Where the bridge answers, and the addresses of its calls.
 *
 * Every field defaults to the service we run, so an install with no configuration behaves like the
 * baseline. The overrides are for a second machine, a staging one, or an operator in a region that
 * blocks ours:
 *
 * 1. `<dataDir>/server-config.json`, this class serialized. The file name is what is on disk on
 *    every install already and cannot change.
 * 2. the system property `nexira.conduit.baseurl`, which overrides the base alone.
 *
 * Reading a resolved value needs no opt-in. Only the override paths are guarded, since an override
 * bypasses what was validated at build time.
 */
@Serializable
data class BridgeConfig(
    /** Origin of the bridge, no trailing slash. Every address below appends a path to it. */
    val baseUrl: String = DEFAULT_BASE_URL,

    /** Connect timeout for every client variant the launcher builds. */
    val connectTimeoutMs: Long = DEFAULT_CONNECT_TIMEOUT_MS,

    /** Read timeout, same override path as [connectTimeoutMs]. */
    val readTimeoutMs: Long = DEFAULT_READ_TIMEOUT_MS,
) {
    /** Signing in. The one call that carries a password. */
    val sessionUrl: String get() = "$baseUrl/v1/session"

    /** The second factor, carrying the continuation the sign-in answered with. */
    val sessionCodeUrl: String get() = "$baseUrl/v1/session/code"

    /** The dashboard's news, which carries no identity and is the same for everybody. */
    val newsUrl: String get() = "$baseUrl/v1/news"

    /** Where a player stands and where their skin is, by name. */
    fun playerUrl(nick: String): String = "$baseUrl/v1/player/" + nick.encoded()

    /** A skin or a cape, by the part of the player it replaces. */
    fun pictureUrl(cape: Boolean): String = "$baseUrl/v1/player/" + if (cape) "cape" else "skin"

    /** Per-server client files for a pack installed the old way, carried on as bytes. */
    val clientFilesBase: String get() = "$baseUrl/launcher/clients"

    /**
     * The host a certificate the person let through is keyed by. Taken from [baseUrl]'s authority,
     * so an operator pointing the launcher at their own machine keys the bypass against that one.
     * Falls back to the default host when [baseUrl] is malformed, because a caller must never get
     * an empty match key.
     */
    val sslBypassHost: String get() =
        runCatching { URI(baseUrl).host }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: run { URI(DEFAULT_BASE_URL).host!! }

    /**
     * A name in a path. Their nicks are letters, digits and an underscore, so anything else is
     * escaped rather than trusted to survive a path, and a name is never pasted in raw.
     */
    private fun String.encoded(): String = buildString {
        for (byte in toByteArray(Charsets.UTF_8)) {
            val char = byte.toInt().toChar()
            if (char.isLetterOrDigit() && char.code < 128 || char in "-_.~") append(char)
            else append('%').append("%02X".format(byte))
        }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://smartycraft-api-bridge.hivens.dev"
        const val DEFAULT_CONNECT_TIMEOUT_MS = 30_000L
        const val DEFAULT_READ_TIMEOUT_MS = 300_000L

        /** System-property name for the runtime base-URL override. */
        const val SYSTEM_PROP_BASE_URL = "nexira.conduit.baseurl"

        /** The file the configuration is read from, beside the launcher's own data. */
        const val CONFIG_FILE_NAME = "server-config.json"

        /** The effective configuration, with the system property applied on top of what was read. */
        @ExperimentalConduitOverride
        fun resolve(loaded: BridgeConfig = BridgeConfig()): BridgeConfig {
            val override = System.getProperty(SYSTEM_PROP_BASE_URL)?.takeIf { it.isNotBlank() }
                ?: return loaded
            return loaded.copy(baseUrl = override.trimEnd('/'))
        }
    }
}

/**
 * Reads [BridgeConfig] from `<dataDir>/server-config.json` where there is one, and from the
 * defaults where there is not. A file somebody hand-edited wrong is a warning and the defaults,
 * never a launcher that will not start.
 */
class BridgeConfigLoader(
    private val json: kotlinx.serialization.json.Json,
) {
    private val logger = LoggerFactory.getLogger(BridgeConfigLoader::class.java)

    @OptIn(ExperimentalConduitOverride::class)
    fun load(dataDir: Path): BridgeConfig {
        val file = dataDir.resolve(BridgeConfig.CONFIG_FILE_NAME)
        val loaded = if (Files.exists(file)) {
            try {
                json.decodeFromString(BridgeConfig.serializer(), readUtf8(file))
            } catch (e: SerializationException) {
                logger.warn("Could not parse {}: {}, using the defaults", file, e.message)
                BridgeConfig()
            } catch (e: Exception) {
                logger.warn("Could not read {}: {}, using the defaults", file, e.message)
                BridgeConfig()
            }
        } else {
            BridgeConfig()
        }
        val resolved = BridgeConfig.resolve(loaded)
        if (resolved.baseUrl != BridgeConfig.DEFAULT_BASE_URL) {
            logger.info(
                "Using a bridge other than the default: {} (the default would be {})",
                resolved.baseUrl,
                BridgeConfig.DEFAULT_BASE_URL,
            )
        }
        return resolved
    }
}
