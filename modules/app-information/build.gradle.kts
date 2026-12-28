import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// Nexira's own answer to the application information contract: its name, how the desktop and the systems under it
// know it, and the version the build stamped. The one place the launcher's identity is written, which is the reason it
// is a module and not a constant in the engine: a fork that renames itself replaces this and touches nothing else.
//
// Both platforms, because what reads the identity is mostly code shared with Android, and a provider on one of them
// would leave a title and a version unanswered on the other.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.app.information"
        compileSdk { launcherApi(providers) }
        minSdk = 31
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_25)
        }
    }

    sourceSets {
        val jvmSharedMain = create("jvmSharedMain") {
            dependsOn(getByName("commonMain"))
        }
        getByName("jvmMain").dependsOn(jvmSharedMain)
        getByName("androidMain").dependsOn(jvmSharedMain)

        getByName("jvmSharedMain") {
            dependencies {
                api(project(":modules:app-information-api"))
                // What a module declares about itself.
                implementation(project(":kernel:module-api"))
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
            }
        }
    }
}

// The version as the distribution build stamps it, as a file and not as a constant in a class: it is another one after
// every commit, and a constant had everything that compiles against this module compiled again for it.
abstract class StampVersion : DefaultTask() {
    @get:Input
    abstract val version: Property<String>

    @get:OutputDirectory
    abstract val into: DirectoryProperty

    @TaskAction
    fun stamp() = into.file("dev/hivens/app/information/version.txt").get().asFile.run { parentFile.mkdirs(); writeText(version.get()) }
}

val stampVersion = tasks.register<StampVersion>("stampVersion") {
    version = project.version.toString()
    into = layout.buildDirectory.dir("generated/version")
}
kotlin.sourceSets.named("jvmSharedMain") { resources.srcDir(stampVersion) }

// When the commit the build is made from was made, from git and not from the clock: the clock would freeze in the
// configuration cache, and the commit's time moves exactly when the source does. A tree with no git history stamps
// nothing, and the provider says it does not know.
val gitCommitTimeMillis: Provider<String> = providers.exec {
    commandLine("git", "log", "-1", "--format=%ct", "HEAD")
    isIgnoreExitValue = true
}.standardOutput.asText.map { it.trim().toLongOrNull()?.times(1000L)?.toString().orEmpty() }

// A file for the same reason as the version beside it: a constant would compile everything that reads this module
// again after every commit.
abstract class StampCommitTime : DefaultTask() {
    @get:Input
    abstract val millis: Property<String>

    @get:OutputDirectory
    abstract val into: DirectoryProperty

    @TaskAction
    fun stamp() = into.file("dev/hivens/app/information/committed-at.txt").get().asFile.run { parentFile.mkdirs(); writeText(millis.get()) }
}

val stampCommitTime = tasks.register<StampCommitTime>("stampCommitTime") {
    millis = gitCommitTimeMillis
    into = layout.buildDirectory.dir("generated/committed-at")
}
kotlin.sourceSets.named("jvmSharedMain") { resources.srcDir(stampCommitTime) }

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    systemProperty("nexira.appInformationApi", providers.gradleProperty("nexira.appInformationApi").get())
    // What the test holds the provider's window class to: the desktop entry the packaging installs.
    systemProperty("nexira.desktopEntry", rootProject.file("resources/nexira.desktop").absolutePath)
    // And its mark: the drawing the site has.
    systemProperty("nexira.mark", rootProject.file("docs/src/assets/nexira-mark.svg").absolutePath)
}

// What this module says about itself, written into its artifact so a loader that never saw this project can read what
// it answers to. See nexira.module.
module {
    id = "nexira.app.information.nexira"
    provides("nexira.app.information" to "1.0")
}
