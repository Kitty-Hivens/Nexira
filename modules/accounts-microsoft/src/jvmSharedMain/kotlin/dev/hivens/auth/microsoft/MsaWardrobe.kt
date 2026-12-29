package dev.hivens.auth.microsoft

import dev.hivens.accounts.api.SkinUploadStatus
import dev.hivens.accounts.api.AccountAppearance
import dev.hivens.accounts.api.AccountAppearances
import dev.hivens.accounts.api.AccountName
import dev.hivens.accounts.api.OwnedCape
import dev.hivens.accounts.api.Permitted
import dev.hivens.accounts.provider.api.SessionData
import dev.hivens.accounts.provider.api.SkinUploader
import dev.hivens.http.HttpClientProvider
import io.ktor.client.request.delete
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.io.File
import java.util.Base64

/**
 * How a Microsoft account looks in the game, and changing it.
 *
 * Two places answer. The profile of the Minecraft services says everything, the capes the account owns among it, and
 * only to the account itself, with its token. The session server says what is worn now to anybody, by uuid, which is
 * what is left where the token has run out. Both go over the strict channel, see [MsaAuthProvider].
 */
class MsaWardrobe(
    private val httpProvider: HttpClientProvider,
    /** The stored session of the account with this uuid, or null. */
    private val sessionOf: (uuid: String) -> SessionData?,
) : AccountAppearances, SkinUploader {

    private val log = LoggerFactory.getLogger(MsaWardrobe::class.java)
    private val json = Json { ignoreUnknownKeys = true }
    private val http get() = httpProvider.current

    override suspend fun of(account: AccountName, again: Boolean): AccountAppearance = try {
        sessionOf(account.uuid)?.let { own(it) } ?: public(account.uuid)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.debug("How {} looks could not be read: {}", account.name, e.message)
        AccountAppearance(capes = emptyList())
    }

    /** What the account is told of itself, or null where its token is not taken any more. */
    private suspend fun own(session: SessionData): AccountAppearance? {
        val answer = http.get(PROFILE) { signed(session) }
        if (!answer.status.isSuccess()) return null
        val profile = json.decodeFromString(Profile.serializer(), answer.bodyAsText())
        val capes = profile.capes.map { OwnedCape(it.id, it.alias.ifBlank { it.id }, it.url.secure(), it.state == ACTIVE) }
        val skin = profile.skins.firstOrNull { it.state == ACTIVE }?.url?.secure()
        return AccountAppearance(if (capes.isEmpty()) Permitted.No else Permitted.Yes, skin, bare = skin == null, capes = capes)
    }

    private suspend fun public(uuid: String): AccountAppearance {
        if (uuid.isBlank()) return AccountAppearance(capes = emptyList())
        val answer = http.get("$SESSION/${uuid.replace("-", "")}")
        if (!answer.status.isSuccess()) return AccountAppearance(capes = emptyList())
        val packed = json.decodeFromString(Public.serializer(), answer.bodyAsText()).properties.firstOrNull { it.name == "textures" }?.value
        val worn = packed?.let { json.decodeFromString(Worn.serializer(), Base64.getDecoder().decode(it).decodeToString()) }
        val skin = worn?.textures?.get("SKIN")?.url?.secure()
        // An account with no skin of its own is sent with no texture at all.
        return AccountAppearance(skinUrl = skin, bare = worn != null && skin == null, capes = emptyList())
    }

    override suspend fun upload(path: String, cape: Boolean, slim: Boolean, session: SessionData): SkinUploadStatus {
        // Their capes are given and never brought, see [chooseCape].
        if (cape) return SkinUploadStatus.Failed()
        val png = try {
            File(path).readBytes()
        } catch (e: Exception) {
            return SkinUploadStatus.Failed(SkinUploadStatus.Failed.UNREADABLE, e.message)
        }
        val form = MultiPartFormDataContent(
            formData {
                append("variant", if (slim) "slim" else "classic")
                append("file", png, Headers.build {
                    append(HttpHeaders.ContentType, "image/png")
                    append(HttpHeaders.ContentDisposition, "filename=\"skin.png\"")
                })
            },
        )
        return http.post("$PROFILE/skins") { signed(session); setBody(form) }.standing()
    }

    override suspend fun chooseCape(id: String?, session: SessionData): SkinUploadStatus =
        if (id == null) http.delete("$PROFILE/capes/active") { signed(session) }.standing()
        else http.put("$PROFILE/capes/active") {
            signed(session)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(Choice.serializer(), Choice(id)))
        }.standing()

    private fun io.ktor.client.request.HttpRequestBuilder.signed(session: SessionData) = header(HttpHeaders.Authorization, "Bearer ${session.accessToken}")

    private suspend fun HttpResponse.standing(): SkinUploadStatus = when {
        status.isSuccess() -> SkinUploadStatus.Done
        status.value == 401 -> SkinUploadStatus.Failed(SkinUploadStatus.Failed.NO_SESSION)
        else -> SkinUploadStatus.Failed(detail = runCatching { json.decodeFromString(Refusal.serializer(), bodyAsText()).errorMessage }.getOrNull())
    }

    /** They name their textures without TLS and serve them with it. */
    private fun String.secure(): String = replaceFirst("http://", "https://")

    @Serializable
    private data class Profile(val skins: List<Texture> = emptyList(), val capes: List<Texture> = emptyList())

    @Serializable
    private data class Texture(val id: String = "", val state: String = "", val url: String = "", val alias: String = "")

    @Serializable
    private data class Public(val properties: List<Property> = emptyList())

    @Serializable
    private data class Property(val name: String = "", val value: String = "")

    @Serializable
    private data class Worn(val textures: Map<String, Address> = emptyMap())

    @Serializable
    private data class Address(val url: String = "")

    @Serializable
    private data class Choice(val capeId: String)

    @Serializable
    private data class Refusal(val errorMessage: String? = null)

    private companion object {
        const val ACTIVE = "ACTIVE"
        const val PROFILE = "https://api.minecraftservices.com/minecraft/profile"
        const val SESSION = "https://sessionserver.mojang.com/session/minecraft/profile"
    }
}
