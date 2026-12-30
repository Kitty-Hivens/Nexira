package dev.hivens.pack.content

import dev.hivens.files.AtomicFiles
import dev.hivens.files.DirectoryLock
import dev.hivens.files.deleteTree
import dev.hivens.files.fileOpRetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.Comparator
import java.util.Locale

/**
 * What a pack's build may have in `mods/`, and holding an instance to it. One rule for every source and
 * every moment it is asked at: after a sync, before a launch, during a session and in a reattach.
 *
 * The rule works on names and digests alone. Which files a build ships is the caller's to say, as `mods/`
 * file name to sha1.
 *
 * Only what a loader would take for a mod is judged. Everything else under `mods/` is a mod's own data. What
 * a loader makes of the mods and keeps there is not judged here: the build does not name it, the loader does
 * (`LoaderStart.remade`), and a launch that carries a token removes it for the loader to make again.
 */
class ModRoster(
    /**
     * How a mod is opened to be read. A seam for the case that matters most and is hardest to arrange: a
     * jar that cannot be read. Mode bits do not bind root or some filesystems, so a test that made the
     * file unreadable switched itself off in the containers CI runs in.
     */
    private val openForDigest: (Path) -> InputStream = { Files.newInputStream(it) },
) {
    private val log = LoggerFactory.getLogger(ModRoster::class.java)

    /**
     * Records the names `mods/` may hold as the instance's roster, each of [names] under its own name and
     * its off name, for a launch to hold the instance to with no network.
     *
     * Published whole or not at all, because this file is the next launch's delete list. A truncating
     * write leaves a window where the roster is a prefix of itself, and a prefix reads as a shorter pack:
     * nothing in it carries a count or a digest to disagree with. The sweep would then remove the mods
     * whose names were cut off. A failed write keeps the previous roster, which names a build that was
     * on disk.
     */
    fun write(clientDir: Path, names: Collection<String>) {
        runCatching { AtomicFiles.writeString(clientDir.resolve(InstanceState.ROSTER), OffName.both(names).sorted().joinToString("\n")) }
            .onFailure { log.warn("mods roster: could not write it for {}", clientDir.fileName, it) }
    }

    /**
     * Removes what a loader would read from `mods/` and [expected] does not name, for a sync that has just
     * placed the build. The caller holds [DirectoryLock] for [clientDir].
     *
     * Runs after the download rather than before it: the same end state, without a window in which the
     * instance holds neither the old content nor the new. [carried] is as [enforce] has it.
     */
    fun prune(clientDir: Path, expected: Map<String, String>, carried: CarriedLibraries?) {
        val _ = sweep(clientDir, expected.keys, expected, carried)
    }

    /**
     * Holds an installed instance to the pack it claims to be: deletes everything a loader would read from
     * `mods/` that the pack does not name, and reports whether the check could be made at all.
     *
     * Asked before every spawn and not only on sync, because the gap between two syncs is where a jar gets
     * added by hand. Answered off disk, so an offline launch is held to the same rule.
     *
     * [expected] is the pack's own baseline as `mods/` file name to sha1, from the instance's record. It
     * is what makes the check mean anything: the roster file beside the mods answers by name and lives in
     * a directory its subject can write, so overwriting a named jar, or adding a line to the roster, both
     * pass it. Null falls back to that file, for an instance installed before a baseline was recorded.
     * That is the weaker answer, and deliberate: the alternative is refusing a token to every instance
     * that predates the field. Empty is a build with no mods, and whatever a loader would read is then
     * not of the pack.
     *
     * A file whose name is expected and whose content is not is not deleted, the verdict fails. Removing
     * it mid-launch would leave the pack incomplete, and the repair path is what puts it right.
     *
     * [carried] is how the instance's loader unpacks the libraries its mods carry, null for one that unpacks none.
     * It lets in nothing but the copies the pack's own jars hold, byte for byte.
     */
    suspend fun enforce(clientDir: Path, expected: Map<String, String>?, carried: CarriedLibraries?): RosterVerdict = withContext(Dispatchers.IO) {
        // The baseline outranks the roster file wherever it exists. Both answer
        // "which names belong here", but only one of them also answers "and with
        // which bytes", and only one of them lives somewhere its subject cannot
        // simply edit.
        val roster = expected?.keys ?: read(clientDir)
        if (expected == null && roster.isEmpty()) {
            log.warn("mods enforce: no roster for {}, mods/ left alone and the launch stays unverified", clientDir.fileName)
            return@withContext RosterVerdict(verified = false)
        }
        val sweep = DirectoryLock.withLock(clientDir) {
            sweep(clientDir, roster, expected.orEmpty(), carried)
        }
        if (sweep.blocked.isNotEmpty()) {
            log.warn(
                "mods enforce: {} entr(ies) could not be removed from {}: {}",
                sweep.blocked.size, clientDir.fileName, sweep.blocked,
            )
        }
        // The sweep answers by name. With a baseline there is a second question,
        // whether what kept its name kept its bytes. That is where a jar
        // overwritten in place gets caught, which no name comparison can see.
        val digests = if (expected == null) DigestScan() else digestScan(clientDir, expected)
        if (digests.mismatched.isNotEmpty()) {
            log.warn(
                "mods enforce: {} file(s) in {} do not match the pack's baseline: {}",
                digests.mismatched.size, clientDir.fileName, digests.mismatched,
            )
        }
        val unreadable = (digests.unreadable + sweep.unreadable).sorted()
        if (unreadable.isNotEmpty()) {
            log.warn(
                "mods enforce: {} file(s) in {} could not be read to check them: {}",
                unreadable.size, clientDir.fileName, unreadable,
            )
        }
        RosterVerdict(
            // Anything left behind means the instance was not brought in line, and a
            // file that resists deletion is the likeliest thing to have been left on
            // purpose.
            verified = sweep.blocked.isEmpty() && digests.mismatched.isEmpty() && unreadable.isEmpty(),
            removed = sweep.removed,
            blocked = sweep.blocked,
            mismatched = digests.mismatched,
            unreadable = unreadable,
        )
    }

    /**
     * The question [enforce] asks, answered without touching anything, by the same rule.
     *
     * For a session under way: the game holds its jars open, and pulling one out from under a running
     * loader breaks the install. The finding is reported and the decision is the caller's.
     *
     * Takes no lock. A switch landing mid-scan can only move a jar between its two names, and both are
     * expected, so it cannot make up a finding.
     */
    suspend fun inspect(clientDir: Path, expected: Map<String, String>?, carried: CarriedLibraries?): RosterInspection =
        withContext(Dispatchers.IO) {
            val roster = expected?.keys ?: read(clientDir)
            if (expected == null && roster.isEmpty()) {
                log.warn("mods inspect: no roster for {}, nothing to hold it to", clientDir.fileName)
                return@withContext RosterInspection(checkable = false)
            }
            val walk = foreignEntries(clientDir, roster, expected.orEmpty(), carried, loaderAtWork = true)
            val digests = if (expected == null) DigestScan() else digestScan(clientDir, expected)
            RosterInspection(
                foreign = walk.foreign.map { (_, relText) -> relText }.sorted(),
                mismatched = digests.mismatched,
                unreadable = (digests.unreadable + walk.unreadable).sorted(),
            )
        }

    /**
     * What `mods/` holds that a build does not account for, read the strict way a reattach reads it: the
     * archives [enforce] would remove, the unpacked mod folders it reports and leaves, and whatever sits
     * in the version folder under a name a jar declares. Touches nothing, so a reattach can say what it
     * will take away before it runs, and then take exactly that with [dropStrays].
     *
     * [expected] names each file the build places at the top of `mods/`, with its sha1 where known, and
     * [ownPaths] every path under `mods/` it places at all, versioned folders included, relative to
     * [clientDir].
     *
     * Files that would not open to be judged are answered apart and never as strays: a reattach refuses
     * while any are left rather than delete one it could not read.
     */
    fun strays(clientDir: Path, expected: Map<String, String>, ownPaths: Set<String> = emptySet()): StrayScan {
        val walk = foreignEntries(clientDir, expected.keys, expected, strict = true, ownPaths = ownPaths)
        return StrayScan(
            strays = walk.foreign.map { (_, rel) -> "$MODS_PREFIX$rel" }.sorted(),
            unreadable = walk.unreadable.map { "$MODS_PREFIX$it" }.sorted(),
        )
    }

    /**
     * Removes the [paths] a [strays] measured, folders and links included, and nothing else. Measured once
     * and removed as measured, so what goes is what the reattach listed and captured, whatever the jars it
     * has written since declare. The caller holds [DirectoryLock] for [clientDir].
     */
    fun dropStrays(clientDir: Path, paths: Collection<String>): StrayDrop {
        val root = clientDir.normalize()
        val removed = mutableListOf<String>()
        val blocked = mutableListOf<String>()
        for (rel in paths) {
            val path = root.resolve(rel).normalize()
            if (!path.startsWith(root.resolve("mods")) || !Files.exists(path, LinkOption.NOFOLLOW_LINKS)) continue
            runCatching {
                fileOpRetry("reattach drop $rel") {
                    if (Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) deleteTree(path, clearReadOnly = false) else Files.delete(path)
                }
            }.onSuccess { removed += rel }.onFailure { blocked += rel }
        }
        if (removed.isNotEmpty()) log.info("mods roster: dropped {} stray entr(ies) from mods/: {}", removed.size, removed)
        if (blocked.isNotEmpty()) log.warn("mods roster: {} stray entr(ies) could not be removed from mods/: {}", blocked.size, blocked)
        return StrayDrop(removed.sorted(), blocked.sorted())
    }

    /** What comparing the pack's declared digests against disk could establish. */
    private data class DigestScan(
        val mismatched: List<String> = emptyList(),
        val unreadable: List<String> = emptyList(),
    )

    /**
     * Compares the bytes on disk against the digests the pack declared. A missing
     * file is neither answer: that is an incomplete install, which the sync and
     * repair paths own. This asks only about what is there.
     *
     * "Could not read it" is kept apart from "it does not match". They are not the
     * same claim and the difference is not cosmetic: a read failure is what an
     * antivirus scanning a jar, or a handle the previous session has not dropped
     * yet, looks like from here, and folding it into the mismatch list accuses the
     * player of swapping a mod on the strength of a locked file. The read is
     * retried on the transient shapes first ([fileOpRetry]), so only a lock that
     * outlives the backoff is reported at all.
     */
    private fun digestScan(clientDir: Path, expected: Map<String, String>): DigestScan {
        val modsDir = clientDir.resolve("mods")
        if (!Files.isDirectory(modsDir)) return DigestScan()
        val mismatched = mutableListOf<String>()
        val unreadable = mutableListOf<String>()
        for ((name, sha1) in expected) {
            if (sha1.isBlank()) continue
            val file = modsDir.resolve(name)
            if (!Files.isRegularFile(file)) continue
            val actual = runCatching { fileOpRetry("roster digest $name") { sha1Of(file) } }
                .onFailure { log.warn("mods roster: cannot read {}, it stays unchecked: {}", name, it.toString()) }
                .getOrNull()
            when {
                actual == null -> unreadable += name
                !actual.equals(sha1, ignoreCase = true) -> mismatched += name
            }
        }
        return DigestScan(mismatched.sorted(), unreadable.sorted())
    }

    private fun sha1Of(file: Path): String {
        val digest = MessageDigest.getInstance("SHA-1")
        openForDigest(file).use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * What one sweep of `mods/` managed to remove, what refused to go, and what it
     * left because the file would not open to be identified.
     */
    private data class Sweep(val removed: List<String>, val blocked: List<String>, val unreadable: List<String>)

    /**
     * What [foreignEntries] found: the archives the pack does not account for, and
     * the files it could not read to decide, kept apart for the reason [digestScan]
     * keeps them apart.
     */
    private data class ForeignWalk(val foreign: List<Pair<Path, String>>, val unreadable: List<String>)

    /** What reading a file beside the mods established about it. */
    private enum class Relocation { PACK_MOD, NOT_PACK_MOD, UNREADABLE }

    /**
     * Every loadable archive under `mods/` that [expected] does not name, deepest
     * first, paired with the '/'-joined relative path a person reads in a report,
     * and apart from them the files that would not open to be identified.
     *
     * Pure: it walks and decides, and touches nothing. [sweep] is this
     * plus a delete, [inspect] is this without one. The rule for what counts
     * as foreign has to be the same in both, or a launch would be held to one
     * standard and the session that follows it to another.
     *
     * A top-level file is the build's when the build's name opens it, as the scan
     * that measured it opened it: on a filesystem that ignores case, `jei.jar` is
     * what `JEI.jar` opens, and taking it for a stranger deleted the mod the pack
     * had just placed. A file whose standing cannot be read is answered as
     * unreadable and kept.
     *
     * In the version folder a file under a name a rostered jar declares as a
     * library it carries, see [CarriedLibraries], is the pack's when its bytes are the copy that jar carries,
     * see [unpackedFrom]. The name alone vouched for any bytes put under it.
     * [loaderAtWork] is the reading of a running game, whose loader may be writing
     * such a file at that moment: what it has written so far is the start of the
     * carried copy, and it is not foreign while it is. Before a launch the same
     * start is a write that never finished, and removing it is what makes the
     * loader write the whole copy, since it unpacks only where no file of that
     * name exists yet.
     *
     * [strict] is a reattach's reading, which hands `mods/` to the build whole and
     * runs no game in between, so a declared name keeps nothing in the version
     * folder there: the next start unpacks it again. The version folder itself is
     * never one, only what is in it, and a path the build places itself,
     * [ownPaths], at any depth, is the build's.
     */
    private fun foreignEntries(
        clientDir: Path,
        expected: Set<String>,
        digests: Map<String, String>,
        carried: CarriedLibraries? = null,
        strict: Boolean = false,
        ownPaths: Set<String> = emptySet(),
        loaderAtWork: Boolean = false,
    ): ForeignWalk {
        val modsDir = clientDir.resolve("mods")
        if (!Files.isDirectory(modsDir)) return ForeignWalk(emptyList(), emptyList())
        val found = mutableListOf<Pair<Path, String>>()
        val unreadable = mutableListOf<String>()
        // Computed on first use and only when something nested is actually being
        // judged, because building it opens every rostered jar to read one
        // manifest. An instance with nothing under a subdirectory, which is
        // almost all of them, never pays for it.
        val unpacked by lazy { if (strict || carried == null) emptyMap() else carriers(modsDir, expected, carried) }
        val byCase by lazy { expected.groupBy { it.lowercase(Locale.ROOT) } }
        Files.walk(modsDir).use { stream ->
            stream.sorted(Comparator.reverseOrder()).forEach { p ->
                if (p == modsDir) return@forEach
                // Dot-directories are tooling state, not content: Connector keeps its
                // remapped jars in `.connector`, we keep block maps in
                // `.nexira-blocks`. No loader looks for mods in them, and a sync or a
                // check has no reason to make the next launch rebuild everything.
                val rel = modsDir.relativize(p)
                // Inside a dot-DIRECTORY, not merely dot-named: `.connector/x.jar` is
                // tooling state, while `.cheat.jar` sitting in mods/ is a mod the
                // loader will happily read (its discovery matches `.+\.jar`, leading
                // dot and all). Testing the first segment alone let that one through.
                if (rel.nameCount > 1 && rel.getName(0).toString().startsWith(".")) return@forEach
                if (strict && "$MODS_PREFIX${rel.joinToString("/")}" in ownPaths) return@forEach
                if (Files.isDirectory(p)) {
                    // The folder the loader reads beside `mods/` is not a mod for
                    // holding one, however its first entries look.
                    if (strict && p.parent == modsDir && isVersionDir(p.fileName.toString())) return@forEach
                    // A directory is a mod candidate in its own right: FML adds one it
                    // finds beside the mods as a ContainerType.DIR and reads it as an
                    // unpacked mod. Archives get all the attention and this shape got
                    // none, so a mod dropped in unpacked was the one way past the sweep
                    // that nothing here looked at. Reported, never deleted, for the
                    // same reason the rest of the directories are not.
                    if (!p.fileName.toString().startsWith(".") && loaderReads(p, modsDir) && looksLikeMod(p)) {
                        found += p to rel.joinToString("/")
                    }
                    return@forEach
                }
                if (!Files.isRegularFile(p)) return@forEach
                // Only what a loader would execute. A config, or a leftover .tmp
                // beside the mods, is not a way to run code.
                if (!ModArchives.isLoadable(p.fileName.toString())) return@forEach
                // Where the loader actually looks. FML reads `mods/` and, if it
                // exists, `mods/<mcversion>/`, and neither read recurses: Loader
                // calls findModDirMods on exactly those two. An archive anywhere
                // else under `mods/` is a mod's own storage, opened by that mod if
                // at all, and guarding it means meeting a new mechanism every time
                // one of them writes something. IndustrialCraft 2 unpacks a library
                // into `mods/ic2/`, Carpenter's Blocks caches generated textures in
                // `mods/carpentersblocks/`, and neither is a way to run code that
                // the pack did not ship.
                val keep = when {
                    p.parent == modsDir -> p.fileName.toString() in expected || when (
                        opensAs(p, modsDir, byCase[p.fileName.toString().lowercase(Locale.ROOT)].orEmpty())
                    ) {
                        Opens.YES -> true
                        Opens.NO -> false
                        Opens.UNREADABLE -> {
                            unreadable += rel.joinToString("/")
                            true
                        }
                    }
                    p.parent.parent == modsDir && isVersionDir(p.parent.fileName.toString()) -> {
                        // The version directory is read by the loader, so the same
                        // standard as the top level applies, answered by the pack's
                        // own contents. Either it is the copy a jar the roster vouches
                        // for carries under a name it declares, which is how a loader lays
                        // out what its mods carry, and that jar's own bytes are held to
                        // the pack's digests. Or the file IS one of the pack's mods,
                        // moved down here by something that runs at startup:
                        // CodeChickenCore's dependency loader relocates what it
                        // finds, leaving nothing at the top level. Both are matched
                        // on bytes, so the loader's work is recognised and a
                        // substitution under a familiar name is not. A file that
                        // will not open is neither: it stays, and the instance
                        // stays unchecked, the way an unreadable top-level jar does.
                        val name = p.fileName.toString()
                        val copied = (if (carried == null) emptyList() else unpacked[name].orEmpty().map { unpackedFrom(it, carried, p, rel, name, loaderAtWork) })
                            .let { found -> found.firstOrNull { it == Relocation.PACK_MOD } ?: found.firstOrNull { it == Relocation.UNREADABLE } }
                        when (copied ?: relocation(p, rel, name, digests)) {
                            Relocation.PACK_MOD -> true
                            Relocation.NOT_PACK_MOD -> false
                            Relocation.UNREADABLE -> {
                                unreadable += rel.joinToString("/")
                                true
                            }
                        }
                    }
                    else -> true
                }
                if (keep) return@forEach
                // Joined over the path's own segments rather than toString(): the
                // report is read by a person and matched against manifest paths, both
                // of which use '/' whatever the host separator is.
                found += p to rel.joinToString("/")
            }
        }
        return ForeignWalk(found, unreadable)
    }

    /** Whether a name the build gives opens a file in `mods/`. */
    private enum class Opens { YES, NO, UNREADABLE }

    /**
     * Whether one of the [names] opens [file] on this filesystem, the way the scan
     * that measured the instance opened it: the directory entry the name lands on is
     * this one. Compared without following links, by the entry itself, so a link the
     * build's name lands on is that entry and no link borrows the standing of what it
     * points at. A name with nothing under it is a plain no. Anything that will not
     * answer is [Opens.UNREADABLE], never a no: a no is a delete.
     */
    private fun opensAs(file: Path, modsDir: Path, names: List<String>): Opens {
        if (names.isEmpty()) return Opens.NO
        for (name in names) {
            val named = modsDir.resolve(name)
            if (!Files.exists(named, LinkOption.NOFOLLOW_LINKS)) continue
            val same = try {
                sameEntry(file, named)
            } catch (e: IOException) {
                log.warn("mods roster: cannot tell whether {} is {}, it stays: {}", file.fileName, name, e.toString())
                return Opens.UNREADABLE
            }
            if (same) return Opens.YES
        }
        return Opens.NO
    }

    /** Whether [a] and [b] name one directory entry, links taken as themselves. */
    private fun sameEntry(a: Path, b: Path): Boolean {
        val keyA = Files.readAttributes(a, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS).fileKey()
        val keyB = Files.readAttributes(b, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS).fileKey()
        if (keyA != null && keyB != null) return keyA == keyB
        return a.toRealPath(LinkOption.NOFOLLOW_LINKS) == b.toRealPath(LinkOption.NOFOLLOW_LINKS)
    }

    /**
     * The file names the rostered jars in `mods/` declare they carry inside
     * themselves, as [carried] has it, which the loader unpacks a level down once the game is running, each
     * with the jars that declare it.
     *
     * Only jars the roster names are asked. A jar that is itself foreign has no
     * say in what else may stay, or planting one jar would launder every name it
     * cared to list. An optional the player turned off is not asked either: it
     * sits there as `.disabled`, no loader opens it, so nothing of it is unpacked
     * and anything left under its name is a leftover to sweep.
     *
     * Nothing about which names these are is written down here. They are read from
     * whatever jar is on disk under the rostered name, so a pack that moves to a
     * different build of the carrier gets that build's names, and the previous
     * build's unpacked files stop being declared and are swept on the next pass.
     */
    private fun carriers(modsDir: Path, expected: Set<String>, carried: CarriedLibraries): Map<String, List<Path>> {
        val carriers = mutableMapOf<String, MutableList<Path>>()
        Files.newDirectoryStream(modsDir).use { entries ->
            for (entry in entries) {
                if (!Files.isRegularFile(entry)) continue
                val name = entry.fileName.toString()
                if (name !in expected || !ModArchives.isLoadable(name)) continue
                ModArchives.carriedNames(entry, carried).forEach { carriers.getOrPut(it) { mutableListOf() }.add(entry) }
            }
        }
        return carriers
    }

    /**
     * Whether [file], unpacked under [name] beside the mods, is the copy [carrier] carries: the bytes are
     * compared with the jar's own entry. With [loaderAtWork] a file that is the start of that copy counts as
     * the copy, since the loader may be writing it out right now. A file or a carrier that will not open is
     * answered as unreadable, never as foreign, for the reason [relocation] gives.
     */
    private fun unpackedFrom(carrier: Path, carried: CarriedLibraries, file: Path, rel: Path, name: String, loaderAtWork: Boolean): Relocation {
        val match = runCatching {
            fileOpRetry("roster unpacked $name") {
                ModArchives.readCarried(carrier, name, carried) { packed -> openForDigest(file).use { written -> compareCopy(written, packed) } }
            }
        }.onFailure {
            log.warn("mods roster: {} would not open to be compared with {}, kept and left unchecked: {}", rel.joinToString("/"), carrier.fileName, it.toString())
        }.getOrElse { return Relocation.UNREADABLE }
        return when {
            CopyMatch.SAME in match || (loaderAtWork && CopyMatch.START in match) -> Relocation.PACK_MOD
            else -> Relocation.NOT_PACK_MOD
        }
    }

    /** How a file on disk stands to the copy a jar carries. */
    private enum class CopyMatch { SAME, START, DIFFERENT }

    /** Compares [written] with [packed] byte for byte: the same, the start of it and shorter, or different. */
    private fun compareCopy(written: InputStream, packed: InputStream): CopyMatch {
        val a = ByteArray(1 shl 16)
        val b = ByteArray(1 shl 16)
        while (true) {
            val n = written.fill(a, a.size)
            if (packed.fill(b, n) != n || !a.copyOf(n).contentEquals(b.copyOf(n))) return CopyMatch.DIFFERENT
            if (n < a.size) return if (packed.read() == -1) CopyMatch.SAME else CopyMatch.START
        }
    }

    /** Reads up to [count] bytes into the start of [into], fewer only at the end of the stream. `readNBytes` is Android 33. */
    private fun InputStream.fill(into: ByteArray, count: Int): Int {
        var got = 0
        while (got < count) {
            val read = read(into, got, count - got)
            if (read < 0) break
            got += read
        }
        return got
    }

    /** Whether the loader reads this directory's contents as mod candidates. */
    private fun loaderReads(dir: Path, modsDir: Path): Boolean {
        val parent = dir.parent ?: return false
        return parent == modsDir ||
            (parent.parent == modsDir && isVersionDir(parent.fileName.toString()))
    }

    /**
     * Whether a directory holds a mod rather than a mod's belongings.
     *
     * Metadata first, since that is what a mod is identified by, and then classes,
     * since Forge will take an `@Mod` annotation without any metadata file at all.
     * The walk is bounded: this runs on directories a mod fills with its own data,
     * and reading all of one to answer a question the first few entries settle
     * would be paid on every launch.
     */
    private fun looksLikeMod(dir: Path): Boolean {
        if (MOD_METADATA.any { Files.isRegularFile(dir.resolve(it)) }) return true
        return runCatching {
            Files.walk(dir).use { stream ->
                stream.limit(MOD_SCAN_LIMIT).anyMatch { it.fileName?.toString()?.endsWith(".class") == true }
            }
        }.getOrDefault(false)
    }

    /**
     * Whether a directory under `mods/` is the one the loader also reads.
     *
     * Named after the Minecraft version and nothing else, so it is recognised by
     * shape rather than by being told: the callers that hold the manifest and the
     * callers that hold only a roster have to answer this the same way, and a mod
     * does not name its own storage directory `1.7.10`.
     */
    private fun isVersionDir(name: String): Boolean =
        name.isNotEmpty() && name.all { it.isDigit() || it == '.' } && name.any { it.isDigit() }

    /**
     * Whether the file beside the mods is one of the pack's own, put there by
     * something that moved it rather than by someone adding it.
     *
     * Held to the bytes the pack declared, not to the name alone: the name is what
     * a substitution would copy, and the digest is what it cannot. Not one of the
     * pack's when the pack shipped no digest for that name, which is the case for
     * an instance old enough to predate the baseline, so those keep the older and
     * stricter reading.
     *
     * A file that will not open is answered as such and not as a stranger. Whatever
     * holds it (an antivirus scanning it, a handle the last session has not dropped)
     * says nothing about its bytes, and the loader that moved the pack's own jar here
     * is exactly when something else is likely to be reading it.
     */
    private fun relocation(file: Path, rel: Path, name: String, digests: Map<String, String>): Relocation {
        val want = digests[name]?.takeIf { it.isNotBlank() } ?: return Relocation.NOT_PACK_MOD
        val actual = runCatching { fileOpRetry("roster relocated $name") { sha1Of(file) } }
            .onFailure {
                log.warn(
                    "mods roster: {} in the version directory would not open to be hashed, kept and left unchecked: {}",
                    rel.joinToString("/"), it.toString(),
                )
            }
            .getOrNull()
            ?: return Relocation.UNREADABLE
        return if (actual.equals(want, ignoreCase = true)) Relocation.PACK_MOD else Relocation.NOT_PACK_MOD
    }

    /**
     * Removes the archives [foreignEntries] finds, deepest first, and answers with what went, what would not
     * go and what could not be judged. The caller holds [DirectoryLock] for [clientDir].
     */
    private fun sweep(
        clientDir: Path,
        expected: Set<String>,
        digests: Map<String, String>,
        carried: CarriedLibraries?,
    ): Sweep {
        val removed = mutableListOf<String>()
        val blocked = mutableListOf<String>()
        val walk = foreignEntries(clientDir, expected, digests, carried)
        for ((path, relText) in walk.foreign) {
            // An unpacked mod is reported and left where it is. Deleting a tree the
            // launcher did not create is a different kind of act from dropping a
            // stray jar, and the instance is held unverified either way, which is
            // what actually keeps it from being played.
            if (Files.isDirectory(path)) {
                blocked += relText
                continue
            }
            runCatching { fileOpRetry("drop foreign $path") { Files.delete(path) } }
                .onSuccess { removed += relText }
                // Only regular files reach this point, so a refusal is always an
                // obstruction: something is holding the file or denying the delete.
                .onFailure { blocked += relText }
        }
        if (removed.isNotEmpty()) log.info("mods roster: dropped {} foreign entr(ies) from mods/: {}", removed.size, removed)
        return Sweep(removed, blocked, walk.unreadable)
    }

    /** The roster [write] recorded, blank lines dropped. Empty where there is none or it would not open. */
    private fun read(clientDir: Path): Set<String> =
        clientDir.resolve(InstanceState.ROSTER).toFile()
            .takeIf { it.isFile }
            ?.runCatching { readLines().map(String::trim).filter { line -> line.isNotEmpty() }.toSet() }
            ?.onFailure { log.warn("mods enforce: unreadable roster, treating as absent", it) }
            ?.getOrNull()
            .orEmpty()

    private companion object {
        const val MODS_PREFIX = "mods/"

        /** What a mod is identified by when it sits unpacked in a directory. */
        val MOD_METADATA = listOf("mcmod.info", "META-INF/mods.toml", "fabric.mod.json")

        /** How far into such a directory to look for a class before giving up. */
        const val MOD_SCAN_LIMIT = 400L
    }
}
