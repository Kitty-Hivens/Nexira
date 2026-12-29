package dev.hivens.pack.apply

import java.nio.file.Path
import dev.hivens.manifest.FileManifest
import dev.hivens.manifest.FileData
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import dev.hivens.files.AtomicFiles
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PackSnapshotServiceTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun instance(dir: String) = PackInstance(
        id = "1",
        packRef = PackReference(PackOrigin("Mirror"), "pack", "5"),
        displayName = dir,
        instanceDirName = dir,
        createdAtEpoch = 0L,
        pinnedPackVersion = "5",
    )

    @Test
    fun `capture then restore round-trips the pre-update bytes and record`() {
        val dataDir = Files.createTempDirectory("snap")
        val dir = "inst"
        val clientDir = dataDir.resolve("instances").resolve(dir)
        val modsDir = clientDir.resolve("mods")
        Files.createDirectories(modsDir)
        Files.writeString(modsDir.resolve("a.jar"), "old-a")
        val svc = PackSnapshotService(dataDir, json)
        val managed = setOf("mods/a.jar", "mods/b.jar")
        val snap = svc.capture(clientDir, instance(dir), managed, "s1", 1L)

        // Apply: replace a (new inode, like ATOMIC_MOVE), add b.
        Files.delete(modsDir.resolve("a.jar"))
        Files.writeString(modsDir.resolve("a.jar"), "new-a")
        Files.writeString(modsDir.resolve("b.jar"), "new-b")

        val restored = svc.restore(clientDir, dir, snap.id, managed)

        assertEquals("old-a", Files.readString(modsDir.resolve("a.jar")), "captured file restored")
        assertFalse(Files.exists(modsDir.resolve("b.jar")), "apply-added file removed")
        assertEquals("1", restored.id, "pre-update record returned")
    }

    /**
     * The roster is not a manifest path, so the scan never lists it and a restore
     * driven by the manifest cannot put it back. Left behind, it names the build
     * that was rolled back FROM, and on an instance whose registry holds no
     * baseline to outrank it, that file IS the next launch's delete list: the sweep
     * reads it and removes the restored build's own mods.
     */
    @Test
    fun `a rollback puts back the roster of the build it restores`() {
        val dataDir = Files.createTempDirectory("snap-roster")
        val dir = "inst"
        val clientDir = dataDir.resolve("instances").resolve(dir)
        val modsDir = clientDir.resolve("mods")
        Files.createDirectories(modsDir)
        Files.writeString(modsDir.resolve("a.jar"), "old-a")
        Files.writeString(clientDir.resolve(".nexira-mods"), "a.jar\na.jar.disabled")
        Files.writeString(clientDir.resolve(".nexira-sync-source"), "mirror")
        val svc = PackSnapshotService(dataDir, json)
        val managed = setOf("mods/a.jar", "mods/b.jar")
        val snap = svc.capture(clientDir, instance(dir), managed, "s1", 1L)

        // The apply: a.jar is replaced, b.jar arrives, and the roster is rewritten
        // to name the new build.
        //
        // The roster goes through AtomicFiles because that is how the sync publishes
        // it, and the distinction is the one the capture rests on: a hardlink holds
        // the pre-update bytes only while the writer replaces the file (a new inode)
        // rather than truncating it in place, which would rewrite the snapshot's
        // copy along with the live one.
        Files.delete(modsDir.resolve("a.jar"))
        Files.writeString(modsDir.resolve("a.jar"), "new-a")
        Files.writeString(modsDir.resolve("b.jar"), "new-b")
        AtomicFiles.writeString(clientDir.resolve(".nexira-mods"), "a.jar\na.jar.disabled\nb.jar\nb.jar.disabled")

        svc.restore(clientDir, dir, snap.id, managed)

        assertEquals(
            listOf("a.jar", "a.jar.disabled"),
            Files.readAllLines(clientDir.resolve(".nexira-mods")).filter { it.isNotBlank() },
            "the roster has to describe the build that is now on disk, not the one undone",
        )
        assertEquals("mirror", Files.readString(clientDir.resolve(".nexira-sync-source")).trim())
    }

    /** An instance that had no roster when it was captured must not get one invented for it. */
    @Test
    fun `a snapshot taken without a roster restores without inventing one`() {
        val dataDir = Files.createTempDirectory("snap-no-roster")
        val dir = "inst"
        val clientDir = dataDir.resolve("instances").resolve(dir)
        val modsDir = clientDir.resolve("mods")
        Files.createDirectories(modsDir)
        Files.writeString(modsDir.resolve("a.jar"), "old-a")
        val svc = PackSnapshotService(dataDir, json)
        val snap = svc.capture(clientDir, instance(dir), setOf("mods/a.jar"), "s1", 1L)

        svc.restore(clientDir, dir, snap.id, setOf("mods/a.jar"))

        assertFalse(
            Files.exists(clientDir.resolve(".nexira-mods")),
            "nothing was captured, so there is nothing to put back",
        )
    }

    /**
     * An instance installed before the roster existed has none to capture, and the
     * update is what writes the first one. That roster names the build being undone,
     * so a rollback that kept it would hand the next launch a delete list for the
     * wrong build on exactly the instance with no baseline to outrank it.
     */
    @Test
    fun `a rollback removes the roster the update wrote when the snapshot had none`() {
        val dataDir = Files.createTempDirectory("snap-roster-born")
        val dir = "inst"
        val clientDir = dataDir.resolve("instances").resolve(dir)
        val modsDir = clientDir.resolve("mods")
        Files.createDirectories(modsDir)
        Files.writeString(modsDir.resolve("a.jar"), "old-a")
        val svc = PackSnapshotService(dataDir, json)
        val managed = setOf("mods/a.jar", "mods/b.jar")
        val snap = svc.capture(clientDir, instance(dir), managed, "s1", 1L)

        Files.writeString(modsDir.resolve("b.jar"), "new-b")
        AtomicFiles.writeString(clientDir.resolve(".nexira-mods"), "b.jar\nb.jar.disabled")
        AtomicFiles.writeString(clientDir.resolve(".nexira-sync-source"), "mirror")

        svc.restore(clientDir, dir, snap.id, managed)

        assertFalse(Files.exists(clientDir.resolve(".nexira-mods")), "the update's roster goes with the update")
        assertFalse(Files.exists(clientDir.resolve(".nexira-sync-source")), "so does the marker it wrote")
        assertEquals("old-a", Files.readString(modsDir.resolve("a.jar")))
    }

    /**
     * An update replaces a linked file with a regular one by moving its download over
     * the link. The rollback found that file where the link had been and gave up, so
     * a failed update stayed half applied.
     */
    @Test
    fun `a link the update replaced with a file comes back as the link`() {
        val dataDir = Files.createTempDirectory("snap-link")
        val dir = "inst"
        val clientDir = dataDir.resolve("instances").resolve(dir)
        val config = Files.createDirectories(clientDir.resolve("config"))
        val shared = Files.createTempDirectory("shared").resolve("a.txt").also { Files.writeString(it, "shared") }
        Files.createSymbolicLink(config.resolve("a.txt"), shared)
        val svc = PackSnapshotService(dataDir, json)
        val managed = setOf("config/a.txt")
        val snap = svc.capture(clientDir, instance(dir), managed, "s1", 1L)

        val part = config.resolve("a.txt.part").also { Files.writeString(it, "the update's") }
        Files.move(part, config.resolve("a.txt"), StandardCopyOption.REPLACE_EXISTING)
        assertFalse(Files.isSymbolicLink(config.resolve("a.txt")))

        svc.restore(clientDir, dir, snap.id, managed)

        assertTrue(Files.isSymbolicLink(config.resolve("a.txt")))
        assertEquals(shared, Files.readSymbolicLink(config.resolve("a.txt")))
        assertEquals("shared", Files.readString(shared), "what it points at was never touched")
    }

    /** What a launcher from before folders, links and the reattach mark reads of a snapshot. */
    @Serializable
    private data class OlderRecord(
        val id: String,
        val createdAtEpoch: Long,
        val fromVersion: String?,
        val instance: PackInstance,
        val capturedPaths: List<String>,
    )

    /**
     * An older launcher ignores what it does not know, so it would delete the folders
     * and links a snapshot holds and put a reattach back onto its source. It has to
     * refuse such a snapshot instead, and keep reading an ordinary one.
     */
    @Test
    fun `an older launcher refuses a snapshot it cannot restore whole and reads an ordinary one`() {
        val dataDir = Files.createTempDirectory("snap-format")
        val dir = "inst"
        val clientDir = dataDir.resolve("instances").resolve(dir)
        Files.createDirectories(clientDir.resolve("mods/folder"))
        Files.writeString(clientDir.resolve("mods/a.jar"), "a")
        val svc = PackSnapshotService(dataDir, json)
        svc.capture(clientDir, instance(dir), setOf("mods/a.jar"), "plain", 1L)
        svc.capture(clientDir, instance(dir), setOf("mods/a.jar", "mods/folder"), "folders", 2L)
        svc.capture(clientDir, instance(dir), setOf("mods/a.jar"), "reattach", 3L, reattach = true)
        fun read(id: String) = json.decodeFromString(
            OlderRecord.serializer(),
            Files.readString(dataDir.resolve("snapshots").resolve(dir).resolve(id).resolve("snapshot.json")),
        )

        assertEquals(listOf("mods/a.jar"), read("plain").capturedPaths)
        assertFailsWith<SerializationException> { read("folders") }
        assertFailsWith<SerializationException> { read("reattach") }
        assertEquals(3, svc.list(dir).size, "this launcher reads all three")
    }

    /**
     * Both file lists are optional to the decoder. Read as "nothing was captured", a
     * record with neither would have the restore delete every managed file of the
     * pack, put nothing back and report success.
     */
    @Test
    fun `a record that names no file list is refused and the pack is left alone`() {
        val dataDir = Files.createTempDirectory("snap-no-list")
        val dir = "inst"
        val clientDir = dataDir.resolve("instances").resolve(dir)
        Files.createDirectories(clientDir.resolve("mods"))
        Files.writeString(clientDir.resolve("mods/a.jar"), "a")
        val svc = PackSnapshotService(dataDir, json)
        svc.capture(clientDir, instance(dir), setOf("mods/a.jar"), "s1", 1L, reattach = true)
        val file = dataDir.resolve("snapshots").resolve(dir).resolve("s1").resolve("snapshot.json")
        val stripped = JsonObject(json.parseToJsonElement(Files.readString(file)).jsonObject - "capturedFiles" - "capturedPaths")
        Files.writeString(file, stripped.toString())

        assertFailsWith<SerializationException> { svc.restore(clientDir, dir, "s1", setOf("mods/a.jar")) }
        assertEquals("a", Files.readString(clientDir.resolve("mods/a.jar")), "nothing was deleted")
        assertTrue(svc.list(dir).isEmpty(), "it is not offered as a rollback either")
        assertFalse(svc.takenByReattach(dir, "s1"))
    }

    @Test
    fun `restore throws when a captured snapshot file is missing`() {
        val dataDir = Files.createTempDirectory("snap2")
        val dir = "inst"
        val clientDir = dataDir.resolve("instances").resolve(dir)
        val modsDir = clientDir.resolve("mods")
        Files.createDirectories(modsDir)
        Files.writeString(modsDir.resolve("a.jar"), "old-a")
        val svc = PackSnapshotService(dataDir, json)
        val snap = svc.capture(clientDir, instance(dir), setOf("mods/a.jar"), "s1", 1L)

        // Corrupt the snapshot: drop its stored copy of the captured file.
        Files.delete(dataDir.resolve("snapshots").resolve(dir).resolve("s1").resolve("files").resolve("mods").resolve("a.jar"))

        val ex = assertFailsWith<SnapshotRestoreException> {
            svc.restore(clientDir, dir, snap.id, setOf("mods/a.jar"))
        }
        assertTrue(ex.failures.any { it.contains("mods/a.jar") }, "names the unresolved path")
    }

    private fun Path.put(relative: String, text: String) = apply {
        val file = resolve(relative)
        Files.createDirectories(file.parent)
        AtomicFiles.writeString(file, text)
    }

    private fun placedBy(vararg paths: String) = FileManifest(files = paths.associateWith { FileData(sha1 = "h") })

    /** The restore ran over the world a build shipped, and hours played in it went back to the day of the update. */
    @Test
    fun `a chosen restore leaves a world that stands and an undone update puts it back`() {
        val dataDir = Files.createTempDirectory("snap-world")
        val clientDir = dataDir.resolve("instances/inst")
        val svc = PackSnapshotService(dataDir, json)
        val managed = setOf("mods/a.jar", "saves/Hub/level.dat", "saves/New/level.dat")
        clientDir.put("mods/a.jar", "old").put("saves/Hub/level.dat", "day 1")
        svc.capture(clientDir, instance("inst"), managed, "s1", 1L)
        clientDir.put("mods/a.jar", "new").put("saves/Hub/level.dat", "day 90").put("saves/New/level.dat", "played")

        svc.restore(clientDir, "inst", "s1", managed, chosen = true)
        assertEquals("old", Files.readString(clientDir.resolve("mods/a.jar")))
        assertEquals("day 90", Files.readString(clientDir.resolve("saves/Hub/level.dat")))
        assertEquals("played", Files.readString(clientDir.resolve("saves/New/level.dat")), "a world a later build brought is played too")

        svc.restore(clientDir, "inst", "s1", managed)
        assertEquals("day 1", Files.readString(clientDir.resolve("saves/Hub/level.dat")))
        assertFalse(Files.exists(clientDir.resolve("saves/New/level.dat")))
    }

    /**
     * Two builds later the pack ships a file the player had put there. The snapshot of
     * the first build does not hold it, so a restore took it for the pack's and removed it.
     */
    @Test
    fun `a chosen restore gives back the file a player had before a later build shipped its like`() {
        val dataDir = Files.createTempDirectory("snap-players")
        val clientDir = dataDir.resolve("instances/inst")
        val svc = PackSnapshotService(dataDir, json)
        val first = instance("inst").copy(installedManifest = placedBy("mods/a.jar"))
        clientDir.put("mods/a.jar", "1")
        svc.capture(clientDir, first, setOf("mods/a.jar"), "s1", 1L)
        clientDir.put("mods/a.jar", "2").put("config/mine.txt", "the player's")
        val all = setOf("mods/a.jar", "mods/b.jar", "config/mine.txt")
        svc.capture(clientDir, first, all, "s2", 2L)
        clientDir.put("config/mine.txt", "the pack's").put("mods/b.jar", "b")
        svc.capture(clientDir, first.copy(installedManifest = placedBy(*all.toTypedArray())), all, "s3", 3L)

        svc.restore(clientDir, "inst", "s1", all, chosen = true)

        assertEquals("1", Files.readString(clientDir.resolve("mods/a.jar")))
        assertEquals("the player's", Files.readString(clientDir.resolve("config/mine.txt")))
        assertFalse(Files.exists(clientDir.resolve("mods/b.jar")), "what the later build placed goes with it")
    }

    /** The game truncates its options and its mods their configs, and a snapshot that held the same file changed with them. */
    @Test
    fun `what the game writes in place after a snapshot and after a restore does not reach the snapshot`() {
        val dataDir = Files.createTempDirectory("snap-in-place")
        val clientDir = dataDir.resolve("instances/inst")
        val svc = PackSnapshotService(dataDir, json)
        val config = clientDir.resolve("config/a.toml")
        val managed = setOf("config/a.toml")
        clientDir.put("config/a.toml", "as it was")
        svc.capture(clientDir, instance("inst"), managed, "s1", 1L)

        repeat(2) {
            Files.writeString(config, "played")
            svc.restore(clientDir, "inst", "s1", managed)
            assertEquals("as it was", Files.readString(config))
        }
    }
}
