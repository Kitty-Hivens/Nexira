package dev.hivens.diagnostics

import dev.hivens.actions.ActionRing
import dev.hivens.app.information.api.AppInformation
import java.net.URLDecoder
import java.nio.file.Paths
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IssueUrlsTest {

    private fun crash(stack: String = "java.lang.NullPointerException\n\tat foo.Bar.baz(Bar.kt:42)", vararg actions: String) = Crash(
        at = Instant.parse("2026-05-12T10:00:00Z"),
        version = "2.2.11",
        os = "Linux 7.0.3 (amd64)",
        java = "25.0.1 (Someone)",
        maxMemoryMb = 4096,
        actions = actions.map { ActionRing.Entry(Instant.parse("2026-05-12T09:59:00Z"), it) },
        thread = "main",
        stackTrace = stack,
    )

    private fun String.parameter(name: String): String =
        URLDecoder.decode(substringAfter("?").split("&").first { it.startsWith("$name=") }.removePrefix("$name="), Charsets.UTF_8)

    private val cyrillic = Regex("[\\u0400-\\u04FF]")

    @Test
    fun `an issue is opened against the repository this build says it came from`() {
        val expected = "https://github.com/${AppInformation.found.repository}/issues/new"
        assertTrue(IssueUrls.crash(crash()).startsWith(expected))
        assertTrue(IssueUrls.bundle(Paths.get("b.zip"), DiagnosticsKeysContribution::english).startsWith(expected))
    }

    @Test
    fun `a crash carries what it was, on what, and what led up to it, in English`() {
        val url = IssueUrls.crash(crash(actions = arrayOf("Launching: Industrial", "Sync started")))
        val body = url.parameter("body")
        listOf("2.2.11", "Linux", "25.0.1", "NullPointerException", "Launching: Industrial", "Sync started").forEach { assertTrue(it in body, it) }
        assertEquals("[crash] main: java.lang.NullPointerException", url.parameter("title"))
        assertFalse(cyrillic.containsMatchIn(body))
    }

    @Test
    fun `a token and the home folder reach neither the title nor the body`() {
        val home = System.getProperty("user.home")
        val url = IssueUrls.crash(crash("java.io.IOException: GET /auth?accessToken=AAAA1234BBBB5678 for $home/.local/share/nexira/settings.json"))
        listOf(url.parameter("title"), url.parameter("body")).forEach {
            assertFalse("AAAA1234BBBB5678" in it, it)
            assertFalse(home in it, it)
            assertTrue("<redacted>" in it, it)
        }
        assertTrue("~/.local/share/nexira/settings.json" in url.parameter("body"), "the path stays readable, folded")
    }

    @Test
    fun `a bundle is named by its file alone, and what the person reads is in their language`() {
        val asked = mutableListOf<String>()
        val body = IssueUrls.bundle(Paths.get("/home/user/.local/share/nexira/nexira-diagnostic-1.zip")) { key, args ->
            asked += key
            "<$key${args.joinToString("") { " $it" }}>"
        }.parameter("body")
        assertTrue("<diagnostics.report.made nexira-diagnostic-1.zip>" in body, body)
        assertFalse("/home/user" in body, "the folder would name the account")
        assertTrue("## Diagnostic bundle" in body, "what the reader of the issue looks for stays English")
        val shipped = DiagnosticsModule.strings.tables
        listOf("en", "ru", "de", "ja").forEach { tag -> asked.forEach { assertTrue(shipped.getValue(tag)[it].orEmpty().isNotBlank(), "$it in $tag") } }
    }

    @Test
    fun `without a language module the lines are in English, with the file in them`() {
        val body = IssueUrls.bundle(Paths.get("b.zip"), DiagnosticsKeysContribution::english).parameter("body")
        assertTrue("`b.zip`" in body, body)
        assertFalse("{0}" in body || "diagnostics.report" in body || cyrillic.containsMatchIn(body), body)
    }

    @Test
    fun `an address stays short enough for a browser whatever the crash`() {
        val huge = (1..100_000).joinToString("\n") { "строка-$it.com.example.Baz.method(Baz.kt:$it)" }
        assertTrue(IssueUrls.crash(crash(huge)).length < 8_000)
    }
}
