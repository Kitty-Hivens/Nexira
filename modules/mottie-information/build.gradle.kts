plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
}

// Who Mottie is, for the desktop and the systems under it. An assembly brings this or Nexira's own answer, never both.
dependencies {
    api(project(":modules:app-information-api"))
    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(25)
}

// The version as the distribution build stamps it, as a file and not as a constant in a class: it is another one after
// every commit, and a constant had everything that compiles against this module compiled again for it.
abstract class StampVersion : DefaultTask() {
    @get:Input
    abstract val version: Property<String>

    @get:OutputDirectory
    abstract val into: DirectoryProperty

    @TaskAction
    fun stamp() = into.file("dev/hivens/mottie/information/version.txt").get().asFile.run { parentFile.mkdirs(); writeText(version.get()) }
}

val stampVersion = tasks.register<StampVersion>("stampVersion") {
    version = project.version.toString()
    into = layout.buildDirectory.dir("generated/version")
}
sourceSets.main { resources.srcDir(stampVersion) }

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    systemProperty("mottie.desktopEntry", rootProject.file("apps/mottie-desktop/mottie.desktop").absolutePath)
}

module {
    id = "nexira.app.information.mottie"
    provides("nexira.app.information" to "1.0")
}
