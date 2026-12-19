package dev.hivens.launcher.network

import kotlinx.serialization.Serializable

/**
 * Microsoft (MSA) OAuth configuration: which application the sign-in goes out as.
 *
 * [clientId] is the Azure AD application id of a PUBLIC client with the device-code grant ("Allow public client flows")
 * enabled. Such an id is not a secret. The launcher's own is the default, and a blank one switches Microsoft off: no
 * provider is registered and nothing offers it.
 *
 * Microsoft lets only applications it has approved into the Minecraft services, and the launcher's own is not approved
 * yet: everything up to the last step works, and that one answers `Invalid app registration`.
 *
 * Another id is set by:
 * 1. Config file `<dataDir>/msa-config.json` (this data class serialized, partial files merge with the defaults).
 * 2. System property [SYSTEM_PROP_CLIENT_ID] or env [ENV_CLIENT_ID], over the file.
 */
@Serializable
data class MsaConfig(
    /** Azure AD public-client application id. Blank disables Microsoft sign-in. */
    val clientId: String = OWN_CLIENT_ID,
) {
    /** True once a client id is configured -- the single gate for all MSA wiring. */
    val enabled: Boolean get() = clientId.isNotBlank()

    companion object {
        /** This launcher's own registration. */
        const val OWN_CLIENT_ID = "178f018d-f118-49bd-ae31-eb22ef309f39"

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
