plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose.compiler)
    `java-test-fixtures`
}

// Compose answering the toolkit contract.
//
// Two files: the tables that put the platform's vocabulary into Compose's words, and the one file that reaches into
// Compose's internals. The second is the reason this module is small on purpose, see its header.
dependencies {
    api(project(":host:toolkit-api"))
    // The pointer's shape is asked of this, and it is named in the constructor, so it travels with the artifact.
    api(project(":host:cursor-api"))
    // The shapes as Compose's own pointer type, which is what an interface written in Compose hands over. Not a
    // provider and not a contract: the table has to live somewhere both this and the look's cursor axis can read.
    implementation(project(":host:cursor-compose"))
    api(project(":host:clipboard-api"))
    implementation(libs.compose.runtime)
    implementation(libs.compose.ui)
    implementation(libs.slf4j.api)

    // TestScene: an interface run the way a launcher runs it, on a thread standing in for the platform's, with no
    // window. What the tests of every module that draws stand on.
    testFixturesApi(project(":host:toolkit-api"))
    testFixturesApi(libs.compose.runtime)
    testFixturesApi(libs.compose.ui)
    testFixturesApi(libs.kotlinx.coroutines.test)
    testFixturesRuntimeOnly(libs.skiko.awt.runtime)

    testImplementation(kotlin("test"))
    testImplementation(libs.compose.foundation)
    // Only a test draws without a launcher round it, so only a test has to bring Skia's own natives. In a launcher
    // the copy that runs is Compose's, see the catalog.
    testRuntimeOnly(libs.skiko.awt.runtime)
    // The live probe needs the real stack under it: a pump, a window and a GL context. Allowed in a test
    // configuration alone, because a toolkit is only honestly checked against a window a compositor gave.
    testImplementation(project(":host:platform-sdl"))
    testImplementation(project(":host:window-sdl"))
    testImplementation(project(":host:draw-target-gl"))
    // The probe closes the loop this contract opens: what the toolkit says about the caret is what the windowing
    // system is told. Neither module names the other, so the check that they fit has to stand outside both.
    testImplementation(project(":host:text-input-sdl"))
}

kotlin {
    jvmToolchain(25)
    // The fixtures reach the toolkit's internals: the scene's semantics, and the key and button tables.
    target.compilations.getByName("testFixtures").associateWith(target.compilations.getByName("main"))
    compilerOptions {
        // The internals this module exists to keep in one place. Named here rather than per file so the opt-in is
        // visible in the build, which is where somebody looks when asking what a Compose bump can break.
        optIn.add("androidx.compose.ui.InternalComposeUiApi")
        optIn.add("androidx.compose.ui.ExperimentalComposeUiApi")
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // Nothing here opens an AWT window. A test that ran otherwise would be testing a different path than a launcher.
    systemProperty("java.awt.headless", "true")
}

/**
 * The same tests again with `java.desktop` taken out of the module graph.
 *
 * The launcher is on its way to a runtime image that does not carry that module at all, and the failure mode of a
 * missed path there is not a dead button, it is `NoClassDefFoundError` in front of a person. So the question "did we
 * find every path into AWT" is asked of the machine rather than of whoever is reading the diff: anything that reaches
 * `java.awt` fails here, by name, with a stack.
 *
 * The module list is the one the runtime image carries, minus `java.desktop`, plus what Gradle's own test worker
 * needs to start and to write its report.
 *
 * **It fails today, and what it reports is the point.** Thirteen of fourteen tests die on `java.awt.Cursor`, because
 * Compose's own four default pointers ARE AWT cursors: `PointerIcon.Default`, `Text`, `Hand` and `Crosshair` are
 * built by its desktop half, so anything that touches a pointer icon, a text field included, needs the module. Five
 * more die on `java.awt.HeadlessException`, which is the clipboard: the default platform clipboard Compose builds
 * for a scene reaches for the AWT toolkit's own. Neither is ours to change, which is why this is a measurement
 * rather than a gate wired into `check`. The day it passes, `java.desktop` leaves the runtime image, and nothing
 * else here has to notice. See #873.
 */
val testWithoutAwt by tasks.registering(Test::class) {
    group = "verification"
    description = "Runs the toolkit's tests with java.desktop absent, the way a shipped runtime image will be."
    val main = tasks.named<Test>("test")
    testClassesDirs = files(main.map { it.testClassesDirs })
    classpath = files(main.map { it.classpath })
    useJUnitPlatform()
    jvmArgs("--limit-modules", MODULES_WITHOUT_AWT)
}

private val MODULES_WITHOUT_AWT = listOf(
    // What the runtime image lists today, minus java.desktop.
    "java.base", "java.logging", "java.management", "jdk.management", "java.prefs",
    "jdk.crypto.ec", "jdk.security.auth", "jdk.unsupported", "jdk.zipfs", "jdk.charsets",
    // What Gradle's test worker needs on top: the report is XML, and the worker attaches to the build.
    "java.xml", "java.naming", "java.instrument", "jdk.attach", "java.compiler",
).joinToString(",")

// What this module says about itself, written into its artifact so a loader that never saw this
// project can read what it answers to and what it needs. See nexira.module.
module {
    id = "nexira.toolkit.compose"
    provides("nexira.toolkit" to "1.0")
    requires("nexira.toolkit.api" to "1.1")
    // The pointer's shape, where the assembly brought something that draws one. Used and not required: an interface
    // with no cursor still opens, and the desktop goes on drawing whatever it was drawing.
    uses("nexira.cursor.api" to "1.0")
}
