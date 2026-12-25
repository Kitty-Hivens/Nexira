package dev.hivens.packs.api

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The rules of what a build lets a person switch off, over the neutral contents of a build. */
class OptionalContentTest {

    private fun entry(
        path: String,
        optional: Boolean = true,
        on: Boolean = true,
        requires: List<String> = emptyList(),
        excludes: List<String> = emptyList(),
        role: String? = null,
        key: String = path,
        formerKeys: List<String> = emptyList(),
    ) = BuildEntry(path, key, formerKeys, sha1 = "x", size = 1, optional = optional, defaultOn = on, role = role, requires = requires, excludes = excludes)

    private fun contents(vararg entries: BuildEntry) = BuildContents(entries.toList())

    private val core = entry("mods/core.jar", optional = false)
    private val foamfix = entry("mods/foamfix.jar", on = false, excludes = listOf("mods/booter.jar"))
    private val booter = entry("mods/booter.jar")
    private val pack = contents(core, foamfix, booter)

    @Test
    fun `a fresh install keeps one choice for each optional entry, at its default`() {
        assertEquals(listOf(ContentToggle("mods/foamfix.jar", false), ContentToggle("mods/booter.jar", true)), pack.toggles())
    }

    @Test
    fun `what is not optional is on whatever is written, and a choice wins over the default`() {
        val on = pack.switches(listOf(ContentToggle("mods/foamfix.jar", true), ContentToggle("mods/core.jar", false)))
        assertEquals(mapOf("mods/core.jar" to true, "mods/foamfix.jar" to true, "mods/booter.jar" to true), on)
    }

    @Test
    fun `a choice follows the key to a new build, and one kept under a former key is still read`() {
        val next = contents(entry("mods/jei-2.jar", key = "jei", formerKeys = listOf("jei-1.jar")))
        assertEquals(false, next.switches(listOf(ContentToggle("jei", false)))["mods/jei-2.jar"])
        assertEquals(false, next.switches(listOf(ContentToggle("jei-1.jar", false)))["mods/jei-2.jar"])
        assertEquals(true, next.switches(listOf(ContentToggle("jei-1.jar", false), ContentToggle("jei", true)))["mods/jei-2.jar"], "the key of today first")
        assertEquals(listOf(ContentToggle("jei", false)), next.carried(listOf(ContentToggle("jei-1.jar", false))))
    }

    /** A source may mark any file as one the build works without, and only a mod is switched for that. */
    @Test
    fun `nothing but a mod is switched, whatever a source marks as optional`() {
        val pack = entry("resourcepacks/a.zip", on = false)
        val shader = entry("shaderpacks/s.zip")
        val config = entry("config/c.json", on = false)
        val mod = entry("mods/a.jar", on = false, excludes = listOf("resourcepacks/a.zip"))
        val build = contents(pack, shader, config, mod)

        assertEquals(listOf(mod), build.optional)
        assertEquals(listOf("mods/a.jar"), build.toggles().map { it.entryId })
        val on = build.switches(listOf(ContentToggle("resourcepacks/a.zip", false), ContentToggle("shaderpacks/s.zip", false)))
        assertEquals(listOf(true, true, true, false), build.entries.map { on[it.path] })
        assertEquals(emptyList(), build.carried(listOf(ContentToggle("resourcepacks/a.zip", false))).filterNot { it.entryId == "mods/a.jar" }, "and a choice kept from before is not carried on")
        assertEquals(true, build.switched(on, "mods/a.jar", on = true)["resourcepacks/a.zip"], "nor turned off by what it cannot run beside")
        assertIs<EntryProblem.ConflictsWith>(build.problems(on + ("mods/a.jar" to true))["mods/a.jar"]?.single())
    }

    @Test
    fun `a choice with a conflict is left as it is and told on both sides`() {
        val problems = pack.problems(pack.switches(listOf(ContentToggle("mods/foamfix.jar", true))))
        assertEquals(EntryProblem.ConflictsWith(booter), problems["mods/foamfix.jar"]?.single())
        assertEquals(EntryProblem.ConflictsWith(foamfix), problems["mods/booter.jar"]?.single())
        assertNull(problems["mods/core.jar"])
    }

    @Test
    fun `turning one on turns off what cannot run beside it, and turning it off brings nothing back`() {
        val on = pack.switched(pack.switches(emptyList()), "mods/foamfix.jar", on = true)
        assertEquals(false, on["mods/booter.jar"])
        assertEquals(false, pack.switched(on, "mods/foamfix.jar", on = false)["mods/booter.jar"])
    }

    @Test
    fun `one of a role is on at a time, and one that is not optional is never turned off`() {
        val viewers = contents(entry("mods/jei.jar", role = "viewer"), entry("mods/rei.jar", on = false, role = "viewer"), entry("mods/other.jar"))
        val on = viewers.switched(viewers.switches(emptyList()), "mods/rei.jar", on = true)
        assertEquals(mapOf("mods/jei.jar" to false, "mods/rei.jar" to true, "mods/other.jar" to true), on)

        val fixed = contents(entry("mods/a.jar", optional = false, role = "renderer"), entry("mods/b.jar", on = false, role = "renderer"))
        val both = fixed.switched(fixed.switches(emptyList()), "mods/b.jar", on = true)
        assertEquals(mapOf("mods/a.jar" to true, "mods/b.jar" to true), both)
        assertIs<EntryProblem.ConflictsWith>(fixed.problems(both)["mods/b.jar"]?.single())
    }

    @Test
    fun `turning one on brings what it requires, as far as that goes and round a circle`() {
        val chain = contents(
            entry("mods/a.jar", on = false, requires = listOf("mods/b.jar")),
            entry("mods/b.jar", on = false, requires = listOf("mods/c.jar")),
            entry("mods/c.jar", on = false, requires = listOf("mods/a.jar", "mods/gone.jar")),
        )
        val on = chain.switched(chain.switches(emptyList()), "mods/a.jar", on = true)
        assertEquals(mapOf("mods/a.jar" to true, "mods/b.jar" to true, "mods/c.jar" to true), on)
    }

    @Test
    fun `turning one on never turns off what it brings, and the contradiction is told instead`() {
        val odd = contents(entry("mods/a.jar", on = false, requires = listOf("mods/b.jar"), excludes = listOf("mods/b.jar")), entry("mods/b.jar", on = false))
        val on = odd.switched(odd.switches(emptyList()), "mods/a.jar", on = true)
        assertEquals(mapOf("mods/a.jar" to true, "mods/b.jar" to true), on)
        assertTrue(odd.problems(on).getValue("mods/a.jar").isNotEmpty())
    }

    @Test
    fun `what is required and off is told by who needs it and by itself`() {
        val lib = entry("mods/lib.jar", on = false)
        val user = entry("mods/user.jar", optional = false, requires = listOf("mods/lib.jar"))
        val build = contents(user, lib)
        val problems = build.problems(build.switches(emptyList()))
        assertEquals(listOf<EntryProblem>(EntryProblem.NeedsDisabled(lib)), problems["mods/user.jar"])
        assertEquals(listOf<EntryProblem>(EntryProblem.NeededBy(user)), problems["mods/lib.jar"])
        assertEquals(emptyMap(), build.problems(build.switched(emptyMap(), "mods/lib.jar", on = true)))
    }
}
