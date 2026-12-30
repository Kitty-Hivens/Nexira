package dev.hivens.pack.mods

import dev.hivens.catalogue.api.ProjectDetails
import dev.hivens.pack.content.ContentKind
import dev.hivens.pack.scan.InstalledContent
import dev.hivens.packs.api.BuildEntry
import dev.hivens.packs.api.EntryProblem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Who may do what to a file of a pack, and what the pack still owns. */
class FileRulesTest {

    private fun content(name: String, kind: ContentKind = ContentKind.Mod, enabled: Boolean = true) = InstalledContent(
        kind = kind, fileName = name, displayName = name.substringBeforeLast('.'), version = null, description = null,
        enabled = enabled, iconBytes = null, sizeBytes = 0,
    )

    private fun entry(name: String, required: Boolean, folder: String = "mods") =
        BuildEntry(path = "$folder/$name", key = name, sha1 = "0".repeat(40), size = 0, optional = !required)

    private fun pack(name: String, required: Boolean) = entry(name, required, "resourcepacks")

    @Test
    fun `a detached instance owns its mods outright`() {
        val rules = fileRules(content("sodium.jar"), entry = null, personOwns = true, chosen = null)
        assertTrue(rules.canSwitch)
        assertTrue(rules.canDelete)
        assertFalse(rules.optional, "with no pack entry the toggle is a rename on disk")
        assertTrue(rules.on)
    }

    @Test
    fun `a required pack mod cannot be touched`() {
        val rules = fileRules(
            content("core.jar", enabled = false),
            entry = entry("core.jar", required = true),
            personOwns = false,
            chosen = null,
        )
        assertFalse(rules.canSwitch, "you cannot disable what the pack mandates")
        assertFalse(rules.canDelete)
        assertTrue(rules.on, "a required mod reads as on even while the file says otherwise")
    }

    @Test
    fun `an optional pack mod toggles through the pack, not the disk`() {
        val rules = fileRules(
            content("shaders.jar"),
            entry = entry("shaders.jar", required = false),
            personOwns = false,
            chosen = false,
        )
        assertTrue(rules.canSwitch)
        assertTrue(rules.optional, "the write goes to optional content, which the list renders from")
        assertFalse(rules.canDelete, "the pack still owns the file")
        assertFalse(rules.on, "the pack's state wins over the name on disk")
    }

    @Test
    fun `an optional mod with no pack state yet falls back to the file`() {
        // The files on disk are switched behind it. Until the pack state carries
        // an entry, what the scan saw is the honest answer.
        val rules = fileRules(
            content("extras.jar", enabled = false),
            entry = entry("extras.jar", required = false),
            personOwns = false,
            chosen = null,
        )
        assertFalse(rules.on)
    }

    @Test
    fun `cosmetics stay user-managed on a tracked instance`() {
        for (kind in listOf(ContentKind.ResourcePack, ContentKind.ShaderPack)) {
            val rules = fileRules(content("pretty.zip", kind = kind), null, personOwns = false, chosen = null)
            assertTrue(rules.canDelete, "$kind is not part of the pack contract")
        }
    }

    @Test
    fun `a tracked mod the pack does not list is display-only`() {
        // A Modrinth or SC instance: nothing curates the row here, and the
        // instance is not the user's to edit until it is detached.
        val rules = fileRules(content("stray.jar"), entry = null, personOwns = false, chosen = null)
        assertFalse(rules.canSwitch)
        assertFalse(rules.canDelete)
    }

    @Test
    fun `a pack mod the rules have something to say about carries it and keeps its switch`() {
        val core = entry("core.jar", required = true)
        val rules = fileRules(
            content("alt.jar"),
            entry = entry("alt.jar", required = false),
            personOwns = false,
            chosen = true,
            problems = listOf(EntryProblem.ConflictsWith(core)),
        )
        assertTrue(rules.canSwitch, "the player may still turn it either way")
        assertEquals(EntryProblem.ConflictsWith(core), rules.problem)
    }

    @Test
    fun `a row the pack does not curate carries no problem`() {
        val rules = fileRules(
            content("stray.jar"),
            entry = null,
            personOwns = true,
            chosen = null,
            problems = listOf(EntryProblem.NeedsDisabled(entry("lib.jar", required = false))),
        )
        assertNull(rules.problem)
    }

    @Test
    fun `a resource pack the pack requires stays on and stays the pack's`() {
        val rules = fileRules(
            content("faithful.zip", kind = ContentKind.ResourcePack, enabled = false),
            entry = pack("faithful.zip", required = true),
            personOwns = false,
            chosen = null,
        )
        assertTrue(rules.on)
        assertFalse(rules.canSwitch)
        assertFalse(rules.canDelete, "the next sync would only put it back")
    }

    @Test
    fun `a resource pack a source marks as optional has no switch and stays the pack's`() {
        val entry = pack("faithful.zip", required = false)
        val row = content("faithful.zip", kind = ContentKind.ResourcePack)
        val rules = fileRules(row, entry = entry, personOwns = false, chosen = null)
        assertFalse(rules.canSwitch)
        assertFalse(rules.optional)
        assertFalse(rules.canDelete)
        assertTrue(rules.on)
    }

    @Test
    fun `a resource pack the player added stays theirs on a tracked pack`() {
        val rules = fileRules(content("mine.zip", kind = ContentKind.ResourcePack), null, personOwns = false, chosen = null)
        assertFalse(rules.canSwitch, "it is selected in the game")
        assertTrue(rules.canDelete)
        assertFalse(rules.optional)
    }

    /** A pack is selected in the game, and lying in its folder it does nothing. A detached pack is no different. */
    @Test
    fun `no resource or shader pack has a switch, whoever owns it, and a mod of the player's does`() {
        for (kind in ContentKind.entries) {
            val rules = fileRules(content("mine", kind = kind), null, personOwns = true, chosen = null)
            assertEquals(kind == ContentKind.Mod, rules.canSwitch, "$kind")
            assertTrue(rules.canDelete)
        }
    }

    @Test
    fun `the pack's recorded files become row keys, and the rest is dropped`() {
        val keys = placedKeysFrom(
            setOf(
                "mods/sodium.jar",
                "resourcepacks/FreshAnimations.zip",
                "shaderpacks/complementary.zip",
                "config/sodium-options.json",
                "options.txt",
            ),
        )

        assertEquals(
            setOf(
                contentKey(ContentKind.Mod, "sodium.jar"),
                contentKey(ContentKind.ResourcePack, "FreshAnimations.zip"),
                contentKey(ContentKind.ShaderPack, "complementary.zip"),
            ),
            keys,
            "only what this tab has a row for",
        )
    }

    @Test
    fun `no record stays unknown all the way through`() {
        assertNull(placedKeysFrom(null), "an empty set here would read as 'the pack owns nothing'")
        assertEquals(emptySet(), placedKeysFrom(emptySet()))
    }

    @Test
    fun `a file of the build is filed under the folder its path names`() {
        assertEquals(ContentKind.ResourcePack, kindOfDest("resourcepacks/FreshAnimations.zip"))
        assertEquals(ContentKind.ShaderPack, kindOfDest("shaderpacks/complementary.zip"))
        assertEquals(ContentKind.Mod, kindOfDest("mods/sodium.jar"))
        assertNull(kindOfDest("config/sodium-options.json"), "a config has no row here to classify")
        assertNull(kindOfDest("options.txt"))
    }

    /**
     * Offline, or with a build its source retired, the contents that say which of
     * the pack's files may be switched cannot be read, and every one of them read as
     * the player's own: a required one had a raw switch and a delete.
     */
    @Test
    fun `without its contents a pack's own resource pack is locked, shown as it lies, and blocks an action`() {
        val packs = content("faithful.zip", kind = ContentKind.ResourcePack, enabled = false)

        val rules = fileRules(packs, entry = null, personOwns = false, chosen = null, packFile = true)

        assertFalse(rules.canSwitch)
        assertFalse(rules.canDelete, "the next sync would put it back")
        assertFalse(rules.on, "what is known is what is on disk")
    }

    @Test
    fun `a resource pack goes by its build, then its project, then its file, and a mod names itself`() {
        val leaves = content("Better-Leaves-9.6.zip", kind = ContentKind.ResourcePack)
        val named = pack("Better-Leaves-9.6.zip", required = true).copy(title = "Leaves of the pack")
        val project = ProjectDetails(source = "test", id = "p", slug = "", title = "Motschen's Better Leaves")

        assertEquals("Leaves of the pack", fileTitle(leaves, project, named))
        assertEquals("Motschen's Better Leaves", fileTitle(leaves, project, named.copy(title = " ")), "an entry with no name says nothing")
        assertEquals("Better-Leaves-9.6", fileTitle(leaves, null), "one no source knows goes by its file")
        assertEquals("sodium", fileTitle(content("sodium.jar"), project, entry("sodium.jar", required = true).copy(title = "Sodium of the pack")))
    }
}
