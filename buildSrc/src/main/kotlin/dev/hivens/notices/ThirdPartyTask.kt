package dev.hivens.notices

import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.attributes.Attribute
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.TaskProvider
import org.gradle.kotlin.dsl.register

/**
 * Writes what an assembly ships from others, and the licenses it is under, to `META-INF/nexira/third-party.json` among
 * the assembly's resources, which the page of licenses reads.
 *
 * Two sources, both read off the assembly's own runtime class path, so only what it ships is named and nothing of the
 * repository it does not. The libraries, each matched to its entry in `gradle/third-party.json` by the longest start of
 * its `group:artifact`. And the fonts, icons and native libraries a module of the assembly carries in its own files,
 * which that module names in a `third-party.json` beside its build file.
 *
 * A library no entry matches fails the task: a dependency is named in the catalogue before it ships.
 */
@CacheableTask
abstract class ThirdPartyTask : DefaultTask() {

    /** The libraries on the class path, as `group:artifact:version`. */
    @get:Input
    abstract val libraries: ListProperty<String>

    /** The projects on the class path and the assembly itself, by path. */
    @get:Input
    abstract val projects: SetProperty<String>

    /** The catalogue of libraries, as its text. */
    @get:Input
    abstract val catalogue: Property<String>

    /** The libraries' own license files the catalogue names by `notice`, kept verbatim. */
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val noticeFiles: DirectoryProperty

    /** The `third-party.json` of every project that has one, by the project's path, as its text. */
    @get:Input
    abstract val notices: MapProperty<String, String>

    /** Where the resource is written, as a resources root. */
    @get:OutputDirectory
    abstract val into: DirectoryProperty

    @TaskAction
    fun write() {
        val entries = catalogueEntries(catalogue.get())
        val shipped = projects.get()
        val rows = libraryRows(libraries.get(), entries)
        val root = into.get().asFile
        rows.mapNotNull { it["notice"] as String? }.distinct().forEach { name ->
            val source = noticeFiles.get().file(name).asFile
            if (!source.isFile) throw GradleException("gradle/third-party.json names the notice $name, and gradle/third-party/ has no such file")
            source.copyTo(root.resolve("$NOTICES/$name"), overwrite = true)
        }
        val components = notices.get()
            .filterKeys { it in shipped }
            .toSortedMap()
            .flatMap { (path, text) -> moduleComponents(path, text) }
        val file = into.get().file(RESOURCE).asFile
        file.parentFile.mkdirs()
        file.writeText(JsonOutput.prettyPrint(JsonOutput.toJson(mapOf("libraries" to rows, "components" to components))) + "\n")
    }

    companion object {
        /** Where the assembly's resource stands, which the page of licenses reads. */
        const val RESOURCE: String = "META-INF/nexira/third-party.json"

        /** Where the libraries' own license files stand beside it. */
        const val NOTICES: String = "META-INF/nexira/third-party"
    }
}

/** One entry of the catalogue: the start of a `group:artifact` it matches, and what that library is. */
internal data class CatalogueEntry(val match: String, val name: String, val license: String, val url: String?, val notice: String? = null)

internal fun catalogueEntries(text: String): List<CatalogueEntry> {
    @Suppress("UNCHECKED_CAST")
    val root = JsonSlurper().parseText(text) as Map<String, Any?>
    @Suppress("UNCHECKED_CAST")
    val libraries = root["libraries"] as List<Map<String, Any?>>
    return libraries.map { CatalogueEntry(it["match"] as String, it["name"] as String, it["license"] as String, it["url"] as String?, it["notice"] as String?) }
}

/**
 * [libraries], `group:artifact:version`, as one row a library: its name, license, address, the versions and the
 * artifacts of it shipped. Fails naming every library no entry of [entries] matches.
 */
internal fun libraryRows(libraries: List<String>, entries: List<CatalogueEntry>): List<Map<String, Any?>> {
    val unnamed = mutableListOf<String>()
    val byEntry = linkedMapOf<CatalogueEntry, MutableList<Pair<String, String>>>()
    libraries.distinct().forEach { coordinates ->
        val artifact = coordinates.substringBeforeLast(':')
        val version = coordinates.substringAfterLast(':')
        val entry = entries.filter { artifact.startsWith(it.match) }.maxByOrNull { it.match.length }
        if (entry == null) unnamed += coordinates else byEntry.getOrPut(entry) { mutableListOf() } += artifact to version
    }
    if (unnamed.isNotEmpty()) {
        throw GradleException(
            "These libraries ship and gradle/third-party.json names none of them: ${unnamed.sorted().joinToString()}. " +
                "Add an entry with the license each one's POM states, or its parent's.",
        )
    }
    return byEntry.entries.sortedBy { it.key.name.lowercase() }.map { (entry, shipped) ->
        mapOf(
            "name" to entry.name,
            "license" to entry.license,
            "url" to entry.url,
            "versions" to shipped.map { it.second }.distinct().sorted(),
            "artifacts" to shipped.map { it.first }.distinct().sorted(),
            "notice" to entry.notice,
            "text" to entry.notice?.let { "/${ThirdPartyTask.NOTICES}/$it" },
        )
    }
}

/** The components the module at [path] names in its `third-party.json`, each with the module it comes from. */
internal fun moduleComponents(path: String, text: String): List<Map<String, Any?>> {
    @Suppress("UNCHECKED_CAST")
    val root = JsonSlurper().parseText(text) as Map<String, Any?>
    @Suppress("UNCHECKED_CAST")
    val components = root["components"] as List<Map<String, Any?>>
    return components.map { it + ("module" to path) }
}

/**
 * Registers [ThirdPartyTask] for the runtime class path [configuration] of this project, the catalogue and every
 * project's `third-party.json` as its inputs. What it writes is a resources root to add where the assembly takes its
 * resources from. [artifactType] picks the variant of each dependency where the configuration alone does not, as the
 * Android plugin's own consumers do with `android-classes-jar`.
 */
fun Project.thirdPartyNotices(
    configuration: String,
    name: String = "thirdPartyNotices",
    artifactType: String? = null,
): TaskProvider<ThirdPartyTask> {
    val classPath = configurations.named(configuration).flatMap { runtime ->
        val view = if (artifactType == null) runtime.incoming else runtime.incoming.artifactView {
            attributes { attribute(ARTIFACT_TYPE, artifactType) }
        }
        view.artifacts.resolvedArtifacts
    }
    val own = path
    val files = rootProject.allprojects.mapNotNull { other -> other.file("third-party.json").takeIf { it.isFile }?.let { other.path to it } }
    return tasks.register<ThirdPartyTask>(name) {
        group = "build"
        description = "Writes what $own ships from others, and the licenses it is under, for the page of licenses."
        libraries.set(classPath.map { set ->
            set.mapNotNull { (it.id.componentIdentifier as? ModuleComponentIdentifier)?.let { id -> "${id.group}:${id.module}:${id.version}" } }
                .distinct().sorted()
        })
        projects.set(classPath.map { set -> set.mapNotNull { (it.id.componentIdentifier as? ProjectComponentIdentifier)?.projectPath }.toSet() + own })
        catalogue.set(providers.fileContents(rootProject.layout.projectDirectory.file("gradle/third-party.json")).asText)
        noticeFiles.set(rootProject.layout.projectDirectory.dir("gradle/third-party"))
        files.forEach { (path, file) -> notices.put(path, providers.fileContents(rootProject.layout.projectDirectory.file(file.relativeTo(rootDir).path)).asText) }
        into.set(layout.buildDirectory.dir("generated/third-party/$name"))
    }
}

/** The attribute a resolved artifact's kind is asked for by, the one the Android plugin's own consumers set. */
private val ARTIFACT_TYPE: Attribute<String> = Attribute.of("artifactType", String::class.java)
