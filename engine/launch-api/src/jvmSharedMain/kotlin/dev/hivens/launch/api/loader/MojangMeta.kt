package dev.hivens.launch.api.loader

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

/**
 * The part of Mojang's launcher-meta format a loader has to read: a library, the files behind it, the rules that
 * say whether this machine wants it, and the modern argument block.
 *
 * It is here rather than with the launch because an overlay is written in the same format as the vanilla profile
 * it overlays: every loader whose installer or meta service answers with a `version.json` parses these, and the
 * two functions below are the rules of that format rather than anybody's policy. Only the fields something reads
 * are modelled, and the shared Json ignores unknown keys, so the dozens omitted parse and are discarded.
 *
 * A loader reads these, it does not write them: a field added here as Mojang's format grows is an addition for
 * every reader, whatever it does to the constructor of a type nobody constructs.
 */

/**
 * The modern `arguments` block: `jvm` and `game` are each a heterogeneous list where an entry is either a bare
 * string token or a conditional object `{rules:[...], value: String|[String]}`. [flattenArguments] resolves the
 * conditionals for one platform.
 */
@Serializable
data class MojangArguments(
    val jvm: List<JsonElement> = emptyList(),
    val game: List<JsonElement> = emptyList(),
    /**
     * What Mojang's own launcher starts the version with where a person set no options of the JVM, present from 26.1 on:
     * a heap, a collector and its tuning. Its rules also tell systems apart by their version, which [flattenArguments]
     * does not read.
     */
    @SerialName("default-user-jvm") val defaultUserJvm: List<JsonElement> = emptyList(),
)

/**
 * A single downloadable file. Library artifacts carry a maven-relative [path]; the client jar has no path (placed
 * at a synthetic coord by the provisioner), so [path] defaults to empty. An empty [url] is an artifact the
 * document expects to come from somewhere else: the vanilla base, or the installer's own `maven/` tree.
 */
@Serializable
data class MojangArtifact(
    val path: String = "",
    val sha1: String,
    val size: Long = 0,
    val url: String = "",
)

@Serializable
data class MojangLibrary(
    val name: String,
    val downloads: MojangLibraryDownloads? = null,
    val rules: List<MojangRule> = emptyList(),
)

/**
 * [artifact] is the main jar that belongs on the classpath. [classifiers] carries the platform-native jars (lwjgl
 * `.so`/`.dll`/`.dylib`) on pre-1.19 versions, keyed by classifier (`natives-linux`, `natives-windows`,
 * `natives-osx`, ...); 1.19+ instead lists each native as its own library whose `name` ends in a `natives-<os>`
 * classifier. Whoever provisions picks the host-matching ones so the natives extracted are the exact LWJGL the
 * classpath references: a fixed fallback version would mismatch the bindings and LWJGL refuses to start.
 */
@Serializable
data class MojangLibraryDownloads(
    val artifact: MojangArtifact? = null,
    val classifiers: Map<String, MojangArtifact> = emptyMap(),
)

@Serializable
data class MojangRule(
    val action: String,
    val os: MojangOs? = null,
)

@Serializable
data class MojangOs(
    val name: String? = null,
    /** `x64`, `arm64` and the rest, as a loader's json narrows a system to one architecture. */
    val arch: String? = null,
)

/**
 * The launch-profile subset of a loader's `version.json`, which is a vanilla overlay. Distinct from the full
 * vanilla profile because an overlay omits `assetIndex` and `downloads`, inheriting them. Legacy (up to 1.12.2)
 * overlays carry a flat [minecraftArguments] string, modern ones the structured [arguments] block beside
 * [inheritsFrom], and a self-contained profile carries [arguments] with no [inheritsFrom] at all.
 */
@Serializable
data class LoaderVersionJson(
    val mainClass: String,
    val libraries: List<MojangLibrary> = emptyList(),
    val minecraftArguments: String? = null,
    val inheritsFrom: String? = null,
    val arguments: MojangArguments? = null,
    /** The Java the build is made for. Null for a loader that leaves it to the Minecraft version. */
    val javaVersion: MojangJavaVersion? = null,
)

/** The Java a version json names. */
@Serializable
data class MojangJavaVersion(
    val majorVersion: Int,
)

/**
 * Whether a library with these [rules] belongs on [mojangOs].
 *
 * Rules are evaluated in order and the last matching one wins, which is how a version json expresses "allow
 * everywhere, disallow on osx" and the reverse. No rules at all means the library is unconditional.
 *
 * [arm64] says the host is one, for the rules that name an architecture. A host is 64-bit here, so a rule for any
 * other architecture matches none.
 *
 * Anyone reading a version json has to apply this, not just the classpath builder: a mac-only entry like
 * `ca.weblite:java-objc-bridge` is absent from a Windows install by design, and treating its absence as a failed
 * install blocks the pack over a file that must not be there.
 */
fun libraryRulesAllow(rules: List<MojangRule>, mojangOs: String, arm64: Boolean = false): Boolean {
    if (rules.isEmpty()) return true
    var allowed = false
    for (rule in rules) {
        // An os name with the architecture after it (`osx-arm64`) is how a loader's own json names an Apple
        // Silicon build. Mojang's manifests never do, so it matches only a host that says it is one.
        val system = rule.os?.name?.let { it == mojangOs || (arm64 && it == "$mojangOs-arm64") } ?: true
        val processor = rule.os?.arch?.let { it in if (arm64) ARM64_ARCHES else X64_ARCHES } ?: true
        if (system && processor) allowed = rule.action == "allow"
    }
    return allowed
}

private val ARM64_ARCHES = setOf("arm64", "aarch64")
private val X64_ARCHES = setOf("x64", "x86_64", "amd64")

/**
 * Resolves a modern `arguments.jvm` / `arguments.game` list to concrete tokens for [mojangOs] (a
 * `dev.hivens.machine.Platform.mojang` value). `${...}` placeholders are PRESERVED: whoever builds the command
 * substitutes them once the final paths are known. A bare string passes through; a conditional object contributes
 * its value only when its rules allow. Feature-gated entries (demo, custom resolution, quick-play) are dropped,
 * since a feature is no part of a version. The launch reads the ones it starts a game with by the feature itself.
 */
fun flattenArguments(elements: List<JsonElement>, mojangOs: String): List<String> {
    val out = ArrayList<String>()
    for (el in elements) {
        when (el) {
            is JsonPrimitive -> if (el.isString) out += el.content
            is JsonObject -> {
                val rules = el["rules"]?.jsonArray
                if (rules != null && !argumentRulesAllow(rules, mojangOs)) continue
                when (val value = el["value"]) {
                    is JsonPrimitive -> if (value.isString) out += value.content
                    is JsonArray -> value.forEach { if (it is JsonPrimitive && it.isString) out += it.content }
                    else -> {}
                }
            }
            else -> {}
        }
    }
    return out
}

/**
 * Last-match-wins rule evaluation for a modern argument entry: a rule with no `os` matches any platform; an
 * `os.name` must equal [mojangOs]. Any rule carrying a `features` block is skipped (no feature is enabled, so it
 * can neither grant nor deny), which drops feature-only-gated args entirely.
 */
private fun argumentRulesAllow(rules: JsonArray, mojangOs: String): Boolean {
    var allowed = false
    for (rule in rules) {
        val obj = rule as? JsonObject ?: continue
        if (obj.containsKey("features")) continue
        val action = (obj["action"] as? JsonPrimitive)?.content ?: "allow"
        val osName = (obj["os"] as? JsonObject)?.get("name")?.jsonPrimitive?.content
        val matches = osName == null || osName == mojangOs
        if (matches) allowed = action == "allow"
    }
    return allowed
}
