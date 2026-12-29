package dev.hivens.auth.microsoft

import dev.hivens.files.readUtf8
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path

/**
 * Loads [MsaConfig] from its file if present, else defaults
 * (the application of Minecraft's own launcher). A file with the id alone is read as well. Applies the sysprop/env
 * client-id override via [MsaConfig.resolve].
 *
 * Malformed JSON -> log warn, use defaults: the launcher must not fail to start
 * because someone hand-edited the file wrong. Unknown extra fields are tolerated
 * by the lenient [Json].
 */
class MsaConfigLoader(
    private val json: Json,
) {
    private val logger = LoggerFactory.getLogger(MsaConfigLoader::class.java)

    fun load(file: Path?): MsaConfig {
        val loaded = if (file != null && Files.exists(file)) {
            try {
                val text = readUtf8(file).trim()
                // An id with nothing round it says what is meant as well as the JSON does.
                if (BARE_ID.matches(text)) MsaConfig(text) else json.decodeFromString(MsaConfig.serializer(), text)
            } catch (e: SerializationException) {
                logger.warn("Could not parse {}: {} -- the usual client id is used", file, e.message)
                MsaConfig()
            } catch (e: Exception) {
                logger.warn("Could not read {}: {} -- the usual client id is used", file, e.message)
                MsaConfig()
            }
        } else {
            MsaConfig()
        }
        val resolved = MsaConfig.resolve(loaded)
        if (resolved.enabled) {
            logger.info("Microsoft sign-in goes out as {}", if (resolved.clientId == MsaConfig.MINECRAFT_CLIENT_ID) "the launcher of Minecraft" else "the client id that was set")
        }
        return resolved
    }

    companion object {
        private val BARE_ID = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}|[0-9a-fA-F]{16}")
    }
}
