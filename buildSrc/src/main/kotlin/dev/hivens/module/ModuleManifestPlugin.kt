package dev.hivens.module

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.api.DefaultTask
import org.gradle.kotlin.dsl.create
import org.gradle.kotlin.dsl.register
import java.io.File

/**
 * Makes a Gradle project declare itself a module, which is the difference between a module and a directory.
 *
 * A subproject that happens to be on the classpath states nothing about itself: whoever assembles it has to know
 * what it answers and what it needs, and that knowledge lives in somebody's head. This writes the declaration into
 * the artifact, where a loader that has never seen the project can read it.
 *
 * The vocabulary is a Linux distribution's, because the problem is the same: `provides` is a name somebody else can
 * ask for, `requires` is what must be there, and a loader binds the one to the other. A contract is a name; a
 * provider is a module that provides it.
 *
 * ```
 * module {
 *     id = "nexira.window.sdl"
 *     version = "1.0"
 *     provides("nexira.window" to "1.0")
 *     requires("nexira.platform" to "1.0")
 * }
 * ```
 *
 * The file lands in the jar at the one path a loader looks at, so a module is a module wherever it is built from. It
 * is written by [ModuleManifestFormat], the loader's own reader's own format, which buildSrc compiles in from
 * :module-model rather than copying: see its build file.
 */
class ModuleManifestPlugin : Plugin<Project> {

    override fun apply(project: Project) {
        val declaration = project.extensions.create<ModuleDeclaration>("module")
        val written = project.layout.buildDirectory.file("generated/module/$MANIFEST_PATH")

        val write = project.tasks.register<WriteModuleManifest>("writeModuleManifest") {
            group = "build"
            description = "Writes what this module says about itself into its artifact."
            id.set(declaration.id)
            version.set(declaration.version)
            moduleName.set(declaration.name)
            provides.set(declaration.provides)
            requires.set(declaration.requires)
            uses.set(declaration.uses)
            entry.set(declaration.entry)
            into.set(written)
        }

        // Into the artifact ITSELF, not beside it: a module read from a jar on disk has no project to ask. Both
        // shapes of Kotlin project are covered, because a contract here is as likely to be multiplatform as a
        // provider is to be plain JVM, and a module that declared itself and shipped nothing would be the worst of
        // the two: it reads as done in the build file and is a directory on the classpath.
        val generated = project.layout.buildDirectory.dir("generated/module")
        project.pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
            project.tasks.named("processResources") { dependsOn(write) }
            project.afterEvaluate {
                val sets = project.extensions.findByType(org.gradle.api.tasks.SourceSetContainer::class.java)
                sets?.findByName("main")?.output?.dir(mapOf("builtBy" to write), generated)
            }
        }
        project.pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") {
            // Every jar the targets produce, since a module is a module on whichever platform it ships for.
            project.tasks.withType(org.gradle.api.tasks.bundling.Jar::class.java).configureEach {
                dependsOn(write)
                from(generated)
            }
        }

    }

    companion object {
        /** Where a loader looks, which has to be the one place for every module there is. */
        const val MANIFEST_PATH: String = "META-INF/nexira-module.properties"
    }
}

/** What a module says about itself, as its build file states it. */
abstract class ModuleDeclaration {
    abstract val id: Property<String>
    abstract val version: Property<String>
    abstract val name: Property<String>
    abstract val provides: MapProperty<String, String>
    abstract val requires: MapProperty<String, String>
    abstract val uses: MapProperty<String, String>
    abstract val entry: Property<String>

    init {
        version.convention("1.0")
        name.convention("")
        entry.convention("")
    }

    /** Names this module answers to, each at the version it answers them at. */
    fun provides(vararg named: Pair<String, String>) = named.forEach { provides.put(it.first, it.second) }

    /** Names it does not run without. */
    fun requires(vararg named: Pair<String, String>) = named.forEach { requires.put(it.first, it.second) }

    /** Names it takes where they are there and does without where they are not. */
    fun uses(vararg named: Pair<String, String>) = named.forEach { uses.put(it.first, it.second) }
}

/** Writes the declaration where a loader reads it. */
abstract class WriteModuleManifest : DefaultTask() {
    @get:Input abstract val id: Property<String>
    @get:Input abstract val version: Property<String>
    @get:Input abstract val moduleName: Property<String>
    @get:Input abstract val provides: MapProperty<String, String>
    @get:Input abstract val requires: MapProperty<String, String>
    @get:Input abstract val uses: MapProperty<String, String>
    @get:Input abstract val entry: Property<String>
    @get:OutputFile abstract val into: org.gradle.api.file.RegularFileProperty

    @TaskAction
    fun write() {
        val declared = id.orNull
        check(!declared.isNullOrBlank()) { "${project.path} applies the module plugin and declares no id" }
        // Built as the type a loader reads, then written by that type's own format. A declaration a loader would
        // refuse therefore fails the build that wrote it, which is where somebody can still fix it: a bad id, a
        // version that is not major.minor, a name both required and used.
        val manifest = ModuleManifest(
            id = declared,
            version = version(VERSION, version.get()),
            name = moduleName.get(),
            provides = versions(ModuleManifestFormat.PROVIDES, provides.get()),
            requires = versions(ModuleManifestFormat.REQUIRES, requires.get()),
            uses = versions(ModuleManifestFormat.USES, uses.get()),
            entry = entry.get(),
        )
        val file: File = into.get().asFile
        file.parentFile.mkdirs()
        file.writeText(HEADER + ModuleManifestFormat.text(manifest))
    }

    private fun version(field: String, text: String): ApiVersion = ApiVersion.parse(text)
        ?: error("${project.path} declares $field '$text', which is not major.minor")

    private fun versions(field: String, named: Map<String, String>): Map<String, ApiVersion> =
        named.mapValues { (name, text) ->
            ApiVersion.parse(text) ?: error("${project.path} declares $field '$name' at '$text', which is not major.minor")
        }

    private companion object {
        const val VERSION = ModuleManifestFormat.VERSION
        const val HEADER = "# Written by the build from this module's own declaration. See ModuleManifestPlugin.\n"
    }
}
