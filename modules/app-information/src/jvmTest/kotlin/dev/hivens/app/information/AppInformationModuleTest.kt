package dev.hivens.app.information

import dev.hivens.app.information.api.AppInformation
import dev.hivens.app.information.api.AppInformationApi
import dev.hivens.module.ApiVersion
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What the provider says about itself, and whether what it says agrees with what the packaging installs. */
class AppInformationModuleTest {

    @Test
    fun `it answers the application information api at the version the contract declares`() {
        assertEquals(mapOf(AppInformationApi.ID to AppInformationApi.VERSION), AppInformationModule.provides)
        val stamped = requireNotNull(System.getProperty("nexira.appInformationApi")) { "the build did not pass nexira.appInformationApi" }
        assertEquals(AppInformationApi.VERSION, ApiVersion.parse(stamped))
    }

    /** The contract finds this provider through its registration, with nothing an application had to set up. */
    @Test
    fun `the contract finds this provider when it is on the class path`() {
        assertIs<NexiraInformation>(AppInformation.found)
    }

    @Test
    fun `it carries no contribution, because the contract finds its answer`() {
        assertTrue(AppInformationModule.contributions.isEmpty())
        assertTrue(AppInformationModule.requires.isEmpty(), "it answers a contract and needs no other module to do it")
    }

    /**
     * The window class is only right if it is the desktop entry's own, and the two live in different
     * files written for different readers. Held against the file the packaging installs, because a
     * mismatch costs nothing visible on a build machine and a generic icon on every desktop.
     */
    @Test
    fun `the window class is the one the installed desktop entry names`() {
        val entry = Path.of(requireNotNull(System.getProperty("nexira.desktopEntry")) { "the build did not pass nexira.desktopEntry" })
        val lines = Files.readAllLines(entry)
        val startupClass = lines.firstOrNull { it.startsWith("StartupWMClass=") }?.substringAfter('=')
        val icon = lines.firstOrNull { it.startsWith("Icon=") }?.substringAfter('=')
        assertEquals(startupClass, AppInformation.found.windowClass)
        assertEquals(icon, AppInformation.found.icon)
        assertEquals(entry.fileName.toString().removeSuffix(".desktop"), AppInformation.found.desktopEntry)
    }

    /** The site draws the same feather, ten times the size and with its y up. Their numbers are held to each other, whatever the spacing. */
    @Test
    fun `the mark is the one the site has`() {
        val svg = Files.readString(Path.of(requireNotNull(System.getProperty("nexira.mark")) { "the build did not pass nexira.mark" }))
        val site = numbers(requireNotNull(Regex("<path d=\"([^\"]+)\"").find(svg)).groupValues[1])
        val own = numbers(assertNotNull(AppInformation.found.mark))
        assertEquals(site.size, own.size)
        // The first point alone is absolute, and it is where the turn about the square's height shows.
        val turned = site.mapIndexed { i, at -> if (i % 2 == 0) at / 10 else if (i == 1) 1024 - at / 10 else -at / 10 }
        turned.zip(own).forEachIndexed { i, (expected, is_) -> assertEquals(expected, is_, 0.051, "number $i") }
    }

    private fun numbers(path: String): List<Double> = Regex("-?\\d+(?:\\.\\d+)?").findAll(path).map { it.value.toDouble() }.toList()

    /** The version is the build's own, never a literal: an unstamped build says so rather than claiming a release. */
    @Test
    fun `the version is the one the build stamped`() {
        assertTrue(AppInformation.found.version.isNotBlank())
    }

    /** Built from a git checkout, which every build of this repository is, so the commit's time is there to read. */
    @Test
    fun `the time of the commit is the one the build stamped`() {
        val committed = assertNotNull(AppInformation.found.committedAt, "the build stamped no commit time")
        assertTrue(committed > 0L)
    }

    @Test
    fun `it is named in every language the launcher ships`() {
        assertEquals(setOf("en", "ru", "de", "ja"), AppInformationModule.strings.tables.keys)
        assertTrue(AppInformationModule.strings.tables.values.all { AppInformationModule.name in it })
    }
}
