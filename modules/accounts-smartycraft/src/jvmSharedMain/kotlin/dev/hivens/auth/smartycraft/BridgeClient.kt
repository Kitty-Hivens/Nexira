package dev.hivens.auth.smartycraft

import dev.hivens.http.HttpClientProvider
import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What the launcher asks the bridge, and the whole of what it asks anybody about a SmartyCraft
 * account: sign in, confirm a code, ask whether a session stands, read the news, look a player up, replace a picture.
 *
 * There is no second implementation of this and no interface over it. The protocol SmartyCraft
 * speaks is the bridge's business: the launcher does not hash the official jar, does not sign an
 * action, does not know a status string, and does not send one byte about the machine it runs on.
 * That last one was not a side effect: the sign-in form carried the operating system, the Java
 * version and the path Java was installed at, and a path on a Linux install carries the person's
 * own name in it.
 *
 * Network failures come out as whatever the client threw, so the retry funnel above sees them. An
 * answer that cannot be read is [BridgeAnswerUnreadable], and SmartyCraft having changed shape
 * under the bridge is [UpstreamUnreadableException], which no retry fixes and which says so.
 */
internal class BridgeClient(
    private val clientProvider: HttpClientProvider,
    private val config: BridgeConfig,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {

    suspend fun signIn(login: String, password: String): SignInAnswer =
        answer(config.sessionUrl) {
            post(config.sessionUrl) {
                bridgeTimeouts()
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(SignInAsk.serializer(), SignInAsk(login, password)))
            }
        }

    suspend fun confirmCode(continuation: String, code: String): SignInAnswer =
        answer(config.sessionCodeUrl) {
            post(config.sessionCodeUrl) {
                bridgeTimeouts()
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(CodeAsk.serializer(), CodeAsk(continuation, code)))
            }
        }

    /** Whether a server would let the player [uuid] in with [token]. Asking changes nothing. */
    suspend fun check(token: String, uuid: String): CheckAnswer =
        read(config.sessionCheckUrl) {
            post(config.sessionCheckUrl) {
                bridgeTimeouts()
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(CheckAsk.serializer(), CheckAsk(token, uuid)))
            }
        }

    /**
     * A page of the news, newest first. Carries no identity, so it is one of the two calls here
     * whose answer can be anybody's.
     *
     * Which of their two sources answers it is the bridge's business: the archive is a page of their
     * site's markup, the floor is the three entries their dashboard carries, and the launcher reads
     * neither.
     */
    suspend fun news(page: Int): NewsPageAnswer {
        val url = "${config.newsUrl}?page=$page"
        return read(url) { get(url) { bridgeTimeouts() } }
    }

    /** Where a player stands in a clan, and where their skin is. */
    suspend fun player(nick: String): PlayerAnswer {
        val url = config.playerUrl(nick)
        return read(url) { get(url) { bridgeTimeouts() } }
    }

    /** Replaces the skin, or the cape where [cape] is set, on the account the ticket names. */
    suspend fun putPicture(ticket: String, cape: Boolean, png: ByteArray): UploadAnswer {
        val url = config.pictureUrl(cape)
        return read(url) {
            put(url) {
                bridgeTimeouts()
                header(HttpHeaders.Authorization, "Bearer $ticket")
                contentType(ContentType.Image.PNG)
                setBody(png)
            }
        }
    }

    /** The bridge's own waits, on each call, since the client is everybody's. */
    private fun HttpRequestBuilder.bridgeTimeouts() = timeout {
        connectTimeoutMillis = config.connectTimeoutMs
        socketTimeoutMillis = config.readTimeoutMs
    }

    private suspend fun answer(url: String, call: suspend HttpClient.() -> HttpResponse): SignInAnswer =
        read(url, call)

    private suspend inline fun <reified T> read(
        url: String,
        call: suspend HttpClient.() -> HttpResponse,
    ): T {
        val response = clientProvider.current.call()
        val text = response.bodyAsText()
        if (response.status == HttpStatusCode.ServiceUnavailable) {
            val said = runCatching { json.decodeFromString(UpstreamUnreadable.serializer(), text) }.getOrNull()
            throw UpstreamUnreadableException(said?.detail ?: url)
        }
        return try {
            json.decodeFromString<T>(text)
        } catch (_: SerializationException) {
            // Neither the body nor the throwable, as a message or as a cause: a sign-in answer carries a
            // token, the decoder appends an excerpt of its input to what it says, and a log prints causes.
            throw BridgeAnswerUnreadable(url, response.status.value)
        }
    }

    @Serializable
    private data class SignInAsk(val login: String, val password: String)

    @Serializable
    private data class CodeAsk(val continuation: String, val code: String)

    @Serializable
    private data class CheckAsk(val token: String, val uuid: String)
}

/**
 * SmartyCraft answered the bridge something the bridge could not read. The repair is a deploy on
 * the machine that carries it rather than a release, which is the whole reason the bridge stands
 * between the two. [detail] names the call and never a body.
 */
internal class UpstreamUnreadableException(val detail: String) :
    RuntimeException("the bridge could not read what SmartyCraft answered for $detail")

/** The bridge answered something this launcher cannot read, which means the two have drifted. */
internal class BridgeAnswerUnreadable(url: String, status: Int) :
    RuntimeException("the bridge answered $status at $url in a shape this launcher cannot read")
