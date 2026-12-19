package dev.hivens.launcher.network

import dev.hivens.files.readUtf8
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path

/**
 * Loads [MsaConfig] from `<dataDir>/msa-config.json` if present, else defaults
 * (the launcher's own client id). A file with the id alone is read as well. Applies the sysprop/env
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

    fun load(dataDir: Path): MsaConfig {
        val file = dataDir.resolve(CONFIG_FILE_NAME)
        val loaded = if (Files.exists(file)) {
            try {
                val text = readUtf8(file).trim()
                // An id with nothing round it says what is meant as well as the JSON does.
                if (BARE_ID.matches(text)) MsaConfig(text) else json.decodeFromString(MsaConfig.serializer(), text)
            } catch (e: SerializationException) {
                logger.warn("Could not parse {}: {} -- the launcher's own client id is used", file, e.message)
                MsaConfig()
            } catch (e: Exception) {
                logger.warn("Could not read {}: {} -- the launcher's own client id is used", file, e.message)
                MsaConfig()
            }
        } else {
            MsaConfig()
        }
        val resolved = MsaConfig.resolve(loaded)
        if (resolved.enabled) {
            logger.info("Microsoft sign-in goes out as {}", if (resolved.clientId == MsaConfig.OWN_CLIENT_ID) "the launcher itself" else "another client id")
        }
        return resolved
    }

    companion object {
        const val CONFIG_FILE_NAME = "msa-config.json"

        private val BARE_ID = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")
    }
}
