package dev.hivens.auth.microsoft

import kotlinx.serialization.Serializable

/**
 * Microsoft (MSA) OAuth configuration: which application the sign-in goes out as.
 *
 * [clientId] is the id of a public client, which is no secret. With a blank one there is no provider.
 *
 * Microsoft lets only the applications it has approved into the Minecraft services, and answers the last step of any
 * other with `Invalid app registration`. The default is the application of Minecraft's own launcher, which is in by
 * itself. Modrinth App and others sign in as it too.
 *
 * Another id is set by:
 * 1. Config file `<dataDir>/msa-config.json` (this data class serialized, partial files merge with the defaults).
 * 2. System property [SYSTEM_PROP_CLIENT_ID] or env [ENV_CLIENT_ID], over the file.
 */
@Serializable
data class MsaConfig(
    /** An Azure application with the device-code grant, or one from before Azure, see [MsaFlow]. Blank disables Microsoft sign-in. */
    val clientId: String = MINECRAFT_CLIENT_ID,
) {
    /** Whether there is an id to sign in with. */
    val enabled: Boolean get() = clientId.isNotBlank()

    companion object {
        /** The application of Minecraft's own launcher. */
        const val MINECRAFT_CLIENT_ID = "00000000402b5328"

        const val SYSTEM_PROP_CLIENT_ID = "nexira.msa.clientId"
        const val ENV_CLIENT_ID = "NEXIRA_MSA_CLIENT_ID"

        /** Apply the sysprop/env client-id override on top of a parsed-from-file value. */
        fun resolve(loaded: MsaConfig = MsaConfig()): MsaConfig {
            val override = System.getProperty(SYSTEM_PROP_CLIENT_ID)?.takeIf { it.isNotBlank() }
                ?: System.getenv(ENV_CLIENT_ID)?.takeIf { it.isNotBlank() }
                ?: return loaded
            return loaded.copy(clientId = override.trim())
        }
    }
}
