package dev.hivens.update.module

import dev.hivens.update.api.UpdateUrgency
import kotlinx.coroutines.test.runTest
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The newest release the person's channel takes, with a set for this platform, its notes and how pressing it is. */
class GitHubReleasesTest {

    private val platform = "linux-x64"
    private val release = ReleasePolicy(prereleases = false, nightlies = false, mandatoryHonoured = false, languages = listOf("en"))
    private val beta = release.copy(prereleases = true)

    private fun releaseJson(tag: String, name: String = "Nexira $tag", body: String? = "## What's Changed\n\n- Work of $tag.", set: Boolean = true, draft: Boolean = false): String {
        val assets = buildList {
            add("""{"name":"Nexira-x86_64.AppImage","browser_download_url":"https://example.test/$tag/app","size":1}""")
            if (set) add("""{"name":"release-index-linux-x64.json","browser_download_url":"https://example.test/$tag/index","size":1}""")
        }
        val text = body?.let { "\"" + it.replace("\n", "\\n") + "\"" } ?: "null"
        return """{"tag_name":"$tag","name":"$name","body":$text,"assets":[${assets.joinToString(",")}],"prerelease":${'-' in tag},"draft":$draft}"""
    }

    private fun page(vararg releases: String) = "[" + releases.joinToString(",") + "]"

    /** What a URL containing [urlContains] answers: [body], or a failure where it is not [ok]. */
    private class Answer(val urlContains: String, val body: String = "", val ok: Boolean = true)

    /** A feed over [answers], the first that matches a URL answering it, and anything unmatched failing. */
    private fun feed(vararg answers: Answer) = GitHubReleases({ url ->
        val answer = (answers.toList() + Answer("CHANGELOG_", ok = false) + Answer("update-channel.json", ok = false))
            .firstOrNull { it.urlContains in url } ?: throw IOException("nothing answers $url")
        if (!answer.ok) throw IOException("$url answered with a failure")
        answer.body
    })

    @Test
    fun `the release channel takes the latest release and points at its assets`() = runTest {
        val found = feed(Answer(urlContains = "releases/latest", body = releaseJson("v2.5.1")), Answer(urlContains = "releases", body = page()))
            .locate("2.5.0", platform, release)

        assertNotNull(found)
        assertEquals("2.5.1", found.version)
        assertEquals(listOf("https://github.com/Kitty-Hivens/Nexira/releases/download/v2.5.1"), found.bases)
        assertEquals("https://github.com/Kitty-Hivens/Nexira/releases/tag/v2.5.1", found.page)
        assertEquals(UpdateUrgency.Normal, found.urgency)
    }

    @Test
    fun `a release with no set for this platform is no update`() = runTest {
        val found = feed(Answer(urlContains = "releases/latest", body = releaseJson("v2.5.1", set = false))).locate("2.5.0", platform, release)
        assertNull(found, "a release published before sets, or before this platform's build, is no update")
    }

    @Test
    fun `the version that runs is up to date with itself and with anything older`() = runTest {
        assertNull(feed(Answer(urlContains = "releases/latest", body = releaseJson("v2.5.0"))).locate("2.5.0", platform, release))
        assertNull(feed(Answer(urlContains = "releases/latest", body = releaseJson("v2.4.9"))).locate("2.5.0", platform, release))
    }

    @Test
    fun `a pre-release channel takes the highest version on the page, not the first`() = runTest {
        val found = feed(Answer(urlContains = "releases", body = page(releaseJson("v2.6.0-beta1"), releaseJson("v2.6.0-rc1"), releaseJson("v2.6.0-beta2"))))
            .locate("2.5.0", platform, beta)
        assertEquals("2.6.0-rc1", found?.version)
    }

    @Test
    fun `a pre-release channel passes over the newest release when it has no set, for the newest one that has`() = runTest {
        val found = feed(Answer(urlContains = "releases", body = page(releaseJson("v2.6.0-rc1", set = false), releaseJson("v2.6.0-beta2"))))
            .locate("2.5.0", platform, beta)
        assertEquals("2.6.0-beta2", found?.version)
    }

    @Test
    fun `a beta channel skips nightlies and a nightly build keeps to them`() = runTest {
        val listed = page(releaseJson("v2.6.0-nightly42"), releaseJson("v2.6.0-beta1"))
        assertEquals("2.6.0-beta1", feed(Answer(urlContains = "releases", body = listed)).locate("2.5.0", platform, beta)?.version)
        assertEquals(
            "2.6.0-nightly42",
            feed(Answer(urlContains = "releases", body = listed)).locate("2.6.0-nightly10", platform, release)?.version,
            "running a nightly is the opt-in, and the release channel then reads the list",
        )
    }

    @Test
    fun `a beta published after a nightly does not hide a newer nightly`() = runTest {
        val listed = page(releaseJson("v2.4.0-beta4"), releaseJson("v2.4.0-nightly1498"), releaseJson("v2.4.0-nightly1475"))
        assertEquals("2.4.0-nightly1498", feed(Answer(urlContains = "releases", body = listed)).locate("2.4.0-nightly1475", platform, release)?.version)
    }

    @Test
    fun `drafts are never taken`() = runTest {
        val found = feed(Answer(urlContains = "releases", body = page(releaseJson("v9.9.9", draft = true), releaseJson("v2.6.0-rc1"))))
            .locate("2.5.0", platform, beta)
        assertEquals("2.6.0-rc1", found?.version)
    }

    @Test
    fun `a release list that cannot be read is a failure, not an answer`() = runTest {
        assertFailsWith<IOException> {
            feed(Answer(urlContains = "releases/latest", ok = false)).locate("2.5.0", platform, release)
        }
    }

    @Test
    fun `a critical release between the running version and the newest makes the update critical`() = runTest {
        val listed = page(releaseJson("v2.2.0"), releaseJson("v2.1.0", name = "Nexira v2.1.0 [CRITICAL]"), releaseJson("v2.0.0"))
        val found = feed(Answer(urlContains = "releases/latest", body = releaseJson("v2.2.0")), Answer(urlContains = "releases", body = listed))
            .locate("2.0.0", platform, release)
        assertEquals(UpdateUrgency.Critical, found?.urgency)
    }

    @Test
    fun `the word critical in prose is not the marker, and a critical release already passed does not reach forward`() = runTest {
        val listed = page(releaseJson("v2.2.0", body = "Fixes a critical crash."), releaseJson("v1.9.0", name = "Nexira v1.9.0 [CRITICAL]"))
        val found = feed(Answer(urlContains = "releases/latest", body = releaseJson("v2.2.0", body = "Fixes a critical crash.")), Answer(urlContains = "releases", body = listed))
            .locate("2.0.0", platform, release)
        assertEquals(UpdateUrgency.Normal, found?.urgency)
    }

    @Test
    fun `a published floor above the running version makes the update mandatory only for a person who keeps to it`() = runTest {
        fun withFloor() = arrayOf(
            Answer(urlContains = "releases/latest", body = releaseJson("v2.5.1")),
            Answer(urlContains = "releases", body = page()),
            Answer(urlContains = "update-channel.json", body = """{"mandatory_min_version":"v2.5.1","reason":"the server changed"}"""),
        )
        val kept = feed(*withFloor()).locate("2.5.0", platform, release.copy(mandatoryHonoured = true))
        assertEquals(UpdateUrgency.Mandatory("the server changed"), kept?.urgency)
        assertEquals(UpdateUrgency.Normal, feed(*withFloor()).locate("2.5.0", platform, release)?.urgency, "the floor is advisory where the person did not opt in")
    }

    @Test
    fun `the notes are the person's language off stable, before the manifest and the engineering log`() = runTest {
        val changelog = "# What's New\n\n## [2.5.1] - 2026-12-01\n\nRelease summary.\n\n## [2.5.0] - 2026-11-01\n\nOlder."
        val found = feed(
            Answer(urlContains = "CHANGELOG_RU.md", body = changelog),
            Answer(urlContains = "releases/latest", body = releaseJson("v2.5.1")),
            Answer(urlContains = "releases", body = page(releaseJson("v2.5.1"))),
        ).locate("2.5.0", platform, release.copy(languages = listOf("ru", "en")))
        assertEquals("Release summary.", found?.notes)
    }

    @Test
    fun `without notes in any language the engineering notes of the releases between are stitched`() = runTest {
        val found = feed(
            Answer(urlContains = "releases/latest", body = releaseJson("v2.5.2")),
            Answer(urlContains = "releases", body = page(releaseJson("v2.5.2"), releaseJson("v2.5.1"), releaseJson("v2.5.0"))),
        ).locate("2.5.0", platform, release)
        val notes = assertNotNull(found?.notes)
        assertTrue("Work of v2.5.2." in notes && "Work of v2.5.1." in notes, notes)
        assertTrue("Work of v2.5.0." !in notes, "the running version's own notes are not news: $notes")
        assertTrue(notes.indexOf("v2.5.2") < notes.indexOf("v2.5.1"), "newest first: $notes")
    }

    @Test
    fun `a version section is cut at the next version, and a shorter tag does not select a longer one`() {
        val changelog = "## [2.4.0-beta5] - x\n\nFive.\n\n### Highlights\n- One.\n\n## [2.4.0-beta] - y\n\nPlain."
        assertEquals("Five.\n\n### Highlights\n- One.", GitHubReleases.versionSection(changelog, "2.4.0-beta5"))
        assertEquals("Plain.", GitHubReleases.versionSection(changelog, "2.4.0-beta"))
        assertNull(GitHubReleases.versionSection(changelog, "2.4.0-beta3"))
    }

    @Test
    fun `releases that repeat one set of notes fold into a span`() {
        val same = "## What's Changed\n\n- The same work."
        val stitched = GitHubReleases.stitchedChangelog(
            listOf(
                GitHubRelease("v2.4.1-nightly1221", body = same),
                GitHubRelease("v2.4.1-nightly1220", body = same),
                GitHubRelease("v2.4.1-nightly99", body = same),
            ),
            running = "2.4.0",
            target = "2.4.1-nightly1221",
        )
        assertEquals(1, Regex("The same work").findAll(stitched).count(), stitched)
        assertTrue("v2.4.1-nightly1221 .. v2.4.1-nightly99" in stitched, stitched)
    }
    @Test
    fun `an empty version section and the last section both read as they stand`() {
        val changelog = "## [2.5.1] - x\n\n## [2.5.0] - y\n\nLast one.\n"
        assertNull(GitHubReleases.versionSection(changelog, "2.5.1"), "a header with nothing under it is no notes")
        assertEquals("Last one.", GitHubReleases.versionSection(changelog, "2.5.0"))
    }

    @Test
    fun `the engineering section ends at a rule or the next heading and is empty without its header`() {
        assertEquals("- One.", GitHubReleases.whatsChanged("## What's Changed\n\n- One.\n\n---\nFull log"))
        assertEquals("- Two.", GitHubReleases.whatsChanged("Intro\n## What's Changed\n- Two.\n## New Contributors\n- x"))
        assertEquals("", GitHubReleases.whatsChanged("No section at all"))
        assertEquals("", GitHubReleases.whatsChanged(null))
    }

    @Test
    fun `a critical release counts only between the running version and the target, the target included`() {
        val critical = { tag: String -> GitHubRelease(tag, name = "Nexira $tag [CRITICAL]") }
        val releases = listOf(critical("v2.5.0"), critical("v2.5.2"), critical("v2.6.0"))
        assertEquals("v2.5.2", GitHubReleases.criticalBetween(releases, running = "2.5.0", target = "2.5.2")?.tagName)
        assertNull(GitHubReleases.criticalBetween(releases, running = "2.5.0", target = "2.5.1"), "the running one and one past the target do not count")
        assertTrue(GitHubReleases.isCritical(GitHubRelease("v1", body = "fixes a [critical] crash")), "the marker is matched without regard to case")
    }

    @Test
    fun `the notes fall through the person's languages to the first that has them`() = runTest {
        val feed = feed(
            Answer("CHANGELOG_DE.md", ok = false),
            Answer("CHANGELOG_RU.md", "## [2.5.1] - x\n\nПо-русски.\n\n## [2.5.0] - y\n\nOld."),
        )
        assertEquals("По-русски.", feed.localizedNotes("v2.5.1", listOf("de-DE", " ", "ru-RU", "en")))
        assertNull(feed.localizedNotes("v2.5.1", listOf("de")))
    }
}
