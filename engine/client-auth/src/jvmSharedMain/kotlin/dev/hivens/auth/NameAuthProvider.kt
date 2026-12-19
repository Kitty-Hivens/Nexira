package dev.hivens.auth

/**
 * A provider a name is enough for: it proves nothing about who the person is, and no service stands behind it. Its
 * session is an offline one ([SessionData.offline]) with no token in it.
 *
 * Found in [AuthProviderRegistry] by this type and never by its id. An assembly may carry none, and then nobody plays
 * under a name alone. A launch that goes without a token is not this: a session of any provider is launched so.
 */
interface NameAuthProvider : AuthProvider {
    /** The session of somebody who calls themselves [name]. Asks nobody, so it answers at once. */
    fun named(name: String): SessionData

    override suspend fun login(username: String, password: String, serverId: String): SessionData = named(username)

    override suspend fun completeTwoFactor(
        username: String,
        password: String,
        serverId: String,
        continuation: String,
        code: String,
    ): SessionData = throw UnsupportedOperationException("a name has no second factor")
}
