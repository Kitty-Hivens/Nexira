package dev.hivens.pack.content

import kotlinx.coroutines.test.runTest
import java.io.ByteArrayOutputStream
import java.nio.file.AccessDeniedException
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermission
import java.security.MessageDigest
import java.util.jar.Attributes
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import java.util.jar.Manifest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ModRosterTest {

    private val roster = ModRoster()

    private val temps = mutableListOf<Path>()

    @AfterTest
    fun cleanup() = temps.forEach { it.toFile().deleteRecursively() }

    private fun tempDir(p: String) = Files.createTempDirectory(p).also { temps.add(it) }

    private fun sha1Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }

    /** An instance of a loader that unpacks as FML does, which is what these tests are about unless one says otherwise. */
    private suspend fun ModRoster.enforce(clientDir: Path, expected: Map<String, String>? = null) = enforce(clientDir, expected, FML)

    private suspend fun ModRoster.inspect(clientDir: Path, expected: Map<String, String>? = null) = inspect(clientDir, expected, FML)

    /** A pack of one required mod and one optional that is off, with the roster an install writes. */
    private fun installed(dir: Path) {
        Files.createDirectories(dir.resolve("mods"))
        Files.write(dir.resolve("mods/req.jar"), "REQUIRED".toByteArray())
        Files.write(dir.resolve("mods/opt.jar.disabled"), "OPTIONAL".toByteArray())
        roster.write(dir, listOf("req.jar", "opt.jar"))
    }

    /**
     * A jar built for real, because the rule under test reads a manifest attribute
     * out of one and the copies it carries. Each name it declares sits [under] a folder
     * of it, its root unless told otherwise, holding [RUNTIME]. The other fixtures here are plain bytes under a `.jar`
     * name, which is all a name comparison ever needed.
     */
    private fun jarDeclaring(vararg contained: String, under: String = "", attribute: String = "ContainedDeps"): ByteArray {
        val manifest = Manifest().apply {
            mainAttributes[Attributes.Name.MANIFEST_VERSION] = "1.0"
            if (contained.isNotEmpty()) mainAttributes.putValue(attribute, contained.joinToString(" "))
        }
        val out = ByteArrayOutputStream()
        JarOutputStream(out, manifest).use { jar ->
            contained.forEach { name ->
                jar.putNextEntry(JarEntry(under + name))
                jar.write(RUNTIME)
                jar.closeEntry()
            }
        }
        return out.toByteArray()
    }

    /** Structurize carries mXparser this way. The library went at every launch, came back at the start, and ended the game as tampered. */
    @Test
    fun `a library unpacked out of META-INF libraries is the pack's, and another under its name is not`() = runTest {
        val dir = tempDir("libraries")
        Files.createDirectories(dir.resolve("mods/1.12.2"))
        Files.write(dir.resolve("mods/structurize.jar"), jarDeclaring("parser.jar", "other.jar", under = "META-INF/libraries/"))
        roster.write(dir, listOf("structurize.jar"))
        Files.write(dir.resolve("mods/1.12.2/parser.jar"), RUNTIME)
        Files.write(dir.resolve("mods/1.12.2/other.jar"), "CHEAT".toByteArray())

        assertEquals(listOf("1.12.2/other.jar"), roster.enforce(dir).removed)
        assertTrue(Files.exists(dir.resolve("mods/1.12.2/parser.jar")))
    }

    @Test
    fun `enforce drops what the pack does not name and keeps what it does`() = runTest {
        val dir = tempDir("enforce")
        installed(dir)

        // A hand-placed jar, one a level down, and the kinds of file that are NOT
        // a way to run code: tooling caches in dot-directories (Connector's remapped
        // jars, our block maps) and a stray temp file.
        Files.write(dir.resolve("mods/wurst.jar"), "CHEAT".toByteArray())
        Files.createDirectories(dir.resolve("mods/extra"))
        Files.write(dir.resolve("mods/extra/hidden.jar"), "CHEAT".toByteArray())
        Files.createDirectories(dir.resolve("mods/.connector/temp"))
        Files.write(dir.resolve("mods/.connector/bobby_mapped.jar"), "CACHE".toByteArray())
        Files.createDirectories(dir.resolve("mods/.nexira-blocks"))
        Files.write(dir.resolve("mods/.nexira-blocks/req.jar.blocks"), "MAP".toByteArray())
        Files.write(dir.resolve("mods/Uranus.jar.tmp"), "PARTIAL".toByteArray())
        // A dot-NAMED jar is not tooling state: the loader reads it like any other.
        Files.write(dir.resolve("mods/.cheat.jar"), "CHEAT".toByteArray())

        val verdict = roster.enforce(dir)

        assertTrue(verdict.verified, "the install wrote a roster, so the check could be made")
        assertFalse(Files.exists(dir.resolve("mods/wurst.jar")), "foreign jar removed")
        assertTrue(
            Files.exists(dir.resolve("mods/extra/hidden.jar")),
            "a subdirectory holding no mod is not a place the loader reads",
        )
        assertTrue(Files.exists(dir.resolve("mods/req.jar")), "pack mod kept")
        assertTrue(
            Files.exists(dir.resolve("mods/opt.jar.disabled")),
            "an optional the user turned off is part of the pack and stays",
        )
        assertTrue(
            Files.exists(dir.resolve("mods/.connector/bobby_mapped.jar")),
            "a loader's own cache is not foreign content, wiping it costs a rebuild and protects nothing",
        )
        assertTrue(Files.exists(dir.resolve("mods/.nexira-blocks/req.jar.blocks")), "block maps survive")
        assertTrue(Files.exists(dir.resolve("mods/Uranus.jar.tmp")), "a non-loadable leftover is not executable")
        assertFalse(
            Files.exists(dir.resolve("mods/.cheat.jar")),
            "a leading dot must not smuggle a jar past the sweep, the loader still loads it",
        )
        assertEquals(
            setOf("wurst.jar", ".cheat.jar"),
            verdict.removed.toSet(),
            "only loadable archives where the loader reads them are touched",
        )
    }

    @Test
    fun `a foreign jar that cannot be deleted leaves the instance unverified`() = runTest {
        // The bypass this pins: mark the file read-only (or deny delete on it) and the
        // sweep's failure used to be swallowed, so the jar stayed AND the launch was
        // treated as verified, which is what hands it a session token.
        val dir = tempDir("blocked")
        installed(dir)

        // Denying the delete is expressed through directory permissions, which is a
        // POSIX notion. Windows models this with ACLs and the test does not apply
        // there. The behaviour under test is platform-independent, what varies is
        // only how one arranges for a delete to fail.
        if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) return@runTest

        val planted = dir.resolve("mods/cheat.jar")
        Files.write(planted, "CHEAT".toByteArray())
        val perms = Files.getPosixFilePermissions(dir.resolve("mods"))
        Files.setPosixFilePermissions(dir.resolve("mods"), setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_EXECUTE))
        try {
            val verdict = roster.enforce(dir)

            assertFalse(verdict.verified, "a jar that refused to go means the instance is not what the pack says")
            assertEquals(listOf("cheat.jar"), verdict.blocked, "and it is named, not silently dropped from the report")
            assertTrue(Files.exists(planted), "the file is still there, that is the point")
        } finally {
            Files.setPosixFilePermissions(dir.resolve("mods"), perms)
        }
    }

    /**
     * The property the pre-spawn seal rests on. The check that decides a launch's
     * session has to precede the sign-in it authorises, and the runtime is
     * provisioned after that, so the two moments are far apart. Asking again has
     * to notice what arrived in between, and "verified" alone does not say so,
     * since the second sweep removes the newcomer and then reports itself clean.
     * Agreement is `removed` being empty, not `verified` being true.
     */
    @Test
    fun `asking a second time reports what arrived in between`() = runTest {
        val dir = tempDir("seal")
        Files.createDirectories(dir.resolve("mods"))
        Files.write(dir.resolve("mods/req.jar"), "GENUINE".toByteArray())
        val baseline = mapOf("req.jar" to sha1Hex("GENUINE".toByteArray()))

        val gate = roster.enforce(dir, baseline)
        assertTrue(gate.verified)
        assertTrue(gate.removed.isEmpty(), "nothing to remove at the gate")

        // The window: a jar dropped in while the runtime provisions.
        Files.write(dir.resolve("mods/freecam.jar"), "CHEAT".toByteArray())

        val seal = roster.enforce(dir, baseline)
        assertEquals(listOf("freecam.jar"), seal.removed, "the second look names the newcomer")
        assertTrue(seal.verified, "and having removed it, calls the instance clean, which is why removed is what the seal reads")
    }

    /**
     * The case the roster file cannot see at all: the name is one the pack
     * declared, so a comparison of names is satisfied by the replacement.
     */
    @Test
    fun `a jar overwritten in place fails the verdict and is not deleted`() = runTest {
        val dir = tempDir("baseline-swap")
        Files.createDirectories(dir.resolve("mods"))
        Files.write(dir.resolve("mods/req.jar"), "CHEAT".toByteArray())
        val baseline = mapOf("req.jar" to sha1Hex("GENUINE".toByteArray()))

        val verdict = roster.enforce(dir, baseline)

        assertFalse(verdict.verified, "the bytes are not the pack's, so no token")
        assertEquals(listOf("req.jar"), verdict.mismatched)
        assertTrue(
            Files.exists(dir.resolve("mods/req.jar")),
            "not deleted, removing it mid-launch leaves the pack incomplete and the repair path is what fixes it",
        )
    }

    /**
     * A jar an antivirus is holding open, or one the previous session has not let
     * go of yet, reads exactly like this. Calling that a mismatch tells the player
     * they swapped a mod, on evidence that is only a failed open.
     */
    @Test
    fun `a jar that cannot be read is reported apart from one that does not match`() = runTest {
        val dir = tempDir("baseline-unreadable")
        Files.createDirectories(dir.resolve("mods"))
        val locked = dir.resolve("mods/req.jar")
        Files.write(locked, "GENUINE".toByteArray())
        Files.write(dir.resolve("mods/opt.jar"), "SWAPPED".toByteArray())
        val genuine = sha1Hex("GENUINE".toByteArray())
        val baseline = mapOf("req.jar" to genuine, "opt.jar" to genuine)

        // The lock, as the reader meets it, whatever the host and whoever runs the
        // tests. Mode bits would not bind root, so arranging it through them left
        // this switched off in container CI.
        val roster = ModRoster { file ->
            if (file == locked) throw AccessDeniedException(file.toString()) else Files.newInputStream(file)
        }
        val verdict = roster.enforce(dir, baseline)

        assertEquals(listOf("req.jar"), verdict.unreadable)
        assertEquals(listOf("opt.jar"), verdict.mismatched, "only the one actually compared is accused")
        assertFalse(verdict.verified, "unchecked is not cleared, it still denies the token")
    }

    /**
     * The whole reason the read-only variant exists: it runs against a live game,
     * where deleting a jar the loader has open breaks the install.
     */
    @Test
    fun `inspect finds what enforce would remove and removes nothing`() = runTest {
        val dir = tempDir("inspect-readonly")
        Files.createDirectories(dir.resolve("mods"))
        Files.write(dir.resolve("mods/req.jar"), "GENUINE".toByteArray())
        Files.write(dir.resolve("mods/freecam.jar"), "CHEAT".toByteArray())
        val baseline = mapOf("req.jar" to sha1Hex("GENUINE".toByteArray()))

        val inspection = roster.inspect(dir, baseline)

        assertEquals(listOf("freecam.jar"), inspection.foreign)
        assertFalse(inspection.isClean)
        assertTrue(Files.exists(dir.resolve("mods/freecam.jar")), "reported, not removed")
        assertTrue(Files.exists(dir.resolve("mods/req.jar")))
    }

    @Test
    fun `inspect sees a jar swapped under a name the pack declared`() = runTest {
        val dir = tempDir("inspect-swap")
        Files.createDirectories(dir.resolve("mods"))
        Files.write(dir.resolve("mods/req.jar"), "CHEAT".toByteArray())
        val baseline = mapOf("req.jar" to sha1Hex("GENUINE".toByteArray()))

        val inspection = roster.inspect(dir, baseline)

        assertEquals(listOf("req.jar"), inspection.mismatched)
        assertTrue(inspection.foreign.isEmpty(), "the name is one the pack declared")
        assertFalse(inspection.isClean)
    }

    @Test
    fun `inspect is clean on an untouched instance and reports an absent roster`() = runTest {
        val dir = tempDir("inspect-clean")
        Files.createDirectories(dir.resolve("mods"))
        Files.write(dir.resolve("mods/req.jar"), "GENUINE".toByteArray())
        val baseline = mapOf("req.jar" to sha1Hex("GENUINE".toByteArray()))

        val clean = roster.inspect(dir, baseline)
        assertTrue(clean.isClean)
        assertTrue(clean.checkable)

        // No baseline and no roster file: nothing to hold it to, which must not
        // arrive as a clean bill of health.
        val blind = roster.inspect(tempDir("inspect-blind"), expected = null)
        assertFalse(blind.checkable)
    }

    /**
     * A toggle flip during a session renames a jar between its two roster names.
     * Both are declared, so the scan has nothing to report, otherwise turning an
     * optional mod off mid-game would look like tampering.
     */
    @Test
    fun `inspect does not read a toggled optional as foreign`() = runTest {
        val dir = tempDir("inspect-toggle")
        Files.createDirectories(dir.resolve("mods"))
        Files.write(dir.resolve("mods/opt.jar.disabled"), "GENUINE".toByteArray())
        val sha = sha1Hex("GENUINE".toByteArray())
        val baseline = mapOf("opt.jar" to sha, "opt.jar.disabled" to sha)

        val inspection = roster.inspect(dir, baseline)

        assertTrue(inspection.isClean, "a disabled optional is the same bytes under the other declared name")
    }

    @Test
    fun `matching bytes verify, and a foreign jar still goes`() = runTest {
        val dir = tempDir("baseline-ok")
        Files.createDirectories(dir.resolve("mods"))
        Files.write(dir.resolve("mods/req.jar"), "GENUINE".toByteArray())
        Files.write(dir.resolve("mods/freecam.jar"), "CHEAT".toByteArray())
        val baseline = mapOf("req.jar" to sha1Hex("GENUINE".toByteArray()))

        val verdict = roster.enforce(dir, baseline)

        assertTrue(verdict.verified)
        assertTrue(verdict.mismatched.isEmpty())
        assertEquals(listOf("freecam.jar"), verdict.removed)
    }

    /**
     * A name added to the roster file is how one gets a jar past a comparison of
     * names. The baseline is not on disk beside the mods, so the same edit does
     * nothing.
     */
    @Test
    fun `a roster file edited beside the mods does not widen the baseline`() = runTest {
        val dir = tempDir("baseline-outranks")
        Files.createDirectories(dir.resolve("mods"))
        Files.write(dir.resolve("mods/req.jar"), "GENUINE".toByteArray())
        Files.write(dir.resolve("mods/freecam.jar"), "CHEAT".toByteArray())
        Files.write(dir.resolve(".nexira-mods"), "req.jar\nfreecam.jar\n".toByteArray())
        val baseline = mapOf("req.jar" to sha1Hex("GENUINE".toByteArray()))

        val verdict = roster.enforce(dir, baseline)

        assertEquals(listOf("freecam.jar"), verdict.removed, "the file on disk does not get a vote")
        assertTrue(verdict.verified)
    }

    /** An optional mod turned off is the same bytes under another name. */
    @Test
    fun `a disabled optional is not tampering`() = runTest {
        val dir = tempDir("baseline-disabled")
        Files.createDirectories(dir.resolve("mods"))
        Files.write(dir.resolve("mods/opt.jar.disabled"), "GENUINE".toByteArray())
        val sha = sha1Hex("GENUINE".toByteArray())
        val baseline = mapOf("opt.jar" to sha, "opt.jar.disabled" to sha)

        val verdict = roster.enforce(dir, baseline)

        assertTrue(verdict.verified)
        assertTrue(verdict.removed.isEmpty())
    }

    /**
     * Scalar is the case: a coremod that carries a Scala runtime and has FML lay it
     * out under `mods/<mcversion>/` once the game is up. Those files appear after
     * the launch, in the window the session guard watches, and used to read as an
     * instance modifying itself.
     */
    @Test
    fun `what a rostered jar declares it unpacks is not foreign`() = runTest {
        val dir = tempDir("contained-deps")
        Files.createDirectories(dir.resolve("mods/1.12.2"))
        val scalar = jarDeclaring("scala-library-2.11.1.jar", "scala-reflect-2.11.1.jar")
        Files.write(dir.resolve("mods/scalar.jar"), scalar)
        Files.write(dir.resolve("mods/1.12.2/scala-library-2.11.1.jar"), "RUNTIME".toByteArray())
        Files.write(dir.resolve("mods/1.12.2/scala-reflect-2.11.1.jar"), "RUNTIME".toByteArray())
        val baseline = mapOf("scalar.jar" to sha1Hex(scalar))

        val verdict = roster.enforce(dir, baseline)

        assertTrue(verdict.verified)
        assertTrue(verdict.removed.isEmpty(), "the loader unpacked these out of a jar the pack vouches for")
        assertTrue(Files.exists(dir.resolve("mods/1.12.2/scala-library-2.11.1.jar")))
        assertTrue(Files.exists(dir.resolve("mods/1.12.2/scala-reflect-2.11.1.jar")))
    }

    /** How a loader lays its libraries out is its own to say, and what it says lets in the copies of the pack's jars and nothing else. */
    @Test
    fun `a loader nobody here has heard of has its unpacked libraries kept by their bytes`() = runTest {
        val dir = tempDir("unheard")
        Files.createDirectories(dir.resolve("mods/1.21.1"))
        val mod = jarDeclaring("lib.jar", "swapped.jar", under = "carried/", attribute = "Unheard-Libraries")
        Files.write(dir.resolve("mods/mod.jar"), mod)
        Files.write(dir.resolve("mods/1.21.1/lib.jar"), RUNTIME)
        Files.write(dir.resolve("mods/1.21.1/swapped.jar"), "CHEAT".toByteArray())
        val baseline = mapOf("mod.jar" to sha1Hex(mod))
        val unheard = CarriedLibraries("Unheard-Libraries", listOf("carried/"))

        assertEquals(listOf("1.21.1/swapped.jar"), roster.inspect(dir, baseline, unheard).foreign)
        assertEquals(listOf("1.21.1/swapped.jar"), roster.enforce(dir, baseline, unheard).removed)

        assertEquals(listOf("1.21.1/lib.jar"), roster.enforce(dir, baseline, null).removed, "a loader that unpacks nothing put nothing there")
    }

    /** The name a jar declares is no warrant for whatever bytes sit under it. */
    @Test
    fun `other bytes under a name a rostered jar declares are foreign`() = runTest {
        val dir = tempDir("contained-deps-swapped")
        Files.createDirectories(dir.resolve("mods/1.12.2"))
        val scalar = jarDeclaring("scala-library-2.11.1.jar")
        Files.write(dir.resolve("mods/scalar.jar"), scalar)
        Files.write(dir.resolve("mods/1.12.2/scala-library-2.11.1.jar"), "CHEAT".toByteArray())
        val baseline = mapOf("scalar.jar" to sha1Hex(scalar))

        assertEquals(listOf("1.12.2/scala-library-2.11.1.jar"), roster.inspect(dir, baseline).foreign)

        val verdict = roster.enforce(dir, baseline)

        assertEquals(listOf("1.12.2/scala-library-2.11.1.jar"), verdict.removed, "the loader writes the carried copy there again at the start")
    }

    /**
     * The session guard looks while the loader is unpacking, so it can meet a copy
     * half written. Before a launch the same half is a write that never finished,
     * and the loader unpacks only where no file is, so it has to go.
     */
    @Test
    fun `a copy the loader is still writing is foreign only before a launch`() = runTest {
        val dir = tempDir("contained-deps-writing")
        Files.createDirectories(dir.resolve("mods/1.12.2"))
        val scalar = jarDeclaring("scala-library-2.11.1.jar")
        Files.write(dir.resolve("mods/scalar.jar"), scalar)
        Files.write(dir.resolve("mods/1.12.2/scala-library-2.11.1.jar"), RUNTIME.copyOf(3))
        val baseline = mapOf("scalar.jar" to sha1Hex(scalar))

        assertTrue(roster.inspect(dir, baseline).isClean, "the running game's loader is mid-write")

        val verdict = roster.enforce(dir, baseline)

        assertEquals(listOf("1.12.2/scala-library-2.11.1.jar"), verdict.removed)
    }

    /**
     * On a filesystem that ignores case the pack's `JEI.jar` opens the `jei.jar`
     * on disk, and the sync that measured it there planned nothing for it. Where
     * the filesystem keeps case apart a hard link stands in: two names, one entry.
     */
    @Test
    fun `a pack mod on disk under another case of its name is kept`() = runTest {
        val dir = tempDir("case")
        val mods = Files.createDirectories(dir.resolve("mods"))
        Files.write(mods.resolve("jei.jar"), "GENUINE".toByteArray())
        if (!Files.exists(mods.resolve("JEI.jar"))) Files.createLink(mods.resolve("JEI.jar"), mods.resolve("jei.jar"))
        Files.write(mods.resolve("Freecam.jar"), "CHEAT".toByteArray())
        val baseline = mapOf("JEI.jar" to sha1Hex("GENUINE".toByteArray()))

        val verdict = roster.enforce(dir, baseline)

        assertEquals(listOf("Freecam.jar"), verdict.removed, "a name of another case that opens something else is still foreign")
        assertTrue(Files.exists(mods.resolve("jei.jar")), "the pack's own mod stays")
        assertTrue(verdict.verified)
        assertTrue(roster.inspect(dir, baseline).isClean)
    }

    /**
     * The allowance is a set of names, not an exemption for the directory. Both
     * `mods/` and `mods/<mcversion>/` are read by the loader, so a directory-wide
     * pass would be a place to run code from unquestioned.
     */
    @Test
    fun `an undeclared jar beside the unpacked ones is still foreign`() = runTest {
        val dir = tempDir("contained-deps-stranger")
        Files.createDirectories(dir.resolve("mods/1.12.2"))
        val scalar = jarDeclaring("scala-library-2.11.1.jar")
        Files.write(dir.resolve("mods/scalar.jar"), scalar)
        Files.write(dir.resolve("mods/1.12.2/scala-library-2.11.1.jar"), "RUNTIME".toByteArray())
        Files.write(dir.resolve("mods/1.12.2/freecam.jar"), "CHEAT".toByteArray())
        val baseline = mapOf("scalar.jar" to sha1Hex(scalar))

        val verdict = roster.enforce(dir, baseline)

        assertEquals(listOf("1.12.2/freecam.jar"), verdict.removed)
        assertTrue(Files.exists(dir.resolve("mods/1.12.2/scala-library-2.11.1.jar")), "the declared one stays")
    }

    /** Only a jar the roster already names gets a say, or one planted jar would clear the way for others. */
    @Test
    fun `a foreign jar cannot declare its way past the sweep`() = runTest {
        val dir = tempDir("contained-deps-laundering")
        Files.createDirectories(dir.resolve("mods/1.12.2"))
        Files.write(dir.resolve("mods/req.jar"), "GENUINE".toByteArray())
        Files.write(dir.resolve("mods/cheat.jar"), jarDeclaring("payload.jar"))
        Files.write(dir.resolve("mods/1.12.2/payload.jar"), "CHEAT".toByteArray())
        val baseline = mapOf("req.jar" to sha1Hex("GENUINE".toByteArray()))

        val verdict = roster.enforce(dir, baseline)

        assertEquals(setOf("cheat.jar", "1.12.2/payload.jar"), verdict.removed.toSet())
    }

    /**
     * The names are read off the jar each time rather than remembered, so moving
     * the carrier to a build that ships a different runtime version needs nothing
     * here, and what the old build unpacked stops being declared and goes.
     */
    @Test
    fun `moving the carrier to another build re-reads its names and sweeps the old ones`() = runTest {
        val dir = tempDir("contained-deps-bumped")
        Files.createDirectories(dir.resolve("mods/1.12.2"))
        val bumped = jarDeclaring("scala-library-2.11.12.jar")
        Files.write(dir.resolve("mods/scalar.jar"), bumped)
        Files.write(dir.resolve("mods/1.12.2/scala-library-2.11.12.jar"), "RUNTIME".toByteArray())
        // left behind by the build the pack used to pin
        Files.write(dir.resolve("mods/1.12.2/scala-library-2.11.1.jar"), "OLD".toByteArray())
        val baseline = mapOf("scalar.jar" to sha1Hex(bumped))

        val verdict = roster.enforce(dir, baseline)

        assertEquals(listOf("1.12.2/scala-library-2.11.1.jar"), verdict.removed, "the superseded runtime goes")
        assertTrue(Files.exists(dir.resolve("mods/1.12.2/scala-library-2.11.12.jar")), "the one it declares now stays")
    }

    /** A mod switched off unpacks nothing, so it vouches for nothing. */
    @Test
    fun `a disabled carrier does not vouch for what it would have unpacked`() = runTest {
        val dir = tempDir("contained-deps-disabled")
        Files.createDirectories(dir.resolve("mods/1.12.2"))
        val scalar = jarDeclaring("scala-library-2.11.1.jar")
        Files.write(dir.resolve("mods/scalar.jar.disabled"), scalar)
        Files.write(dir.resolve("mods/1.12.2/scala-library-2.11.1.jar"), "LEFTOVER".toByteArray())
        val sha = sha1Hex(scalar)
        val baseline = mapOf("scalar.jar" to sha, "scalar.jar.disabled" to sha)

        val verdict = roster.enforce(dir, baseline)

        assertEquals(listOf("1.12.2/scala-library-2.11.1.jar"), verdict.removed)
    }

    /**
     * IndustrialCraft 2's case: a jar a mod unpacks into a directory of its own
     * choosing. FML reads `mods/` and `mods/<mcversion>/` and neither read
     * recurses, so nothing will load it but the mod that put it there.
     */
    @Test
    fun `an archive in a mod's own directory is not foreign`() = runTest {
        val dir = tempDir("carried")
        Files.createDirectories(dir.resolve("mods/ic2"))
        Files.write(dir.resolve("mods/IndustrialCraft.jar"), "GENUINE".toByteArray())
        Files.write(dir.resolve("mods/ic2/EJML-core-0.26.jar"), "LIB".toByteArray())
        val baseline = mapOf("IndustrialCraft.jar" to sha1Hex("GENUINE".toByteArray()))

        val verdict = roster.enforce(dir, baseline)

        assertTrue(verdict.removed.isEmpty(), "nothing reads a mod's own directory")
        assertTrue(Files.exists(dir.resolve("mods/ic2/EJML-core-0.26.jar")))
    }

    /**
     * CodeChickenCore's dependency loader moves what it finds into
     * `mods/<mcversion>/`, so the pack's own jar ends up somewhere the pack never
     * put it, and the original is gone from the top level.
     */
    @Test
    fun `a pack mod moved down a level by the loader is recognised by its bytes`() = runTest {
        val dir = tempDir("relocated")
        Files.createDirectories(dir.resolve("mods/1.7.10"))
        Files.write(dir.resolve("mods/1.7.10/Baubles-1.7.10-1.0.1.10.jar"), "GENUINE".toByteArray())
        val baseline = mapOf("Baubles-1.7.10-1.0.1.10.jar" to sha1Hex("GENUINE".toByteArray()))

        val verdict = roster.enforce(dir, baseline)

        assertTrue(verdict.removed.isEmpty(), "same name and same bytes as the pack's own mod")
        assertTrue(Files.exists(dir.resolve("mods/1.7.10/Baubles-1.7.10-1.0.1.10.jar")))
    }

    /** The bytes are what the name cannot carry: a swap under a pack name still goes. */
    @Test
    fun `a different jar under a relocated pack name is still foreign`() = runTest {
        val dir = tempDir("relocated-swap")
        Files.createDirectories(dir.resolve("mods/1.7.10"))
        Files.write(dir.resolve("mods/1.7.10/Baubles-1.7.10-1.0.1.10.jar"), "CHEAT".toByteArray())
        val baseline = mapOf("Baubles-1.7.10-1.0.1.10.jar" to sha1Hex("GENUINE".toByteArray()))

        val verdict = roster.enforce(dir, baseline)

        assertEquals(listOf("1.7.10/Baubles-1.7.10-1.0.1.10.jar"), verdict.removed)
    }

    /**
     * The loader moved the pack's own jar down a level, and something is reading it
     * as the launcher looks: an antivirus does exactly that to a file that just
     * appeared. A failed open is not evidence of a swap, so the jar stays where the
     * loader put it and the instance stays unchecked, the way an unreadable jar at
     * the top level does.
     */
    @Test
    fun `a relocated pack mod that cannot be read is kept and leaves the instance unchecked`() = runTest {
        val dir = tempDir("relocated-unreadable")
        Files.createDirectories(dir.resolve("mods/1.7.10"))
        val held = dir.resolve("mods/1.7.10/Baubles-1.7.10-1.0.1.10.jar")
        Files.write(held, "GENUINE".toByteArray())
        val baseline = mapOf("Baubles-1.7.10-1.0.1.10.jar" to sha1Hex("GENUINE".toByteArray()))
        val roster = ModRoster { file ->
            if (file == held) throw AccessDeniedException(file.toString()) else Files.newInputStream(file)
        }

        val verdict = roster.enforce(dir, baseline)

        assertTrue(Files.exists(held), "the pack's own mod is not deleted on the strength of a failed open")
        assertTrue(verdict.removed.isEmpty())
        assertEquals(listOf("1.7.10/Baubles-1.7.10-1.0.1.10.jar"), verdict.unreadable)
        assertFalse(verdict.verified, "unchecked is not cleared, it still denies the token")

        val inspection = roster.inspect(dir, baseline)

        assertTrue(inspection.foreign.isEmpty(), "the session guard does not report it as foreign either")
        assertEquals(listOf("1.7.10/Baubles-1.7.10-1.0.1.10.jar"), inspection.unreadable)
    }

    /** FML unpacks one level down, and reads nothing deeper. */
    @Test
    fun `a declared name deeper than the unpack directory is left alone`() = runTest {
        val dir = tempDir("contained-deps-depth")
        Files.createDirectories(dir.resolve("mods/1.12.2/nested"))
        val scalar = jarDeclaring("scala-library-2.11.1.jar")
        Files.write(dir.resolve("mods/scalar.jar"), scalar)
        Files.write(dir.resolve("mods/1.12.2/nested/scala-library-2.11.1.jar"), "CHEAT".toByteArray())
        val baseline = mapOf("scalar.jar" to sha1Hex(scalar))

        val verdict = roster.enforce(dir, baseline)

        assertTrue(verdict.removed.isEmpty(), "nothing loads from two levels down")
    }

    /** Instances predating the baseline keep the older, weaker answer. */
    @Test
    fun `no baseline falls back to the roster file`() = runTest {
        val dir = tempDir("baseline-absent")
        Files.createDirectories(dir.resolve("mods"))
        Files.write(dir.resolve("mods/req.jar"), "ANY".toByteArray())
        Files.write(dir.resolve(".nexira-mods"), "req.jar\n".toByteArray())

        val verdict = roster.enforce(dir, expected = null)

        assertTrue(verdict.verified, "names are all the old answer has")
        assertTrue(verdict.mismatched.isEmpty())
    }

    @Test
    fun `enforce leaves an instance with no roster alone and reports it unverified`() = runTest {
        val dir = tempDir("no-roster")
        Files.createDirectories(dir.resolve("mods"))
        Files.write(dir.resolve("mods/whatever.jar"), "BYTES".toByteArray())

        val verdict = roster.enforce(dir)

        assertFalse(verdict.verified, "nothing to check against")
        assertTrue(
            Files.exists(dir.resolve("mods/whatever.jar")),
            "an absent roster must not be read as an empty pack, that would wipe a working instance",
        )
        assertTrue(verdict.removed.isEmpty())
    }

    /** A server's pack may bring settings alone. It was taken for one nothing is known of, and its game never got a session. */
    @Test
    fun `a build with no mods is verified while nothing is added to it`() = runTest {
        val dir = tempDir("no-mods")

        assertTrue(roster.enforce(dir, emptyMap()).verified, "no mods folder at all")
        assertTrue(roster.inspect(dir, emptyMap()).isClean)

        Files.createDirectories(dir.resolve("mods"))
        Files.write(dir.resolve("mods/added.jar"), "BYTES".toByteArray())

        assertEquals(listOf("added.jar"), roster.inspect(dir, emptyMap()).foreign)
        assertEquals(listOf("added.jar"), roster.enforce(dir, emptyMap()).removed)
    }

    /**
     * Carpenter's Blocks writes a generated texture cache into its own directory
     * while the game runs. It is a zip, which the 1.7.10 discovery would read as
     * a mod anywhere the loader looks, and this is not one of those places.
     */
    @Test
    fun `a zip a mod generates in its own directory is not foreign`() = runTest {
        val dir = tempDir("generated")
        Files.createDirectories(dir.resolve("mods/carpentersblocks"))
        Files.write(dir.resolve("mods/CarpentersBlocks.jar"), "GENUINE".toByteArray())
        Files.write(
            dir.resolve("mods/carpentersblocks/CarpentersBlocksCachedResources.zip"),
            "TEXTURES".toByteArray(),
        )
        val baseline = mapOf("CarpentersBlocks.jar" to sha1Hex("GENUINE".toByteArray()))

        val verdict = roster.enforce(dir, baseline)

        assertTrue(verdict.removed.isEmpty())
    }

    /** The version directory is read by the loader, so the standard there is unchanged. */
    @Test
    fun `an undeclared jar in the version directory is still foreign`() = runTest {
        val dir = tempDir("version-dir-strict")
        Files.createDirectories(dir.resolve("mods/1.7.10"))
        Files.write(dir.resolve("mods/1.7.10/freecam.jar"), "CHEAT".toByteArray())

        val verdict = roster.enforce(dir, mapOf("req.jar" to sha1Hex("X".toByteArray())))

        assertEquals(listOf("1.7.10/freecam.jar"), verdict.removed)
    }

    /**
     * The shape the archive rule never looked at. Forge adds a directory it finds
     * beside the mods as a candidate and reads it as an unpacked mod, so classes
     * dropped there run, and `.class` is not a name the sweep treats as loadable.
     */
    @Test
    fun `a mod unpacked into a directory beside the mods is foreign`() = runTest {
        val dir = tempDir("exploded")
        Files.createDirectories(dir.resolve("mods/cheat/wurst"))
        Files.write(dir.resolve("mods/cheat/mcmod.info"), "[{\"modid\":\"wurst\"}]".toByteArray())
        Files.write(dir.resolve("mods/cheat/wurst/Main.class"), "CAFEBABE".toByteArray())
        Files.write(dir.resolve("mods/req.jar"), "GENUINE".toByteArray())
        val baseline = mapOf("req.jar" to sha1Hex("GENUINE".toByteArray()))

        val verdict = roster.enforce(dir, baseline)

        assertFalse(verdict.verified, "an unpacked mod must not leave the instance vouched for")
        assertEquals(listOf("cheat"), verdict.blocked)
        assertTrue(Files.exists(dir.resolve("mods/cheat/mcmod.info")), "reported, not deleted")
    }

    /** A directory a mod fills with its own data is not a mod. */
    @Test
    fun `a mod's data directory is not read as an unpacked mod`() = runTest {
        val dir = tempDir("not-exploded")
        Files.createDirectories(dir.resolve("mods/carpentersblocks"))
        Files.write(dir.resolve("mods/carpentersblocks/cache.zip"), "TEXTURES".toByteArray())
        Files.write(dir.resolve("mods/req.jar"), "GENUINE".toByteArray())

        val verdict = roster.enforce(dir, mapOf("req.jar" to sha1Hex("GENUINE".toByteArray())))

        assertTrue(verdict.verified)
        assertTrue(verdict.blocked.isEmpty())
    }

    /** What a reattach takes away is what it listed: the strict reading, removed as measured. */
    @Test
    fun `strays are what the build does not place, and dropping them takes exactly those`() {
        val dir = tempDir("strays")
        Files.createDirectories(dir.resolve("mods/1.7.10"))
        Files.createDirectories(dir.resolve("mods/unpacked"))
        Files.write(dir.resolve("mods/req.jar"), "GENUINE".toByteArray())
        Files.write(dir.resolve("mods/freecam.jar"), "CHEAT".toByteArray())
        Files.write(dir.resolve("mods/1.7.10/own.jar"), "OWN".toByteArray())
        Files.write(dir.resolve("mods/1.7.10/other.jar"), "OTHER".toByteArray())
        Files.write(dir.resolve("mods/unpacked/mcmod.info"), "[]".toByteArray())

        val scan = roster.strays(dir, mapOf("req.jar" to sha1Hex("GENUINE".toByteArray())), setOf("mods/1.7.10/own.jar"))

        assertEquals(listOf("mods/1.7.10/other.jar", "mods/freecam.jar", "mods/unpacked"), scan.strays)
        assertTrue(scan.unreadable.isEmpty())

        val drop = roster.dropStrays(dir, scan.strays + "config/kept.cfg")

        assertEquals(scan.strays, drop.removed)
        assertTrue(drop.blocked.isEmpty())
        assertTrue(Files.exists(dir.resolve("mods/req.jar")))
        assertTrue(Files.exists(dir.resolve("mods/1.7.10/own.jar")), "a path the build places itself is the build's")
    }

    @Test
    fun `the roster names each mod under both of its names`() {
        val dir = tempDir("roster-names")
        roster.write(dir, listOf("b.jar", "a.jar"))

        assertEquals(
            listOf("a.jar", "a.jar.disabled", "b.jar", "b.jar.disabled"),
            Files.readAllLines(dir.resolve(InstanceState.ROSTER)),
        )
    }

    private companion object {
        /** What a jar built by [jarDeclaring] carries under each name it declares. */
        val RUNTIME = "RUNTIME".toByteArray()

        val FML = CarriedLibraries("ContainedDeps", listOf("", "META-INF/libraries/"))
    }
}
