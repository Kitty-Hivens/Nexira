package dev.hivens.auth.smartycraft

import dev.hivens.auth.AccountName
import dev.hivens.auth.Permitted
import dev.hivens.clock.Clock
import dev.hivens.http.HttpClientProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * How the bridge says a SmartyCraft account looks, as the wardrobe reads it. The reading of their
 * profile page is the bridge's and is tested there: what is held here is the mapping of their clans
 * onto a capability, the failing open, and the keeping.
 */
class SmartyCraftAppearancesTest {

    private val asked = AtomicInteger(0)
    private class Ticking(var millis: Long = 0) : Clock {
        override fun nowMillis(): Long = millis
    }

    private fun appearances(clock: Clock = Ticking(), answer: (String) -> Pair<HttpStatusCode, String>): SmartyCraftAppearances {
        val engine = MockEngine { request ->
            asked.incrementAndGet()
            val (status, body) = answer(request.url.encodedPath)
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        return SmartyCraftAppearances(BridgeClient(HttpClientProvider { HttpClient(engine) }, BridgeConfig()), clock)
    }

    @Test
    fun `each answer is read as what it means for the cape`() = runTest {
        suspend fun permitted(answered: String): Permitted =
            appearances { _ -> HttpStatusCode.OK to """{"clanRole":"$answered","skin":"https://bridge/skins/Steve.png"}""" }
                .of(AccountName("smartycraft", "Steve"))
                .capePermitted

        assertEquals(Permitted.Yes, permitted("leader"))
        assertEquals(Permitted.No, permitted("member"))
        assertEquals(Permitted.No, permitted("none"))
        assertEquals(Permitted.Unknown, permitted("unknown"))
        assertEquals(Permitted.Unknown, permitted("something new"), "a word this launcher does not know is not a refusal")
    }

    @Test
    fun `the skin's address is whatever answered it, and never built here`() = runTest {
        val appearance = appearances { _ ->
            HttpStatusCode.OK to """{"clanRole":"none","skin":"https://bridge.example/skins/Steve.png"}"""
        }.of(AccountName("smartycraft", "Steve"))
        assertEquals("https://bridge.example/skins/Steve.png", appearance.skinUrl)
    }

    @Test
    fun `the cape's address is answered beside the skin, whatever the clan standing says`() = runTest {
        val appearance = appearances { _ ->
            HttpStatusCode.OK to """{"clanRole":"none","skin":"https://bridge.example/skins/Steve.png","cape":"https://bridge.example/cloaks/Steve.png"}"""
        }.of(AccountName("smartycraft", "Steve"))
        assertEquals("https://bridge.example/cloaks/Steve.png", appearance.capeUrl)
        assertEquals(Permitted.No, appearance.capePermitted, "a cape left on the account does not make setting one allowed")
        val older = appearances { _ -> HttpStatusCode.OK to """{"clanRole":"none","skin":null}""" }.of(AccountName("smartycraft", "Alex"))
        assertEquals(null, older.capeUrl, "a bridge from before the cape answers nothing known about it")
    }

    @Test
    fun `a call that fails leaves the cape unknown rather than refused`() = runTest {
        // Unknown is what makes the cape fail OPEN: hiding it from a leader is the worse mistake,
        // since a cape offered wrongly costs one refused upload and says why.
        val appearance = appearances { _ -> HttpStatusCode.ServiceUnavailable to """{"state":"upstream-unreadable"}""" }
            .of(AccountName("smartycraft", "Steve"))
        assertEquals(Permitted.Unknown, appearance.capePermitted)
        // The texture still has an address, and it is the site's own: this service being down while
        // SmartyCraft is up is the one failure the two paths do not share, and a skin that could be
        // fetched directly must not vanish because of it.
        assertEquals("https://www.smartycraft.ru/skins/Steve.png", appearance.skinUrl)
        assertEquals("https://www.smartycraft.ru/cloaks/Steve.png", appearance.capeUrl)
    }

    @Test
    fun `an answer is kept per name while it is fresh, and asked again once it is not`() = runTest {
        val clock = Ticking()
        val appearances = appearances(clock) { _ -> HttpStatusCode.OK to """{"clanRole":"leader","skin":null}""" }

        appearances.of(AccountName("smartycraft", "Steve"))
        appearances.of(AccountName("smartycraft", "Steve"))
        assertEquals(1, asked.get(), "the second read was answered from what was kept")

        appearances.of(AccountName("smartycraft", "Alex"))
        assertEquals(2, asked.get(), "another name is another standing")

        clock.millis += 31 * 60 * 1000
        appearances.of(AccountName("smartycraft", "Steve"))
        assertEquals(3, asked.get(), "and a standing past its half hour is read again")

        appearances.of(AccountName("smartycraft", "Steve"), again = true)
        assertEquals(4, asked.get(), "and one asked for again is not answered from what was kept")
    }
}
