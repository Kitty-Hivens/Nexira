import java.net.URI
import java.security.MessageDigest

plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
}

// resvg answering the vector contract: a document in, premultiplied pixels out, through java.lang.foreign.
//
// It names no toolkit and no drawing library. The one thing it needs from the rest of the launcher is which
// system it runs on, for the font families a generic name resolves to, which is the machine artifact's subject.
dependencies {
    api(project(":modules:vector-api"))
    implementation(project(":artifacts:machine"))
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(25)
}

// ── The library this ships with ──────────────────────────────────────────────────────────────────────
//
// The provider binds a library, so the provider carries it: the bundle for the platform being built for
// goes into this jar, under dev/hivens/vector/natives/<platform>/, which is where ResvgLibrary unpacks it
// from. One platform per jar rather than all of them, because an assembly is built on the machine it is
// built for and nobody should carry four megabytes of somebody else's architecture.
//
// The bytes come from the rolling `resvg-natives-<version>` release that .github/workflows/resvg-natives.yml
// uploads, and each is held to the checksum committed in bundle-checksums.txt. The tag is rolling and a
// rebuild replaces its own asset, so what the URL serves is not a function of what was reviewed: without the
// check a jar could carry a library no gate ever ran against.
//
//   -PresvgPlatform=windows-x64   pack another platform's bundle (default: this machine's)
//   -PresvgBundleDir=<dir>        pack a locally built bundle instead of a released one
//   -PresvgBundle=off             pack none, and leave the launcher to find the machine's own copy
val resvgVersion = "0.51.0"
val resvgPlatform = providers.gradleProperty("resvgPlatform").getOrElse(hostPlatform())
val resvgBundleDir = providers.gradleProperty("resvgBundleDir")
val resvgBundleWanted = providers.gradleProperty("resvgBundle").getOrElse("on") != "off"

val checksumFile = layout.projectDirectory.file("bundle-checksums.txt")
// Read through the provider rather than off the file, so the configuration cache knows the file is an input
// and a committed checksum that changed invalidates what was cached against the old one.
val expectedChecksums: Map<String, String> =
    readChecksums(providers.fileContents(checksumFile).asText.orNull)
val expectedForPlatform: String? = expectedChecksums[resvgPlatform]

val downloadedBundle = layout.buildDirectory.file("natives/resvg-natives-$resvgPlatform.tar.gz")

// Nothing below reaches back into this script from inside a task action: the configuration cache cannot
// serialise a reference to the script object, so every action works off plain values captured here.
val bundleUrl = { platform: String ->
    "https://github.com/Kitty-Hivens/Nexira/releases/download/resvg-natives-$resvgVersion/" +
        "resvg-natives-$platform.tar.gz"
}

val downloadResvgBundle = tasks.register("downloadResvgBundle") {
    group = "nexira"
    description = "Fetch the $resvgPlatform resvg bundle from the resvg-natives-$resvgVersion release"
    outputs.file(downloadedBundle)
    // The expectation is an INPUT, or the check is skippable by the thing it guards against: a task with an
    // output and no inputs is up to date whenever its output is still there, and on a rolling tag "still
    // there" says nothing about which bytes they are.
    inputs.property("expected", expectedForPlatform ?: "")
    // No checksum line for this platform means no asset has been built and reviewed for it yet, which is a
    // state the tree is allowed to be in: the launcher then falls back to the machine's own copy, the way it
    // did before any bundle existed. What may not happen is a RELEASE in that state, which is what
    // verifyResvgBundle below is asked by the release jobs.
    val wanted = resvgBundleWanted && !resvgBundleDir.isPresent && expectedForPlatform != null
    onlyIf { wanted }
    val target = downloadedBundle.get().asFile
    val url = bundleUrl(resvgPlatform)
    val platform = resvgPlatform
    val expected = expectedForPlatform
    doLast {
        target.parentFile.mkdirs()
        URI(url).toURL().openStream().use { input -> target.outputStream().use { input.copyTo(it) } }
        val actual = MessageDigest.getInstance("SHA-256").digest(target.readBytes())
            .joinToString("") { "%02x".format(it) }
        if (actual != expected) {
            throw GradleException(
                "the $platform resvg bundle is not the one this revision was built against.\n" +
                    "  expected: $expected\n" +
                    "  got:      $actual\n" +
                    "If the natives were deliberately rebuilt, run " +
                    ":modules:vector-resvg:refreshBundleChecksums and review the diff.",
            )
        }
    }
}

/**
 * Re-reads every platform's bundle off the release and rewrites bundle-checksums.txt. Run it after a
 * deliberate rebuild, then read the diff: a line that moved is a library that changed.
 */
tasks.register("refreshBundleChecksums") {
    group = "nexira"
    description = "Rewrite bundle-checksums.txt from the resvg-natives-$resvgVersion release"
    val file = checksumFile.asFile
    val urls = listOf("linux-x64", "linux-arm64", "windows-x64", "windows-arm64", "macos-arm64").associateWith(bundleUrl)
    doLast {
        val lines = urls.map { (platform, url) ->
            val tmp = File.createTempFile("resvg-bundle", ".tar.gz")
            try {
                URI(url).toURL().openStream().use { input ->
                    tmp.outputStream().use { input.copyTo(it) }
                }
                val digest = MessageDigest.getInstance("SHA-256").digest(tmp.readBytes())
                    .joinToString("") { "%02x".format(it) }
                "$digest  $platform"
            } finally {
                tmp.delete()
            }
        }
        val header = file.readLines().takeWhile { it.startsWith("#") || it.isBlank() }
        file.writeText((header + lines).joinToString("\n") + "\n")
        logger.lifecycle("bundle-checksums.txt: ${lines.size} bundles")
    }
}

// The bundle lands in the module's own resources, so the jar and this module's tests see the same thing:
// a test that unpacks from the classpath is testing what a launcher will unpack.
tasks.named<ProcessResources>("processResources") {
    dependsOn(downloadResvgBundle)
    val into = "dev/hivens/vector/natives/$resvgPlatform"
    if (resvgBundleWanted && resvgBundleDir.isPresent) {
        from(resvgBundleDir) { into(into) }
    } else if (resvgBundleWanted && expectedForPlatform != null) {
        from(tarTree(resources.gzip(downloadedBundle))) { into(into) }
    } else if (resvgBundleWanted) {
        logger.warn(
            "No resvg bundle for $resvgPlatform in bundle-checksums.txt, so this build carries none and the " +
                "launcher will draw vector pictures only where the machine has resvg of its own.",
        )
    }
}

/**
 * That this build actually carries a library, which is what a release has to be held to.
 *
 * A launcher with no bundle draws no badge in any description on a machine without resvg installed, and
 * nothing about it fails: the pictures are simply not there. So the release jobs ask this before they
 * package, and it is deliberately not wired into `check`, where a tree with no asset built yet would fail
 * for a reason that is not a fault.
 */
tasks.register("verifyResvgBundle") {
    group = "nexira"
    description = "Fail unless this build packs the resvg library for $resvgPlatform"
    dependsOn(tasks.named("processResources"))
    val index = layout.buildDirectory.file("resources/main/dev/hivens/vector/natives/$resvgPlatform/index.txt")
        .get().asFile
    val platform = resvgPlatform
    doLast {
        if (!index.isFile) {
            throw GradleException(
                "this build packs no resvg library for $platform, so a launcher from it draws no vector " +
                    "pictures unless the machine has resvg installed. Build the bundle with the resvg natives " +
                    "workflow and commit its checksum, or pack a local one with -PresvgBundleDir=<dir>.",
            )
        }
        logger.lifecycle("The resvg bundle for $platform is packed: ${index.readLines().first()}")
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // The binding is java.lang.foreign, which is restricted: without this the runtime warns on every call and
    // a later release refuses outright. The launcher's own profile carries the same flag.
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    // The live probe needs a library to draw through, which is the bundle this jar carries or one the natives
    // workflow has just built and names. Both are asked for by name, so an ordinary run does neither.
    System.getenv("NEXIRA_RESVG_PROBE")?.let { environment("NEXIRA_RESVG_PROBE", it) }
    System.getenv("NEXIRA_RESVG_LIBRARY")?.let { environment("NEXIRA_RESVG_LIBRARY", it) }
}

// What this module says about itself, written into its artifact so a loader that never saw this
// project can read what it answers to and what it needs. See nexira.module.
module {
    id = "nexira.vector.resvg"
    provides("nexira.vector" to "1.0")
    requires("nexira.vector.api" to "1.0")
}

/** The platform token for the machine this build runs on, in the vocabulary the bundles are named by. */
fun hostPlatform(): String {
    val name = System.getProperty("os.name").lowercase()
    val os = when {
        name.contains("win") -> "windows"
        name.contains("mac") || name.contains("darwin") -> "macos"
        else -> "linux"
    }
    val arch = System.getProperty("os.arch").lowercase()
    val cpu = if (arch.contains("aarch64") || arch.contains("arm64")) "arm64" else "x64"
    return "$os-$cpu"
}

fun readChecksums(text: String?): Map<String, String> =
    text.orEmpty().lines()
        .map { it.substringBefore('#').trim() }
        .filter { it.isNotEmpty() }
        .associate { line ->
            val parts = line.split(Regex("\\s+"), limit = 2)
            parts[1].trim() to parts[0].trim()
        }
