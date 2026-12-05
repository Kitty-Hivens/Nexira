package dev.hivens.module

/**
 * Reading what a module says about itself, from the plain names and values a jar or a directory can carry.
 *
 * Plain names and values rather than a serializer, for the reason the boot config has the same shape: this is read
 * before anything is loaded, by whatever can read it at that point, and a format that needed a library would be a
 * library the loader has to have before it can decide what to load.
 *
 * Nothing here throws. A malformed manifest is a module that does not load, with a reason that can be shown to the
 * person who installed it, which is a different thing from a launcher that will not start.
 */
object ModuleManifestFormat {

    /** The file a module carries, inside its artifact. */
    const val PATH: String = "META-INF/nexira-module.properties"

    const val ID = "id"
    const val VERSION = "version"
    const val NAME = "name"
    const val PROVIDES = "provides"
    const val REQUIRES = "requires"
    const val USES = "uses"
    const val ENTRY = "entry"

    /** What came of reading one. */
    sealed interface Read {
        data class Manifest(val manifest: ModuleManifest) : Read

        /** It could not be read, and [why] is what to tell whoever installed it. */
        data class Malformed(val why: String) : Read
    }

    /** [fields] as a manifest, or why it is not one. */
    fun read(fields: Map<String, String>): Read {
        val id = fields[ID]?.trim().orEmpty()
        if (id.isEmpty()) return Read.Malformed("it names no $ID")
        val version = fields[VERSION]?.let(ApiVersion::parse)
            ?: return Read.Malformed("its $VERSION is '${fields[VERSION].orEmpty()}', which is not major.minor")
        val provides = fields[PROVIDES].orEmpty().let(ApiVersion::parseAll)
            ?: return Read.Malformed("its $PROVIDES is not a list of name=major.minor")
        val requires = fields[REQUIRES].orEmpty().let(ApiVersion::parseAll)
            ?: return Read.Malformed("its $REQUIRES is not a list of name=major.minor")
        val uses = fields[USES].orEmpty().let(ApiVersion::parseAll)
            ?: return Read.Malformed("its $USES is not a list of name=major.minor")
        return runCatching {
            Read.Manifest(
                ModuleManifest(
                    id = id,
                    version = version,
                    name = fields[NAME]?.trim().orEmpty(),
                    provides = provides,
                    requires = requires,
                    uses = uses,
                    entry = fields[ENTRY]?.trim().orEmpty(),
                ),
            )
        }.getOrElse { Read.Malformed(it.message ?: "it does not describe a module") }
    }

    /** [manifest] as the names and values [read] takes back, which is what a build writes into an artifact. */
    fun write(manifest: ModuleManifest): Map<String, String> = buildMap {
        put(ID, manifest.id)
        put(VERSION, manifest.version.toString())
        if (manifest.name.isNotBlank()) put(NAME, manifest.name)
        if (manifest.provides.isNotEmpty()) put(PROVIDES, list(manifest.provides))
        if (manifest.requires.isNotEmpty()) put(REQUIRES, list(manifest.requires))
        if (manifest.uses.isNotEmpty()) put(USES, list(manifest.uses))
        if (manifest.entry.isNotBlank()) put(ENTRY, manifest.entry)
    }

    /** The text of a `.properties` file holding [manifest], which is what a build puts at [PATH]. */
    fun text(manifest: ModuleManifest): String =
        write(manifest).entries.joinToString("\n", postfix = "\n") { (key, value) -> "$key=$value" }

    /**
     * The names and values of a `.properties` text, by the rules that file format is read by here: one `name=value` a
     * line, a line starting with `#` or `!` a comment, surrounding space dropped. No escapes and no line
     * continuations, because nothing a manifest carries wants them and every one of them is a way to disagree with
     * whoever wrote the file.
     */
    fun fields(text: String): Map<String, String> = buildMap {
        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith('#') || line.startsWith('!')) return@forEach
            val at = line.indexOf('=')
            if (at <= 0) return@forEach
            put(line.take(at).trim(), line.substring(at + 1).trim())
        }
    }

    private fun list(versions: Map<String, ApiVersion>): String =
        versions.entries.joinToString(",") { (name, version) -> "$name=$version" }
}
