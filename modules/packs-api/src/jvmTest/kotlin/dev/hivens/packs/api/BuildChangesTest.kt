package dev.hivens.packs.api

import kotlin.test.Test
import kotlin.test.assertEquals

/** What one build of a pack changed since another, whatever source both are of. */
class BuildChangesTest {
    private fun entry(path: String, sha1: String = "1", key: String = path, title: String? = null) = BuildEntry(path, key, sha1 = sha1, size = 1, title = title)

    private fun changes(from: List<BuildEntry>, to: List<BuildEntry>) = BuildContents(to).changesSince(BuildContents(from)).entries

    @Test
    fun `a mod is followed by its key through a rename, and one that is the same is no change`() {
        val old = entry("mods/jei-1.jar", "1", key = "jei")
        val new = entry("mods/jei-2.jar", "2", key = "jei")
        val same = entry("mods/same.jar")
        assertEquals(listOf<EntryChange>(EntryChange.Updated(old, new)), changes(listOf(old, same), listOf(new, same)))
    }

    @Test
    fun `a mod whose key moved with its version is followed by its name, where that is one mod's alone`() {
        val old = entry("mods/HUD-mc1.12.2-1.0.jar")
        val new = entry("mods/HUD-mc1.12.2-1.1.jar", "2")
        assertEquals(listOf<EntryChange>(EntryChange.Updated(old, new)), changes(listOf(old), listOf(new)))

        val twin = entry("mods/HUD-mc1.12.2-1.2.jar", "3")
        assertEquals(listOf(EntryChange.Added(new), EntryChange.Added(twin), EntryChange.Removed(old)), changes(listOf(old), listOf(twin, new)))
    }

    @Test
    fun `any other file is followed by its path`() {
        val old = entry("config/a.json", "1", key = "one")
        val new = entry("config/a.json", "2", key = "two")
        val moved = entry("config/b.json", "1", key = "one")
        assertEquals(listOf(EntryChange.Updated(old, new), EntryChange.Added(moved)), changes(listOf(old), listOf(new, moved)))
    }

    @Test
    fun `the changed come first, then the added, then the gone, mods before other files and each by name`() {
        val from = listOf(entry("mods/z.jar"), entry("mods/gone.jar"), entry("options.txt"))
        val to = listOf(entry("mods/z.jar", "2"), entry("mods/b.jar", title = "Zoo"), entry("mods/c.jar", title = "Ant"), entry("options.txt", "2"))
        assertEquals(listOf("mods/z.jar", "mods/c.jar", "mods/b.jar", "mods/gone.jar", "options.txt"), changes(from, to).map { it.entry.path })
    }

    @Test
    fun `builds with one fingerprint hold the same files, and two with none are compared`() {
        val a = listOf(entry("mods/a.jar"))
        val b = listOf(entry("mods/a.jar", "2"))
        assertEquals(emptyList(), BuildContents(b, fingerprint = "f").changesSince(BuildContents(a, fingerprint = "f")).entries)
        assertEquals(1, BuildContents(b).changesSince(BuildContents(a)).entries.size)
    }

    @Test
    fun `it says what each of the two runs on`() {
        val old = CachedManifestSnapshot("1.20.1", "forge", "47", 17)
        val new = old.copy(minecraftVersion = "1.21.1")
        val changes = BuildContents(emptyList(), new).changesSince(BuildContents(emptyList(), old))
        assertEquals(old to new, changes.ranOn to changes.runsOn)
    }
}
