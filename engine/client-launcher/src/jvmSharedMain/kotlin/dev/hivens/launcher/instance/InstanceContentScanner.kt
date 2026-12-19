package dev.hivens.launcher.instance

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.slf4j.LoggerFactory
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream
import java.util.stream.Collectors
import dev.hivens.core.io.IconProcessor
import dev.hivens.files.SharedZip
import dev.hivens.files.openSharedZip
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import dev.hivens.launcher.content.ContentKind
import dev.hivens.launcher.content.folderName

/** Suffix an item carries on disk while it is turned off. */
const val DISABLED_SUFFIX = ".disabled"

/**
 * One installed content item, read from the instance's own folders -- NOT from a
 * pack manifest. [fileName] is the on-disk name with any `.disabled` suffix
 * stripped, so a toggle is just a rename. [iconBytes] is the icon extracted from
 * the archive (fabric `icon`, forge `logoFile`, resource-pack `pack.png`) or null.
 * [homepageUrl] / [license] / [authors] / [dependencies] come from the archive's
 * own metadata (fabric.mod.json / quilt.mod.json / forge mods.toml) -- the offline,
 * origin-agnostic source the details view reads first, before any Modrinth lookup.
 */
class InstalledContent(
    val kind: ContentKind,
    val fileName: String,
    val displayName: String,
    val version: String?,
    val description: String?,
    val enabled: Boolean,
    val iconBytes: ByteArray?,
    val sizeBytes: Long,
    val homepageUrl: String? = null,
    val license: String? = null,
    val authors: List<String> = emptyList(),
    val dependencies: List<String> = emptyList(),
    /**
     * Every loader whose manifest this archive carries.
     *
     * A list, because a great many mods ship ONE jar that declares both a
     * `fabric.mod.json` and a `neoforge.mods.toml`, and naming only the one that
     * happened to be read first called a Fabric mod sitting in a Fabric pack a
     * NeoForge mod. What the archive declares is what this reports; whether a
     * loader can actually run it is the loader's verdict, not ours.
     */
    val loaders: List<String> = emptyList(),
    /**
     * The game versions the archive names, as it names them.
     *
     * Also a list: Fabric declares `depends.minecraft` as a set of alternatives
     * ("1.21" OR "1.21.1"), and taking the first turned a mod built for the pack's
     * own version into one built for the version before it. Forge and NeoForge
     * declare a single range instead, which is one entry.
     */
    val gameVersions: List<String> = emptyList(),
    /**
     * The mod ids this archive puts in the game, with their versions: its own, the
     * ones it declares it provides, and those of the jars nested inside it. What a
     * requirement elsewhere is checked against, see [dependencyIssues].
     */
    val provides: List<ProvidedMod> = emptyList(),
    /** What this archive cannot run without, with the versions it accepts. */
    val requires: List<ModRequirement> = emptyList(),
) {
    // Identity for Compose list diffing excludes the icon bytes (a fresh array
    // each scan would otherwise read as a change); the file name + state is what
    // a row actually renders on -- plus what the project page renders, which is
    // why the loaders and the game versions are in here too.
    override fun equals(other: Any?): Boolean =
        other is InstalledContent &&
            kind == other.kind && fileName == other.fileName &&
            enabled == other.enabled && version == other.version &&
            loaders == other.loaders && gameVersions == other.gameVersions
    override fun hashCode(): Int =
        (((((kind.hashCode() * 31 + fileName.hashCode()) * 31) + enabled.hashCode()) * 31 +
            (version?.hashCode() ?: 0)) * 31 + loaders.hashCode()) * 31 + gameVersions.hashCode()
}

/**
 * A scan that also says what it could not read: archives in the content folders
 * whose metadata did not parse, which [InstanceContentScanner.scan] logs and drops.
 * The game still loads such a file, so a question about the whole folder, such as
 * whether a project is already installed, is unanswerable while one is there.
 */
class ScanReport(val items: List<InstalledContent>, val unreadable: List<Path>)

/**
 * The archives already said to be unreadable this run.
 *
 * A pack's folder is scanned several times for one opening of its page, by more than
 * one scanner, and each scan said the same broken archive again. An archive is known
 * by its path, size and modification time, so one replaced on disk is a new archive
 * and is said again.
 */
private object UnreadableArchives {
    private val seen: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Whether [file] is said to be unreadable for the first time this run. */
    fun firstSighting(file: Path): Boolean {
        val stamp = runCatching { "${Files.size(file)}:${Files.getLastModifiedTime(file).toMillis()}" }.getOrDefault("")
        return seen.add("${file.toAbsolutePath().normalize()}|$stamp")
    }
}

/** Where this item actually sits under [instanceDir], disabled suffix and all. */
fun InstalledContent.pathIn(instanceDir: Path): Path =
    instanceDir.resolve(kind.folderName())
        .resolve(if (enabled) fileName else fileName + DISABLED_SUFFIX)

/**
 * Reads what is ACTUALLY installed under an instance, origin-agnostic: the
 * `mods/`, `resourcepacks/` and `shaderpacks/` folders, parsing each archive's
 * own metadata for a display name / version / icon. Mirror packs, Modrinth packs
 * and from-scratch instances all read the same way -- the Content tab no longer
 * depends on a server manifest. One corrupt archive is logged and skipped.
 */
class InstanceContentScanner(
    private val cache: ContentScanCache? = null,
    /**
     * Bounds extracted icons (a declared logo can be a multi-MB PNG rendered at
     * list-row size). Null in headless assemblies; the cache then falls back on
     * its own entry-size floor and oversized icons simply are not cached.
     */
    private val icons: IconProcessor? = null,
) {

    private val log = LoggerFactory.getLogger(InstanceContentScanner::class.java)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun scan(instanceDir: Path): List<InstalledContent> = scanReport(instanceDir).items

    /** [scan], with the archives it skipped named rather than only logged. */
    suspend fun scanReport(instanceDir: Path): ScanReport = withContext(Dispatchers.IO) {
        val unreadable = mutableListOf<Path>()
        val items = buildList {
            addAll(scanArchives(instanceDir.resolve("mods"), ContentKind.Mod, unreadable))
            addAll(scanArchives(instanceDir.resolve("resourcepacks"), ContentKind.ResourcePack, unreadable))
            addAll(scanArchives(instanceDir.resolve("shaderpacks"), ContentKind.ShaderPack, unreadable))
        }.sortedBy { it.displayName.lowercase() }
        // Drop cache entries for files that disappeared since the last scan (a removed
        // mod). Edits overwrite in place (same key), so only deletions leave orphans.
        cache?.let { c ->
            val current = items.mapTo(HashSet()) {
                instanceDir.resolve(it.kind.folderName()).resolve(it.fileName).normalize().toString()
            }
            c.retain(instanceDir.normalize().toString() + File.separator, current)
        }
        ScanReport(items, unreadable)
    }

    /**
     * The mods folder alone, for a question about mods: the dependency check before
     * a launch has no use for resource and shader packs. Checks for cancellation
     * between archives, so a stopped launch does not finish reading the folder.
     */
    suspend fun scanMods(instanceDir: Path): List<InstalledContent> = withContext(Dispatchers.IO) {
        scanArchives(instanceDir.resolve(ContentKind.Mod.folderName()), ContentKind.Mod, unreadable = null) { ensureActive() }
    }

    private fun scanArchives(
        dir: Path,
        kind: ContentKind,
        unreadable: MutableList<Path>?,
        beforeEach: () -> Unit = {},
    ): List<InstalledContent> {
        if (!dir.isDirectory()) return emptyList()
        val files = Files.list(dir).use { stream ->
            stream.filter { it.isRegularFile() && isArchive(it.name) }.collect(Collectors.toList())
        }
        // An item on disk under both of its names is one item: the loadable one,
        // which is what the game reads. Listed twice, the two rows carried one
        // identity, which Compose rejects as a duplicate key and the icon cache
        // fought over as one slot with two sizes.
        val loadable = files.mapTo(HashSet()) { it.name }
        return files
            .filterNot { it.name.endsWith(DISABLED_SUFFIX) && it.name.removeSuffix(DISABLED_SUFFIX) in loadable }
            .mapNotNull {
                beforeEach()
                runCatching { read(it, kind) }.getOrElse { e ->
                    if (UnreadableArchives.firstSighting(it)) {
                        log.warn("Skipping unreadable content at {}: {}", it, e.message)
                    } else {
                        log.debug("Skipping unreadable content at {} again: {}", it, e.message)
                    }
                    unreadable?.add(it)
                    null
                }
            }
    }

    private fun isArchive(name: String): Boolean {
        val base = name.removeSuffix(DISABLED_SUFFIX)
        return base.endsWith(".jar") || base.endsWith(".zip")
    }

    /**
     * One archive's own metadata, without walking the folder it sits in.
     *
     * The project page needs exactly this for the single file it was opened on,
     * and scanning an instance carrying two hundred mods to find one of them is
     * work nobody asked for. Same parser, same answer, one file.
     */
    fun read(file: Path, kind: ContentKind): InstalledContent {
        val rawName = file.name
        val enabled = !rawName.endsWith(DISABLED_SUFFIX)
        val fileName = rawName.removeSuffix(DISABLED_SUFFIX)
        val size = Files.size(file)
        val mtime = Files.getLastModifiedTime(file).toMillis()
        // Key on the canonical (enabled) path so an optional-toggle rename keeps the
        // entry; validate by size+mtime so a real content change re-parses.
        val cacheKey = file.parent.resolve(fileName).normalize().toString()

        val meta: Meta? = when (val hit = cache?.lookup(cacheKey, size, mtime)) {
            null -> when (kind) {
                ContentKind.Mod -> readModMeta(file)
                ContentKind.ResourcePack -> readPackMeta(file)
                ContentKind.ShaderPack -> null
            }?.normalizeIcon().also { cache?.put(cacheKey, size, mtime, it?.toCached()) }
            else -> hit.meta?.toMeta()
        }
        // A resource pack or a shader keeps its version in its file name alone: its own metadata has no field for one.
        val named = if (kind == ContentKind.Mod) null else packNameAndVersion(fileName)
        return InstalledContent(
            kind        = kind,
            fileName    = fileName,
            displayName = meta?.name?.takeIf { it.isNotBlank() } ?: named?.first ?: prettyName(fileName),
            version     = meta?.version?.takeIf { it.isNotBlank() } ?: named?.second,
            description = meta?.description?.takeIf { it.isNotBlank() },
            enabled     = enabled,
            iconBytes   = meta?.icon,
            sizeBytes   = size,
            homepageUrl = meta?.homepageUrl?.takeIf { it.isNotBlank() },
            license     = meta?.license?.takeIf { it.isNotBlank() },
            authors     = meta?.authors.orEmpty(),
            dependencies = meta?.dependencies.orEmpty(),
            loaders = meta?.loaders.orEmpty(),
            gameVersions = meta?.gameVersions.orEmpty(),
            provides = meta?.provides.orEmpty(),
            requires = meta?.requires.orEmpty(),
        )
    }

    /**
     * TOML first when present: forge-only jars routinely ship a dummy
     * fabric.mod.json stub ("not a fabric mod") to scold a wrong-loader launch,
     * and reading it first put the stub's garbage on the row. A genuine
     * dual-loader jar describes the same mod in both files, so preferring the
     * TOML loses nothing there.
     */
    private fun readModMeta(file: Path): Meta? = openSharedZip(file).use { zip ->
        val neoforge = zip.readEntry("META-INF/neoforge.mods.toml")
        val forge = if (neoforge == null) zip.readEntry("META-INF/mods.toml") else null
        val fabric = zip.readEntry("fabric.mod.json")
        val quilt = zip.readEntry("quilt.mod.json")
        // Every manifest the archive carries, not just the one that answered. A
        // multiloader build declares two and runs under both; reading only the
        // first put a NeoForge label on Fabric mods sitting in Fabric packs.
        val loaders = buildList {
            if (neoforge != null) add("neoforge")
            if (forge != null) add("forge")
            if (fabric != null) add("fabric")
            if (quilt != null) add("quilt")
        }
        val nested = nestedProvides(zip)
        val meta = when {
            neoforge != null -> parseForgeToml(zip, neoforge)
            forge != null -> parseForgeToml(zip, forge)
            fabric != null -> parseFabric(zip, fabric)
            quilt != null -> parseQuilt(zip, quilt)
            // No manifest of its own but mods inside it: Kotlin for Forge ships its
            // mod only as a nested jar, and it is installed all the same.
            else -> return@use if (nested.isEmpty()) null else Meta(null, null, null, null, provides = nested)
        }
        // The display fields come from whichever manifest was parsed. What the jar
        // provides and requires comes from every manifest it carries: a jar built
        // for several loaders can name itself and its needs differently in each,
        // and the pack's loader decides which requirements count, see
        // dependencyIssues. Nested jars add what they provide: a library bundled
        // inside a mod is installed as far as anything requiring it knows.
        val identities = listOfNotNull(
            neoforge?.let { forgeIdentity(uncomment(it), "neoforge") { manifestImplementationVersion(zip) } },
            forge?.let { forgeIdentity(uncomment(it), "forge") { manifestImplementationVersion(zip) } },
            fabric?.let { runCatching { fabricIdentity(json.parseToJsonElement(it.decodeToString()).jsonObject) }.getOrNull() },
            quilt?.let { q ->
                runCatching { json.parseToJsonElement(q.decodeToString()).jsonObject["quilt_loader"]?.jsonObject?.let(::quiltIdentity) }.getOrNull()
            },
        )
        meta.withLoaders(loaders)
            .withIdentity(identities.flatMap { it.first } + nested, identities.flatMap { it.second }.distinct())
    }

    /**
     * The mod ids [file] declares for itself, from its own manifests, and not those
     * of the jars nested in it. Empty for an archive with no manifest it can read.
     *
     * What tells a mod apart from another copy of it published elsewhere. The nested
     * ids are left out on purpose: a mod that bundles a library is not that library,
     * and reading it as one would turn down an install over a file it merely carries.
     */
    fun ownModIds(file: Path): Set<String> = runCatching {
        openSharedZip(file).use { zip ->
            val neoforge = zip.readEntry("META-INF/neoforge.mods.toml")
            val forge = if (neoforge == null) zip.readEntry("META-INF/mods.toml") else null
            listOfNotNull(
                neoforge?.let { forgeIdentity(uncomment(it), "neoforge") { null }.first },
                forge?.let { forgeIdentity(uncomment(it), "forge") { null }.first },
                zip.readEntry("fabric.mod.json")?.let { runCatching { fabricIdentity(json.parseToJsonElement(it.decodeToString()).jsonObject).first }.getOrNull() },
                zip.readEntry("quilt.mod.json")?.let { q ->
                    runCatching { json.parseToJsonElement(q.decodeToString()).jsonObject["quilt_loader"]?.jsonObject?.let(::quiltIdentity)?.first }.getOrNull()
                },
            ).flatten().mapTo(HashSet()) { it.id.lowercase() }
        }
    }.getOrDefault(emptySet())

    /**
     * The ids the jars nested one level inside [zip] provide: Fabric's
     * `META-INF/jars/` and Forge's `META-INF/jarjar/`. A nested jar that cannot be
     * read provides nothing rather than failing the archive around it.
     */
    private fun nestedProvides(zip: SharedZip): List<ProvidedMod> =
        zip.entryNames()
            .filter { (it.startsWith("META-INF/jars/") || it.startsWith("META-INF/jarjar/")) && it.endsWith(".jar") }
            .toList()
            .flatMap { name ->
                try {
                    val bytes = zip.readEntry(name) ?: return@flatMap emptyList()
                    val inner = readEntries(bytes, NESTED_MANIFESTS)
                    val jarVersion = { inner["META-INF/MANIFEST.MF"]?.let(::implementationVersion) }
                    when {
                        inner["META-INF/neoforge.mods.toml"] != null ->
                            forgeIdentity(uncomment(inner.getValue("META-INF/neoforge.mods.toml")), "neoforge", jarVersion).first
                        inner["META-INF/mods.toml"] != null ->
                            forgeIdentity(uncomment(inner.getValue("META-INF/mods.toml")), "forge", jarVersion).first
                        inner["fabric.mod.json"] != null ->
                            fabricIdentity(json.parseToJsonElement(inner.getValue("fabric.mod.json").decodeToString()).jsonObject).first
                        inner["quilt.mod.json"] != null ->
                            json.parseToJsonElement(inner.getValue("quilt.mod.json").decodeToString()).jsonObject["quilt_loader"]
                                ?.jsonObject?.let { quiltIdentity(it).first }.orEmpty()
                        else -> emptyList()
                    }
                } catch (e: Exception) {
                    log.debug("nested jar {} unreadable: {}", name, e.message)
                    emptyList()
                }
            }

    private fun parseFabric(zip: SharedZip, bytes: ByteArray): Meta {
        val root = json.parseToJsonElement(bytes.decodeToString()).jsonObject
        val name = root["name"]?.jsonPrimitive?.contentOrNull
        val version = root["version"]?.jsonPrimitive?.contentOrNull
        val description = root["description"]?.jsonPrimitive?.contentOrNull
        // `icon` is either a path string or a {size: path} object -- take the largest.
        val iconPath = root["icon"]?.let { el ->
            runCatching { el.jsonPrimitive.contentOrNull }.getOrNull()
                ?: runCatching { el.jsonObject.entries.maxByOrNull { it.key.toIntOrNull() ?: 0 }?.value?.jsonPrimitive?.contentOrNull }.getOrNull()
        }
        val contact = root["contact"]?.let { runCatching { it.jsonObject }.getOrNull() }
        val homepage = firstString(contact?.get("homepage")) ?: firstString(contact?.get("sources"))
        // `authors` entries are bare strings or `{ name, contact }` objects.
        val authors = stringList(root["authors"]) { el ->
            runCatching { el.jsonPrimitive.contentOrNull }.getOrNull()
                ?: runCatching { el.jsonObject["name"]?.jsonPrimitive?.contentOrNull }.getOrNull()
        }
        val dependsObject = root["depends"]?.let { runCatching { it.jsonObject }.getOrNull() }
        val depends = dependsObject?.keys?.toList().orEmpty().filterNot { it in PLATFORM_DEPS }
        return Meta(
            name, version, description, iconPath?.let { readEntryBytes(zip, it) },
            homepageUrl = homepage, license = firstString(root["license"]), authors = authors, dependencies = depends,
            gameVersions = allStrings(dependsObject?.get("minecraft")),
        )
    }

    /**
     * A fabric.mod.json's id, its `provides` and its `depends`. A dependency's
     * value is one predicate or an array of alternatives. A mod marked for the
     * server environment is never loaded by a client, so it requires nothing here.
     */
    private fun fabricIdentity(root: JsonObject): Pair<List<ProvidedMod>, List<ModRequirement>> {
        val version = root["version"]?.jsonPrimitive?.contentOrNull
        val ids = listOfNotNull(root["id"]?.jsonPrimitive?.contentOrNull) + allStrings(root["provides"])
        val serverOnly = root["environment"]?.jsonPrimitive?.contentOrNull == "server"
        val depends = root["depends"]?.let { runCatching { it.jsonObject }.getOrNull() }
        val requires = if (serverOnly) emptyList() else {
            depends?.map { (id, value) -> ModRequirement(id, allStrings(value), RangeScheme.Fabric, "fabric") }.orEmpty()
        }
        return ids.map { ProvidedMod(it, version) } to requires
    }

    private fun parseQuilt(zip: SharedZip, bytes: ByteArray): Meta {
        val loader = json.parseToJsonElement(bytes.decodeToString())
            .jsonObject["quilt_loader"]?.jsonObject
        val meta = loader?.get("metadata")?.jsonObject
        val name = meta?.get("name")?.jsonPrimitive?.contentOrNull
        val version = meta?.get("version")?.jsonPrimitive?.contentOrNull
        val description = meta?.get("description")?.jsonPrimitive?.contentOrNull
        val iconPath = meta?.get("icon")?.jsonPrimitive?.contentOrNull
        val contact = meta?.get("contact")?.let { runCatching { it.jsonObject }.getOrNull() }
        val homepage = firstString(contact?.get("homepage")) ?: firstString(contact?.get("sources"))
        // `contributors` is a { name: role } object.
        val authors = meta?.get("contributors")?.let { runCatching { it.jsonObject.keys.toList() }.getOrNull() }.orEmpty()
        // `quilt_loader.depends` is an array of `{ id }` objects (or bare id strings).
        val dependsArray = loader?.get("depends")?.let { runCatching { it.jsonArray }.getOrNull() }.orEmpty()
        val depends = dependsArray
            .mapNotNull { el ->
                runCatching { el.jsonObject["id"]?.jsonPrimitive?.contentOrNull }.getOrNull()
                    ?: runCatching { el.jsonPrimitive.contentOrNull }.getOrNull()
            }
            .filterNot { it in PLATFORM_DEPS }
        // The minecraft entry, whose range is the fact the dependency list drops.
        val minecraft = dependsArray.firstNotNullOfOrNull { el ->
            runCatching {
                val obj = el.jsonObject
                if (obj["id"]?.jsonPrimitive?.contentOrNull == "minecraft") {
                    allStrings(obj["versions"]).ifEmpty { allStrings(obj["version"]) }.ifEmpty { null }
                } else {
                    null
                }
            }.getOrNull()
        }.orEmpty()
        return Meta(
            name, version, description, iconPath?.let { readEntryBytes(zip, it) },
            homepageUrl = homepage, license = firstString(meta?.get("license")), authors = authors, dependencies = depends,
            gameVersions = minecraft,
        )
    }

    /**
     * A quilt.mod.json's id, its `provides` (strings or `{ id, version }`) and its
     * hard `depends`. A versions object (`{ any: [...] }`) is not read, so such a
     * dependency is checked for presence only.
     */
    private fun quiltIdentity(loader: JsonObject): Pair<List<ProvidedMod>, List<ModRequirement>> {
        val version = loader["metadata"]?.let { runCatching { it.jsonObject["version"]?.jsonPrimitive?.contentOrNull }.getOrNull() }
            ?: loader["version"]?.jsonPrimitive?.contentOrNull
        val own = listOfNotNull(loader["id"]?.jsonPrimitive?.contentOrNull).map { ProvidedMod(it, version) }
        val provided = loader["provides"]?.let { runCatching { it.jsonArray }.getOrNull() }.orEmpty().mapNotNull { el ->
            runCatching { el.jsonPrimitive.contentOrNull }.getOrNull()?.let { ProvidedMod(it, version) }
                ?: runCatching {
                    val o = el.jsonObject
                    o["id"]?.jsonPrimitive?.contentOrNull?.let { ProvidedMod(it, o["version"]?.jsonPrimitive?.contentOrNull ?: version) }
                }.getOrNull()
        }
        val requires = loader["depends"]?.let { runCatching { it.jsonArray }.getOrNull() }.orEmpty().mapNotNull { el ->
            runCatching { el.jsonPrimitive.contentOrNull }.getOrNull()?.let { ModRequirement(it, emptyList(), RangeScheme.Fabric, "quilt") }
                ?: runCatching {
                    val o = el.jsonObject
                    val optional = o["optional"]?.jsonPrimitive?.contentOrNull == "true"
                    // Conditional on something else not being installed: left out
                    // rather than judged without the condition.
                    val conditional = o["unless"] != null
                    val id = o["id"]?.jsonPrimitive?.contentOrNull
                    if (optional || conditional || id == null) null
                    else ModRequirement(id, allStrings(o["versions"]), RangeScheme.Fabric, "quilt")
                }.getOrNull()
        }
        return (own + provided) to requires
    }

    /**
     * TOML has no bundled parser; a `key = "value"` line scan covers the fields we
     * show. Values match by their OWN quote style, so an apostrophe inside a
     * double-quoted name ("Brewin' And Chewin'") no longer truncates the capture.
     * A `${file.jarVersion}` version placeholder resolves the way the loader
     * resolves it: from the manifest's Implementation-Version. The ids and the
     * `[[dependencies.<modid>]]` blocks are read by [forgeIdentity], which follows
     * the tables.
     */
    private fun parseForgeToml(zip: SharedZip, bytes: ByteArray): Meta {
        // Comment lines dropped before anything is matched. A mod that commented
        // its whole dependency block out was still reporting the range inside it,
        // which is a claim its manifest deliberately does not make.
        val text = uncomment(bytes)
        val name = TOML_DISPLAY_NAME.tomlValue(text)
        val version = TOML_VERSION.tomlValue(text)
            ?.let { raw -> if (raw.startsWith($$"${")) manifestImplementationVersion(zip) else raw }
            ?.takeIf { it.isNotBlank() }
        val logo = TOML_LOGO.tomlValue(text)
        val homepage = TOML_DISPLAY_URL.tomlValue(text)?.takeIf { it.isNotBlank() }
        val license = TOML_LICENSE.tomlValue(text)?.takeIf { it.isNotBlank() }
        val authors = TOML_AUTHORS.tomlValue(text)
            ?.split(',')?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty()
        return Meta(
            name, version, null, logo?.let { readEntryBytes(zip, it) },
            homepageUrl = homepage, license = license, authors = authors,
            gameVersions = listOfNotNull(
                TOML_MINECRAFT_RANGE.find(text)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() },
            ),
        )
    }

    /** A mods.toml's text with a byte-order mark and its comment lines dropped. */
    private fun uncomment(bytes: ByteArray): String =
        bytes.decodeToString().removePrefix("\uFEFF").lineSequence().filterNot { it.trimStart().startsWith("#") }.joinToString("\n")

    /**
     * Every `[[mods]]` id with its version, and every hard `[[dependencies.<x>]]`
     * entry, from a mods.toml or neoforge.mods.toml. A dependency is hard unless it
     * says otherwise: `mandatory = false` on Forge, a `type` other than required on
     * NeoForge, or `side = "SERVER"`, which a client never loads.
     * `${file.jarVersion}` resolves through [jarVersion].
     */
    private fun forgeIdentity(text: String, loader: String, jarVersion: () -> String?): Pair<List<ProvidedMod>, List<ModRequirement>> {
        val tables = tomlTables(text)
        val provides = tables.filter { it.first == "mods" }.mapNotNull { (_, values) ->
            val id = values["modId"] ?: return@mapNotNull null
            val raw = values["version"]
            ProvidedMod(id, if (raw != null && raw.startsWith($$"${")) jarVersion() else raw)
        }
        val requires = tables.filter { it.first.startsWith("dependencies.") }.mapNotNull { (_, values) ->
            val id = values["modId"] ?: return@mapNotNull null
            val mandatory = values["mandatory"]?.lowercase()
            val type = values["type"]?.lowercase()
            val side = values["side"]?.uppercase()
            val hard = when {
                mandatory != null -> mandatory == "true"
                type != null -> type == "required"
                else -> true
            }
            if (!hard || side == "SERVER") null
            else ModRequirement(id, listOfNotNull(values["versionRange"]?.takeIf { it.isNotBlank() }), RangeScheme.Maven, loader)
        }
        return provides to requires
    }

    /**
     * The `[[array]]` tables of a TOML document, each with its scalar keys as
     * text, in order. Enough of TOML for a mods.toml: strings in either quote,
     * booleans and bare values, and multi-line strings skipped whole so a
     * description cannot be read as keys.
     */
    private fun tomlTables(text: String): List<Pair<String, Map<String, String>>> {
        val out = ArrayList<Pair<String, MutableMap<String, String>>>()
        var current: MutableMap<String, String>? = null
        var skipUntil: String? = null
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            skipUntil?.let { closing ->
                if (line.contains(closing)) skipUntil = null
                continue
            }
            when {
                // `[[mods]] #mandatory` is how the Forge and NeoForge templates write
                // it, so the header ends at its brackets, not at the line's end.
                line.startsWith("[[") && line.indexOf("]]") > 2 -> {
                    val name = line.substring(2, line.indexOf("]]")).trim().replace("\"", "").replace("'", "")
                    current = mutableMapOf()
                    out += name to current
                }
                line.startsWith("[") -> current = null
                current != null && '=' in line -> {
                    val key = line.substringBefore('=').trim().trim('"', '\'')
                    val value = line.substringAfter('=').trim()
                    val triple = listOf("\"\"\"", "\'\'\'").firstOrNull { value.startsWith(it) }
                    if (triple != null) {
                        if (value.length < 6 || !value.substring(3).contains(triple)) skipUntil = triple
                        continue
                    }
                    current[key] = when {
                        value.startsWith("\"") -> value.drop(1).substringBefore('"')
                        value.startsWith("'") -> value.drop(1).substringBefore('\'')
                        else -> value.substringBefore('#').trim()
                    }
                }
            }
        }
        return out
    }

    /** The value the loader substitutes for `${file.jarVersion}`. */
    private fun manifestImplementationVersion(zip: SharedZip): String? =
        zip.readEntry("META-INF/MANIFEST.MF")?.let(::implementationVersion)

    private fun implementationVersion(manifest: ByteArray): String? =
        manifest.decodeToString()
            .lineSequence()
            .firstOrNull { it.startsWith("Implementation-Version:") }
            ?.substringAfter(':')
            ?.trim()
            ?.ifBlank { null }

    /** The entries of [jar] named in [wanted], read in one pass over the archive held in memory. */
    private fun readEntries(jar: ByteArray, wanted: Set<String>): Map<String, ByteArray> {
        val out = HashMap<String, ByteArray>()
        ZipInputStream(jar.inputStream()).use { zin ->
            while (true) {
                val entry = zin.nextEntry ?: break
                if (entry.name in wanted) out[entry.name] = zin.readBytes()
                if (out.size == wanted.size) break
            }
        }
        return out
    }

    /** A field that may be a bare string OR an array of strings -- take the first usable value. */
    private fun firstString(el: JsonElement?): String? {
        el ?: return null
        runCatching { el.jsonPrimitive.contentOrNull }.getOrNull()?.let { return it }
        return runCatching { el.jsonArray.firstNotNullOfOrNull { it.jsonPrimitive.contentOrNull } }.getOrNull()
    }

    /**
     * Every usable value of a field that may be a bare string OR an array.
     *
     * The sibling of [firstString], for the fields where the array means "any of
     * these" rather than "one of these will do": a Fabric mod that depends on
     * `["1.21", "1.21.1"]` supports both, and answering with the first one names
     * a version the author did not build for.
     */
    private fun allStrings(el: JsonElement?): List<String> {
        el ?: return emptyList()
        runCatching { el.jsonPrimitive.contentOrNull }.getOrNull()?.let { return listOf(it) }
        return runCatching { el.jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull } }.getOrDefault(emptyList())
    }

    /** Map a JSON array (strings or objects) through [transform] to a trimmed, non-blank list. */
    private fun stringList(el: JsonElement?, transform: (JsonElement) -> String?): List<String> {
        el ?: return emptyList()
        val arr = runCatching { el.jsonArray }.getOrNull()
            ?: return listOfNotNull(transform(el)).map { it.trim() }.filter { it.isNotBlank() }
        return arr.mapNotNull(transform).map { it.trim() }.filter { it.isNotBlank() }
    }

    /** Resource pack: `pack.mcmeta` description + `pack.png` icon. */
    private fun readPackMeta(file: Path): Meta? = openSharedZip(file).use { zip ->
        val description = zip.readEntry("pack.mcmeta")?.let { bytes ->
            runCatching {
                json.parseToJsonElement(bytes.decodeToString())
                    .jsonObject["pack"]?.jsonObject?.get("description")?.jsonPrimitive?.contentOrNull
            }.getOrNull()
        }
        Meta(null, null, description, readEntryBytes(zip, "pack.png"))
    }

    private fun readEntryBytes(zip: SharedZip, path: String): ByteArray? =
        zip.readEntry(path.removePrefix("/"))

    /**
     * Last-resort icon probe: an archive whose metadata declares NO icon may still
     * physically carry one (a bare `icon.png` at the root, or the Fabric-convention
     * `assets/<modid>/icon.png` left undeclared). Used as the fallback after a
     * remote (Modrinth) lookup misses, so such a mod shows its own art instead of a
     * letter. Returns null when the archive truly has no recognizable icon.
     */
    fun probeJarIcon(file: Path): ByteArray? = runCatching {
        openSharedZip(file).use { zip ->
            for (name in ICON_CANDIDATES) zip.readEntry(name)?.let { return@use it }
            val nested = zip.entryNames().firstOrNull { it.startsWith("assets/") && it.endsWith("/icon.png") }
            nested?.let { zip.readEntry(it) }
        }
    }.getOrNull()?.let { bytes -> icons?.process(bytes) ?: bytes }

    /** Drop the extension and trailing version/loader tokens so a bare filename reads cleaner. */
    private fun prettyName(fileName: String): String =
        fileName.removeSuffix(".jar").removeSuffix(".zip")
            .substringBefore("-mc")
            .replace(Regex("[-_]\\d.*$"), "")
            .replace('_', ' ')
            .trim()
            .ifBlank { fileName }

    /**
     * A pack's name and version told apart in its file name, the one place a resource pack or a shader keeps its
     * version. "Dark Skyblock v2.0c.cats" is "Dark Skyblock" at "v2.0c.cats", "BSL_v8.2.09" is "BSL" at "v8.2.09",
     * and "Faithful 32x" is all name: a trailing word counts as a version only when it starts with v or r before a
     * digit, or is a number with a dot in it. Minecraft's formatting codes are dropped, since a file named for the
     * game's own pack list carries them and they mean nothing here.
     */
    private fun packNameAndVersion(fileName: String): Pair<String, String?> {
        val bare = fileName.removeSuffix(".zip").removeSuffix(".jar")
            .replace(FORMATTING_CODE, "")
            .replace('_', ' ')
            .replace(SPACES, " ")
            .trim()
        val tail = PACK_VERSION_TAIL.find(bare) ?: return bare to null
        val name = tail.groupValues[1].trim()
        return if (name.isEmpty()) bare to null else name to tail.groupValues[2]
    }

    private class Meta(
        val name: String?,
        val version: String?,
        val description: String?,
        val icon: ByteArray?,
        val homepageUrl: String? = null,
        val license: String? = null,
        val authors: List<String> = emptyList(),
        val dependencies: List<String> = emptyList(),
        /**
         * Every loader whose manifest the archive carries.
         *
         * Filled by the caller, which is the only place that sees all of them: a
         * parser only ever sees the one manifest it was handed.
         */
        val loaders: List<String> = emptyList(),
        /**
         * The game versions the archive names, where it names any.
         *
         * Fabric and Quilt declare them as a dependency on minecraft, which the
         * dependency list filters out as platform noise -- correctly, since it is
         * not a mod, but it is exactly what a reader wants under "Minecraft".
         */
        val gameVersions: List<String> = emptyList(),
        val provides: List<ProvidedMod> = emptyList(),
        val requires: List<ModRequirement> = emptyList(),
    )

    /** The same metadata, told which loaders the archive declared. */
    private fun Meta.withLoaders(loaders: List<String>): Meta =
        Meta(name, version, description, icon, homepageUrl, license, authors, dependencies, loaders, gameVersions, provides, requires)

    /** The same metadata with what the jar [provides] and [requires] across all its manifests. */
    private fun Meta.withIdentity(provides: List<ProvidedMod>, requires: List<ModRequirement>): Meta =
        Meta(name, version, description, icon, homepageUrl, license, authors, dependencies, loaders, gameVersions, provides.distinct(), requires)

    /** Runs the icon through the bound [icons] processor; identity when none is bound or there is no icon. */
    private fun Meta.normalizeIcon(): Meta {
        val processor = icons ?: return this
        val original = icon ?: return this
        val processed = processor.process(original)
        return if (processed === original) this
        else Meta(name, version, description, processed, homepageUrl, license, authors, dependencies, loaders, gameVersions, provides, requires)
    }

    private fun Meta.toCached() =
        CachedMeta(name, version, description, icon, homepageUrl, license, authors, dependencies, loaders, gameVersions, provides, requires)

    private fun CachedMeta.toMeta() =
        Meta(name, version, description, icon, homepageUrl, license, authors, dependencies, loaders, gameVersions, provides, requires)

    private companion object {
        /** `key = "value"` / `key = 'value'`, each quote style closed by its own kind. */
        fun tomlString(prefix: String) = Regex("""$prefix\s*=\s*(?:"([^"]*)"|'([^']*)')""")

        /** The captured value of a [tomlString] match: whichever quote group matched. */
        fun Regex.tomlValue(text: String): String? =
            find(text)?.let { m -> m.groups[1]?.value ?: m.groups[2]?.value }

        val TOML_DISPLAY_NAME = tomlString("displayName")
        val TOML_VERSION = tomlString("""\bversion""")
        val TOML_LOGO = tomlString("logoFile")
        val TOML_DISPLAY_URL = tomlString("displayURL")
        val TOML_LICENSE = tomlString("""(?m)^\s*license""")
        val TOML_AUTHORS = tomlString("authors")
        val ICON_CANDIDATES = listOf("icon.png", "pack.png", "logo.png", "icon.jpg", "logo.jpg")

        /** A Minecraft formatting code: the section sign and the one character after it. */
        val FORMATTING_CODE = Regex("§.")
        val SPACES = Regex("""\s+""")

        /** A name, a separator, and a version at the very end, in brackets or not. See [packNameAndVersion]. */
        val PACK_VERSION_TAIL = Regex("""^(.*?)[\s-]+[\[(]?([vVrR]\d[\w.+-]*|\d+\.\d[\w.+-]*)[\])]?$""")

        /** What is read out of a nested jar: its manifests and, for a version placeholder, MANIFEST.MF. */
        val NESTED_MANIFESTS = setOf(
            "META-INF/neoforge.mods.toml", "META-INF/mods.toml", "fabric.mod.json", "quilt.mod.json", "META-INF/MANIFEST.MF",
        )
        // Platform / loader ids that are always present and add no signal to a "requires" list.
        val PLATFORM_DEPS = setOf("minecraft", "java", "fabricloader", "quilt_loader", "quilted_fabric_api")

        /**
         * The game-version range out of a forge or neoforge dependency block.
         *
         * Section-aware parsing is what the dependency LIST needs and cannot have
         * from a flat scan, but one well-known modId with one well-known key is
         * findable without it: the pair is adjacent in every file that declares it.
         */
        val TOML_MINECRAFT_RANGE = Regex(
            """modId\s*=\s*["']minecraft["'][\s\S]{0,200}?versionRange\s*=\s*["']([^"']*)["']""",
        )
    }
}
