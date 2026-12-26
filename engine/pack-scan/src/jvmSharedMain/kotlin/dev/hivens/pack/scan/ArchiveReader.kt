package dev.hivens.pack.scan

import dev.hivens.files.SharedZip
import dev.hivens.files.openSharedZip
import dev.hivens.pack.content.ContentKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.slf4j.LoggerFactory
import java.nio.file.Path
import java.util.zip.ZipInputStream

/**
 * Reads what an archive says about itself: a mod's manifests (Forge, NeoForge, Fabric, Quilt), the jars
 * nested in it, and a resource pack's description. [icons] bounds or drops the icon it finds, see [IconFit].
 *
 * A change to what is parsed here needs [ContentScanCache]'s format stamp moved, or files that did not
 * change on disk keep their old answer.
 */
internal class ArchiveReader(private val icons: (ByteArray) -> ByteArray?) {

    private val log = LoggerFactory.getLogger(ArchiveReader::class.java)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** What [file] says of itself, or null where it says nothing. A shader pack has no metadata of its own. */
    fun read(file: Path, kind: ContentKind): ArchiveMeta? {
        val meta = when (kind) {
            ContentKind.Mod -> readMod(file)
            ContentKind.ResourcePack -> readPack(file)
            ContentKind.ShaderPack -> null
        }
        return meta?.icon?.let { meta.copy(icon = icons(it)) } ?: meta
    }

    /**
     * TOML first when present: forge-only jars routinely ship a dummy
     * fabric.mod.json stub ("not a fabric mod") to scold a wrong-loader launch,
     * and reading it first put the stub's garbage on the row. A genuine
     * dual-loader jar describes the same mod in both files, so preferring the
     * TOML loses nothing there.
     */
    private fun readMod(file: Path): ArchiveMeta? = openSharedZip(file).use { zip ->
        val manifests = manifests(zip::readEntry)
        val nested = nestedProvides(zip)
        val shown = manifests.entries.firstOrNull()
        val meta = when (shown?.key) {
            NEOFORGE, FORGE -> parseForgeToml(zip, shown.value)
            FABRIC -> parseFabric(zip, shown.value)
            QUILT -> parseQuilt(zip, shown.value)
            // No manifest of its own but mods inside it: Kotlin for Forge ships its
            // mod only as a nested jar, and it is installed all the same.
            else -> return@use if (nested.isEmpty()) null else ArchiveMeta(provides = nested)
        }
        // The display fields come from whichever manifest was parsed. What the jar
        // provides and requires comes from every manifest it carries: a jar built
        // for several loaders can name itself and its needs differently in each,
        // and the pack's loader decides which requirements count, see
        // dependencyIssues. Nested jars add what they provide: a library bundled
        // inside a mod is installed as far as anything requiring it knows.
        val identities = identities(manifests) { manifestImplementationVersion(zip) }
        meta.copy(
            // Every loader the archive declares, not just the one that answered. A multiloader build
            // declares two and runs under both.
            loaders = manifests.keys.map(LOADER_OF::getValue),
            provides = (identities.flatMap { it.first } + nested).distinct(),
            requires = identities.flatMap { it.second }.distinct(),
        )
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
            identities(manifests(zip::readEntry)) { null }.flatMap { it.first }.mapTo(HashSet()) { it.id.lowercase() }
        }
    }.getOrDefault(emptySet())

    /**
     * The ids the jars nested one level inside [zip] provide: Fabric's
     * `META-INF/jars/` and Forge's `META-INF/jarjar/`. Of every manifest a nested jar
     * carries, since one built for several loaders has an id of its own in each. One that
     * cannot be read provides nothing rather than failing the archive around it.
     */
    private fun nestedProvides(zip: SharedZip): List<ProvidedMod> =
        zip.entryNames()
            .filter { (it.startsWith("META-INF/jars/") || it.startsWith("META-INF/jarjar/")) && it.endsWith(".jar") }
            .toList()
            .flatMap { name ->
                try {
                    val bytes = zip.readEntry(name) ?: return@flatMap emptyList()
                    val inner = readEntries(bytes, LOADER_OF.keys + JAR_MANIFEST)
                    identities(manifests(inner::get)) { inner[JAR_MANIFEST]?.let(::implementationVersion) }.flatMap { it.first }
                } catch (e: Exception) {
                    log.debug("nested jar {} unreadable: {}", name, e.message)
                    emptyList()
                }
            }

    /**
     * The mod manifests [entry] finds in one archive, by path, the one its display fields are read from
     * first. A mods.toml beside a neoforge.mods.toml is not among them.
     */
    private fun manifests(entry: (String) -> ByteArray?): Map<String, ByteArray> = buildMap {
        for (path in LOADER_OF.keys) {
            if (path == FORGE && NEOFORGE in this) continue
            entry(path)?.let { put(path, it) }
        }
    }

    /**
     * What each of [manifests] says the archive provides and requires, in their order. A Fabric or Quilt
     * manifest that does not parse says nothing. [jarVersion] is what `${file.jarVersion}` stands for.
     */
    private fun identities(
        manifests: Map<String, ByteArray>,
        jarVersion: () -> String?,
    ): List<Pair<List<ProvidedMod>, List<ModRequirement>>> = manifests.mapNotNull { (path, bytes) ->
        when (path) {
            NEOFORGE, FORGE -> forgeIdentity(uncomment(bytes), LOADER_OF.getValue(path), jarVersion)
            else -> runCatching {
                val root = json.parseToJsonElement(bytes.decodeToString()).jsonObject
                if (path == FABRIC) fabricIdentity(root) else root["quilt_loader"]?.jsonObject?.let(::quiltIdentity)
            }.getOrNull()
        }
    }

    private fun parseFabric(zip: SharedZip, bytes: ByteArray): ArchiveMeta {
        val root = json.parseToJsonElement(bytes.decodeToString()).jsonObject
        val name = root["name"]?.jsonPrimitive?.contentOrNull
        val version = root["version"]?.jsonPrimitive?.contentOrNull
        val description = root["description"]?.jsonPrimitive?.contentOrNull
        // `icon` is either a path string or a {size: path} object: take the largest.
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
        val depends = dependsObject?.keys?.toList().orEmpty().filterNot { isPlatform(it) }
        return ArchiveMeta(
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

    private fun parseQuilt(zip: SharedZip, bytes: ByteArray): ArchiveMeta {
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
            .filterNot { isPlatform(it) }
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
        return ArchiveMeta(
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
     * TOML has no bundled parser. A `key = "value"` line scan covers the fields we
     * show. Values match by their OWN quote style, so an apostrophe inside a
     * double-quoted name ("Brewin' And Chewin'") no longer truncates the capture.
     * A `${file.jarVersion}` version placeholder resolves the way the loader
     * resolves it: from the manifest's Implementation-Version. The ids and the
     * `[[dependencies.<modid>]]` blocks are read by [forgeIdentity], which follows
     * the tables.
     */
    private fun parseForgeToml(zip: SharedZip, bytes: ByteArray): ArchiveMeta {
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
        return ArchiveMeta(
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
        zip.readEntry(JAR_MANIFEST)?.let(::implementationVersion)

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

    /** A field that may be a bare string OR an array of strings: take the first usable value. */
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
    private fun readPack(file: Path): ArchiveMeta? = openSharedZip(file).use { zip ->
        val description = zip.readEntry("pack.mcmeta")?.let { bytes ->
            runCatching {
                json.parseToJsonElement(bytes.decodeToString())
                    .jsonObject["pack"]?.jsonObject?.get("description")?.jsonPrimitive?.contentOrNull
            }.getOrNull()
        }
        ArchiveMeta(null, null, description, readEntryBytes(zip, "pack.png"))
    }

    private fun readEntryBytes(zip: SharedZip, path: String): ByteArray? =
        zip.readEntry(path.removePrefix("/"))

    /**
     * Last-resort icon probe: an archive whose metadata declares NO icon may still
     * physically carry one (a bare `icon.png` at the root, or the Fabric-convention
     * `assets/<modid>/icon.png` left undeclared). The fallback once a
     * catalogue has nothing either, so such a mod shows its own art instead of a
     * letter. Returns null when the archive truly has no recognizable icon.
     */
    fun probeIcon(file: Path): ByteArray? = runCatching {
        openSharedZip(file).use { zip ->
            for (name in ICON_CANDIDATES) zip.readEntry(name)?.let { return@use it }
            val nested = zip.entryNames().firstOrNull { it.startsWith("assets/") && it.endsWith("/icon.png") }
            nested?.let { zip.readEntry(it) }
        }
    }.getOrNull()?.let(icons)

    private companion object {
        const val NEOFORGE = "META-INF/neoforge.mods.toml"
        const val FORGE = "META-INF/mods.toml"
        const val FABRIC = "fabric.mod.json"
        const val QUILT = "quilt.mod.json"
        const val JAR_MANIFEST = "META-INF/MANIFEST.MF"

        /** The loader each mod manifest is for, in the order an archive's own fields are read from them. */
        val LOADER_OF = linkedMapOf(NEOFORGE to "neoforge", FORGE to "forge", FABRIC to "fabric", QUILT to "quilt")

        val ICON_CANDIDATES = listOf("icon.png", "pack.png", "logo.png", "icon.jpg", "logo.jpg")

        /** Ids that are always present and add no signal to a "requires" list. What a loader answers itself is not known here. */
        fun isPlatform(id: String): Boolean = id.lowercase() in GAME_IDS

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
