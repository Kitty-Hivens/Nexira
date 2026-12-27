package dev.hivens.pack.page.content

import dev.hivens.catalogue.api.ProjectDetails
import dev.hivens.packs.api.BuildContents
import dev.hivens.packs.api.BuildEntry
import dev.hivens.packs.api.EntryProblem
import dev.hivens.launcher.instance.ModUpdate
import dev.hivens.pack.content.ContentKind
import dev.hivens.pack.content.ContentRef
import dev.hivens.pack.scan.InstalledContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The rules the Content tab renders rows by: who may toggle what, where that
 * toggle is written, and what the pack still owns. Pure, so the matrix is pinned
 * without a scanner, a source or an instance on disk. It used to live
 * inside a list item's lambda, where none of it could be checked.
 */
class ContentTabRulesTest {

    private fun content(
        name: String,
        kind: ContentKind = ContentKind.Mod,
        enabled: Boolean = true,
    ) = InstalledContent(
        kind        = kind,
        fileName    = name,
        displayName = name.substringBeforeLast('.'),
        version     = null,
        description = null,
        enabled     = enabled,
        iconBytes   = null,
        sizeBytes   = 0,
    )

    private fun entry(name: String, required: Boolean, folder: String = "mods") =
        BuildEntry(path = "$folder/$name", key = name, sha1 = "0".repeat(40), size = 0, optional = !required)

    private fun byPath(vararg entries: BuildEntry): (InstalledContent) -> BuildEntry? = { row -> entries.firstOrNull { it.path == row.packPath() } }

    // -- one row --------------------------------------------------------------

    @Test
    fun `a detached instance owns its mods outright`() {
        val rules = contentRowRules(content("sodium.jar"), entry = null, userOwned = true, optionalEnabled = null)
        assertTrue(rules.showToggle)
        assertTrue(rules.canDelete)
        assertFalse(rules.optional, "with no pack entry the toggle is a rename on disk")
        assertTrue(rules.effectiveEnabled)
    }

    @Test
    fun `a required pack mod cannot be touched`() {
        val rules = contentRowRules(
            content("core.jar", enabled = false),
            entry           = entry("core.jar", required = true),
            userOwned       = false,
            optionalEnabled = null,
        )
        assertFalse(rules.showToggle, "you cannot disable what the pack mandates")
        assertFalse(rules.canDelete)
        assertTrue(rules.effectiveEnabled, "a required mod reads as on even while the file says otherwise")
    }

    @Test
    fun `an optional pack mod toggles through the pack, not the disk`() {
        val rules = contentRowRules(
            content("shaders.jar"),
            entry           = entry("shaders.jar", required = false),
            userOwned       = false,
            optionalEnabled = false,
        )
        assertTrue(rules.showToggle)
        assertTrue(rules.optional, "the write goes to optional content, which the list renders from")
        assertFalse(rules.canDelete, "the pack still owns the file")
        assertFalse(rules.effectiveEnabled, "the pack's state wins over the name on disk")
    }

    @Test
    fun `an optional mod with no pack state yet falls back to the file`() {
        // The files on disk are switched behind it. Until the pack state carries
        // an entry, what the scan saw is the honest answer.
        val rules = contentRowRules(
            content("extras.jar", enabled = false),
            entry           = entry("extras.jar", required = false),
            userOwned       = false,
            optionalEnabled = null,
        )
        assertFalse(rules.effectiveEnabled)
    }

    @Test
    fun `cosmetics stay user-managed on a tracked instance`() {
        for (kind in listOf(ContentKind.ResourcePack, ContentKind.ShaderPack)) {
            val rules = contentRowRules(content("pretty.zip", kind = kind), null, userOwned = false, optionalEnabled = null)
            assertTrue(rules.canDelete, "$kind is not part of the pack contract")
        }
    }

    @Test
    fun `a tracked mod the pack does not list is display-only`() {
        // A Modrinth or SC instance: nothing curates the row here, and the
        // instance is not the user's to edit until it is detached.
        val rules = contentRowRules(content("stray.jar"), entry = null, userOwned = false, optionalEnabled = null)
        assertFalse(rules.showToggle)
        assertFalse(rules.canDelete)
    }

    @Test
    fun `a pack mod the rules have something to say about carries it and keeps its switch`() {
        val core = entry("core.jar", required = true)
        val rules = contentRowRules(
            content("alt.jar"),
            entry           = entry("alt.jar", required = false),
            userOwned       = false,
            optionalEnabled = true,
            problems        = listOf(EntryProblem.ConflictsWith(core)),
        )
        assertTrue(rules.showToggle, "the player may still turn it either way")
        assertEquals(EntryProblem.ConflictsWith(core), rules.problem)
    }

    @Test
    fun `a row the pack does not curate carries no problem`() {
        val rules = contentRowRules(
            content("stray.jar"),
            entry           = null,
            userOwned       = true,
            optionalEnabled = null,
            problems        = listOf(EntryProblem.NeedsDisabled(entry("lib.jar", required = false))),
        )
        assertNull(rules.problem)
    }

    // -- the list -------------------------------------------------------------

    private val items = listOf(
        content("sodium.jar"),
        content("iris.jar"),
        content("faithful.zip", kind = ContentKind.ResourcePack),
        content("complementary.zip", kind = ContentKind.ShaderPack),
    )

    @Test
    fun `the filter chips narrow by kind`() {
        assertEquals(4, filterContent(items, "", ContentFilter.All).size)
        assertEquals(2, filterContent(items, "", ContentFilter.Mods).size)
        assertEquals(1, filterContent(items, "", ContentFilter.ResourcePacks).size)
        assertEquals(1, filterContent(items, "", ContentFilter.ShaderPacks).size)
    }

    @Test
    fun `search matches the shown name and the file name, either case`() {
        assertEquals(listOf("sodium.jar"), filterContent(items, "SODIUM", ContentFilter.All).map { it.fileName })
        assertEquals(listOf("faithful.zip"), filterContent(items, "faith", ContentFilter.All).map { it.fileName })
        // The whole result, not one entry picked out of it: a search that stopped
        // narrowing would still contain the one it was asked about.
        assertEquals(listOf("sodium.jar", "iris.jar"), filterContent(items, ".jar", ContentFilter.All).map { it.fileName })
        assertEquals(emptyList(), filterContent(items, "nothing-like-this", ContentFilter.All))
    }

    /** A pack put in from the catalogue was listed as `Better-Leaves` out of its file name, and could not be found by its own. */
    @Test
    fun `a resource pack is called what its project is called, and found by it, and a mod names itself`() {
        val leaves = content("Better-Leaves-9.6.zip", kind = ContentKind.ResourcePack)
        val project = ProjectDetails(source = "test", id = "p", slug = "", title = "Motschen's Better Leaves")

        assertEquals("Motschen's Better Leaves", contentName(leaves, project))
        assertEquals("Better-Leaves-9.6", contentName(leaves, null), "one no source knows goes by its file")
        assertEquals("sodium", contentName(content("sodium.jar"), project))
        assertEquals(
            listOf("Better-Leaves-9.6.zip"),
            filterContent(items + leaves, "motschen", ContentFilter.All, nameOf = { contentName(it, project) }).map { it.fileName }.filter { it.startsWith("Better") },
        )
    }

    @Test
    fun `a pack's own resource pack is called and drawn as its build has it, before its project, and a mod is not`() {
        val leaves = content("Better-Leaves-9.6.zip", kind = ContentKind.ResourcePack)
        val named = entry("Better-Leaves-9.6.zip", required = true, folder = "resourcepacks").copy(title = "Leaves of the pack", iconUrl = "https://example.org/leaves.png")
        val project = ProjectDetails(source = "test", id = "p", slug = "", title = "Motschen's Better Leaves")

        assertEquals("Leaves of the pack", contentName(leaves, project, named))
        assertEquals("Motschen's Better Leaves", contentName(leaves, project, named.copy(title = " ")), "an entry with no name says nothing")
        val mod = entry("sodium.jar", required = true).copy(title = "Sodium of the pack", iconUrl = "https://example.org/sodium.png")
        assertEquals("sodium", contentName(content("sodium.jar"), null, mod))

        val icons = iconsOf(BuildContents(listOf(named, mod, entry("dark.zip", required = true, folder = "shaderpacks"))))
        assertEquals(setOf(leaves.selectionKey()), icons.keys)
        assertEquals("https://example.org/leaves.png", (icons.values.single() as ContentIconState.Url).url)
        assertEquals(emptyMap(), iconsOf(null))
    }

    @Test
    fun `filter and search compose`() {
        assertEquals(emptyList(), filterContent(items, "sodium", ContentFilter.ShaderPacks))
    }

    @Test
    fun `the optional axis narrows to what the pack leaves up to the player`() {
        // The section says what kind of thing a row is; this says whether the
        // player may turn it off. Separate questions, and they compose.
        val optional = setOf("sodium.jar")
        val only = ContentFilters(optionalOnly = true)

        assertEquals(
            listOf("sodium.jar"),
            filterContent(items, "", ContentFilter.All, only, optional).map { it.fileName },
        )
        assertEquals(
            emptyList(),
            filterContent(items, "", ContentFilter.ShaderPacks, only, optional),
            "a shader pack is never the pack's optional content",
        )
        assertEquals(
            emptyList(),
            filterContent(items, "iris", ContentFilter.All, only, optional),
            "the search still applies inside the axis",
        )
        assertEquals(
            emptyList(),
            filterContent(items, "", ContentFilter.All, only, emptySet()),
            "no contents means nothing is curated, which is empty rather than everything",
        )
    }

    @Test
    fun `the state axis reads the row, not the file name`() {
        // An optional mod switched off is off in the record before its file
        // is switched, and the list has to agree with the switch beside it.
        val offByRecord = setOf("sodium.jar")
        val shown = filterContent(
            items       = items,
            query       = "",
            filter      = ContentFilter.All,
            filters     = ContentFilters(status = ContentStatus.Disabled),
            effectiveOn = { it.fileName !in offByRecord },
        )

        assertEquals(listOf("sodium.jar"), shown.map { it.fileName })
    }

    @Test
    fun `the owner axis separates what the pack ships from what the player added`() {
        val packContent = setOf(
            contentKey(ContentKind.Mod, "sodium.jar"),
            contentKey(ContentKind.ResourcePack, "faithful.zip"),
        )

        assertEquals(
            listOf("sodium.jar", "faithful.zip"),
            filterContent(items, "", ContentFilter.All, ContentFilters(owner = ContentOwner.Pack), packKeys = packContent)
                .map { it.fileName },
        )
        assertEquals(
            listOf("iris.jar", "complementary.zip"),
            filterContent(items, "", ContentFilter.All, ContentFilters(owner = ContentOwner.User), packKeys = packContent)
                .map { it.fileName },
        )
    }

    @Test
    fun `the same file name in two folders is two different rows`() {
        // The pack ships a mod called pack.jar; the player drops a resource pack
        // called pack.jar. Matching on the name alone would hand the player's file
        // to the pack.
        val both = listOf(
            content("pack.jar", ContentKind.Mod),
            content("pack.jar", ContentKind.ResourcePack),
        )
        val packContent = setOf(contentKey(ContentKind.Mod, "pack.jar"))

        assertEquals(
            listOf(ContentKind.Mod),
            filterContent(both, "", ContentFilter.All, ContentFilters(owner = ContentOwner.Pack), packKeys = packContent)
                .map { it.kind },
        )
        assertEquals(
            listOf(ContentKind.ResourcePack),
            filterContent(both, "", ContentFilter.All, ContentFilters(owner = ContentOwner.User), packKeys = packContent)
                .map { it.kind },
        )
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

    @Test
    fun `the axes compose, and the count of active ones is what the trigger badges`() {
        val filters = ContentFilters(optionalOnly = true, status = ContentStatus.Enabled, owner = ContentOwner.Pack)
        assertEquals(3, filters.activeCount)
        assertEquals(0, ContentFilters().activeCount)
        assertTrue(ContentFilters().isEmpty)

        val shown = filterContent(
            items         = items,
            query         = "",
            filter        = ContentFilter.Mods,
            filters       = filters,
            optionalNames = setOf("sodium.jar", "iris.jar"),
            packKeys      = setOf(contentKey(ContentKind.Mod, "sodium.jar")),
            effectiveOn   = { true },
        )
        assertEquals(listOf("sodium.jar"), shown.map { it.fileName }, "optional AND on AND the pack's AND a mod")
    }

    // -- a selection ----------------------------------------------------------

    @Test
    fun `the pack's share of a selection is what blocks an action`() {
        val named = byPath(entry("core.jar", required = true), entry("shaders.jar", required = false))
        val picked = listOf(
            content("core.jar"),      // pack-owned, required
            content("shaders.jar"),   // pack-owned, but the user may flip it
            content("stray.jar"),     // tracked instance, unlisted: still not the user's
            content("faithful.zip", kind = ContentKind.ResourcePack),
        )
        assertEquals(2, lockedCount(picked, userOwns = { false }, entryOf = named))
        assertEquals(0, lockedCount(picked, userOwns = { true }, entryOf = named), "detaching hands everything back")
    }

    // -- resource packs the pack ships ----------------------------------------

    private fun pack(name: String, required: Boolean) = entry(name, required, "resourcepacks")

    @Test
    fun `a resource pack the pack requires stays on and stays the pack's`() {
        val rules = contentRowRules(
            content("faithful.zip", kind = ContentKind.ResourcePack, enabled = false),
            entry = pack("faithful.zip", required = true),
            userOwned = false,
            optionalEnabled = null,
        )
        assertTrue(rules.effectiveEnabled)
        assertFalse(rules.showToggle)
        assertFalse(rules.canDelete, "the next sync would only put it back")
    }

    @Test
    fun `a resource pack a source marks as optional has no switch and stays the pack's`() {
        val entry = pack("faithful.zip", required = false)
        val row = content("faithful.zip", kind = ContentKind.ResourcePack)
        val rules = contentRowRules(row, entry = entry, userOwned = false, optionalEnabled = null)
        assertFalse(rules.showToggle)
        assertFalse(rules.optional)
        assertFalse(rules.canDelete)
        assertTrue(rules.effectiveEnabled)
        assertEquals(1, lockedCount(listOf(row), userOwns = { false }, entryOf = byPath(entry)))
    }

    @Test
    fun `a resource pack the player added stays theirs on a tracked pack`() {
        val rules = contentRowRules(content("mine.zip", kind = ContentKind.ResourcePack), null, userOwned = false, optionalEnabled = null)
        assertFalse(rules.showToggle, "it is selected in the game")
        assertTrue(rules.canDelete)
        assertFalse(rules.optional)
    }

    /** A pack is selected in the game, and lying in its folder it does nothing. A detached pack is no different. */
    @Test
    fun `no resource or shader pack has a switch, whoever owns it, and a mod of the player's does`() {
        for (kind in ContentKind.entries) {
            val rules = contentRowRules(content("mine", kind = kind), null, userOwned = true, optionalEnabled = null)
            assertEquals(kind == ContentKind.Mod, rules.showToggle, "$kind")
            assertTrue(rules.canDelete)
        }
    }

    /**
     * Offline, or with a build its source retired, the contents that say which of
     * the pack's files may be switched cannot be read, and every one of them read as
     * the player's own: a required one had a raw switch and a delete.
     */
    @Test
    fun `without its contents a pack's own resource pack is locked, shown as it lies, and blocks an action`() {
        val packs = content("faithful.zip", kind = ContentKind.ResourcePack, enabled = false)
        val mine = content("mine.zip", kind = ContentKind.ResourcePack)

        val rules = contentRowRules(packs, entry = null, userOwned = false, optionalEnabled = null, packFile = true)

        assertFalse(rules.showToggle)
        assertFalse(rules.canDelete, "the next sync would put it back")
        assertFalse(rules.effectiveEnabled, "what is known is what is on disk")
        assertEquals(
            1,
            lockedCount(
                listOf(packs, mine), userOwns = { false }, entryOf = { null },
                packFiles = setOf(contentKey(ContentKind.ResourcePack, "faithful.zip")),
            ),
        )
    }

    @Test
    fun `the question before an update names each project with the version it leaves and the one it gets`() {
        fun update(file: String, from: String?, to: String) = ContentRef(ContentKind.Mod, file).let {
            it to ModUpdate(it, from, projectId = file, versionId = to, versionNumber = to, versionType = "release", fileName = file, url = "", sha1 = "", sizeBytes = 0)
        }
        val rows = listOf(content("sodium.jar"), content("iris.jar"), content("Defrosted.jar"))
        assertEquals("Defrosted: v1.4.1 → v1.5\nsodium: 0.6.13", updateLines(rows, mapOf(update("sodium.jar", null, "0.6.13"), update("Defrosted.jar", "v1.4.1", "v1.5"))))
    }
}
