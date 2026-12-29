package dev.hivens.auth.microsoft

/**
 * How an application signs a person in: where it asks for the code and the token, for what, and how Xbox Live is told
 * whose token it is given.
 *
 * An application registered in Azure has a GUID and goes through `login.microsoftonline.com`. One from before that, and
 * Minecraft's own launcher is one, has sixteen hex digits and is known to `login.live.com` alone.
 */
internal enum class MsaFlow(
    val deviceCodeUrl: String,
    val tokenUrl: String,
    val scope: String,
    /** What stands before the token in the ticket for Xbox Live. */
    val ticketPrefix: String,
    /** What the request for a code takes beside the application and the scope. */
    val deviceCodeFields: List<Pair<String, String>> = emptyList(),
) {
    // The "consumers" authority is the tenant of personal accounts, which is what plays Minecraft.
    Azure(
        deviceCodeUrl = "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode",
        tokenUrl = "https://login.microsoftonline.com/consumers/oauth2/v2.0/token",
        scope = "XboxLive.signin offline_access",
        ticketPrefix = "d=",
    ),
    Live(
        deviceCodeUrl = "https://login.live.com/oauth20_connect.srf",
        tokenUrl = "https://login.live.com/oauth20_token.srf",
        scope = "service::user.auth.xboxlive.com::MBI_SSL",
        ticketPrefix = "t=",
        deviceCodeFields = listOf("response_type" to "device_code"),
    ),
    ;

    companion object {
        private val BEFORE_AZURE = Regex("[0-9a-fA-F]{16}")

        fun of(clientId: String): MsaFlow = if (BEFORE_AZURE.matches(clientId)) Live else Azure
    }
}
