import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import com.android.build.api.dsl.LibraryExtension
import com.android.build.api.dsl.Lint
import dev.hivens.android.launcherApi
import dev.hivens.android.launcherLint
import org.jetbrains.kotlin.gradle.dsl.KotlinBaseExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import java.time.Duration

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.kotlin.compose.compiler) apply false
    alias(libs.plugins.compose) apply false
    alias(libs.plugins.buildconfig) apply false
    alias(libs.plugins.android.kmp.library) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.versions)
}

fun getGitVersion(providerFactory: ProviderFactory): String {
    return try {
        val version = providerFactory.exec {
            commandLine("git", "describe", "--tags", "--always", "--dirty")
        }.standardOutput.asText.get().trim().removePrefix("v")

        // `--always` falls back to a bare commit SHA when no tag is reachable
        // (the test CI does a shallow, no-tags checkout). A SHA carries no dotted
        // version component, and an all-numeric short SHA would otherwise parse as
        // a single huge version number and invert every version comparison. Treat
        // "no reachable tag" as an unknown 0.0.0 build (no prerelease suffix, so
        // it stays a clean lower bound for comparisons).
        if (version.contains('.')) version else "0.0.0"
    } catch (e: Exception) {
        println("Git version lookup failed: ${e.message}")
        "0.0.0-dev"
    }
}

// The property name MUST match `gradle.properties` (`appVersion=`). Reading
// "version" here was a name mismatch — the override never fired and the build
// always fell through to `git describe`, leaving the version the application
// information module stamps as e.g. `2.2.7-rc3-37-g5763371` instead of the intended `2.2.9`.
val appVersion = providers.gradleProperty("appVersion")
    .getOrElse(getGitVersion(providers))

/**
 * Maintenance entry points for the generated assets. They exist so the scripts do
 * not have to be remembered by path, and they are deliberately not wired into any
 * build: the outputs are committed, and the scripts need fonts installed on the
 * machine that runs them, which no CI runner has.
 */
fun Project.registerAssetTask(name: String, script: String, what: String) =
    tasks.register<Exec>(name) {
        group = "nexira assets"
        description = what
        workingDir = rootDir
        commandLine("python3", script)
        // Exec would otherwise report a missing interpreter as a Gradle internal
        // failure rather than as the missing prerequisite it is.
        isIgnoreExitValue = true
        doLast {
            val code = executionResult.get().exitValue
            if (code != 0) {
                throw GradleException(
                    "$script exited with $code. It needs python3 with fontTools, plus the " +
                        "source fonts installed locally; see the header of the script.",
                )
            }
        }
    }

registerAssetTask(
    "regenerateFonts",
    "tools/fonts/regenerate.py",
    "Re-subsets the bundled CJK face and regenerates the UI face's coverage table",
)
registerAssetTask(
    "regenerateIcons",
    "tools/icons/regenerate.py",
    "Re-subsets the Material Symbols font from tools/icons/icons.txt",
)

// Repositories centralized in settings.gradle.kts (dependencyResolutionManagement
// with FAIL_ON_PROJECT_REPOS). Only version + group are set per-project here.
allprojects {
    version = appVersion
    group = "hivens"
}

subprojects {
    // Android Lint over every module with code: the multiplatform ones, on their Android
    // and desktop targets both, and the plain Kotlin ones. The standalone lint plugin is
    // what runs it on a multiplatform module, and that module's Android target reads
    // its own lint options, so both are set. The app sets its own in android-app.
    pluginManager.withPlugin("com.android.kotlin.multiplatform.library") {
        pluginManager.apply("com.android.lint")
        extensions.configure<Lint> { launcherLint(rootDir) }
        extensions.configure<KotlinMultiplatformExtension> {
            targets.withType<KotlinMultiplatformAndroidLibraryTarget>().configureEach {
                lint { launcherLint(rootDir) }
            }
        }
    }
    // A module that runs on a phone alone. All of them are compiled the same way, so each says its name and what it needs.
    pluginManager.withPlugin("com.android.library") {
        extensions.configure<LibraryExtension> {
            compileSdk { launcherApi(providers) }
            defaultConfig { minSdk = 31 }
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_25
                targetCompatibility = JavaVersion.VERSION_25
            }
            lint { launcherLint(rootDir) }
        }
        extensions.configure<KotlinBaseExtension> { jvmToolchain(25) }
    }
    pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
        pluginManager.apply("com.android.lint")
        extensions.configure<Lint> { launcherLint(rootDir) }
    }
    afterEvaluate {
        if (plugins.hasPlugin("java")) {
            // kotlin("test") carries its own junit-bom, so a module that never
            // names JUnit still pins one -- an older line than the catalog, and
            // one that moves on its own whenever Kotlin is bumped. The platform
            // dependency puts every test classpath on the declared version, which
            // is what lets a JUnit configuration parameter be set build-wide and
            // actually hold. KMP modules have no `java` plugin and declare it in
            // their own test source set instead.
            dependencies.add("testImplementation", dependencies.platform(rootProject.libs.junit.bom))

            configure<JavaPluginExtension> {
                sourceCompatibility = JavaVersion.VERSION_25
                targetCompatibility = JavaVersion.VERSION_25
                // Vendor-loose toolchain pin: any JDK 25 distribution works
                // (Liberica is the project's documented choice and what CI
                // pulls via JAVA_DISTRIBUTION=liberica, but Temurin / Zulu /
                // Microsoft / etc. are all fine locally). Pinning the
                // languageVersion is what makes new contributors with
                // JDK <27 on PATH auto-download a 27 via the
                // foojay-resolver-convention plugin in settings.gradle.kts
                // instead of failing with cryptic "no matching toolchain"
                // errors. Game-side JRE is provisioned separately by
                // JavaManagerService (Liberica) and is independent of this.
                toolchain {
                    languageVersion.set(JavaLanguageVersion.of(25))
                }
            }
        }
        // A multiplatform module with a plain jvm() target runs its tests as jvmTest and
        // has no test task of its own. Every `:module:test` in CI, the docs and the
        // fingers of whoever types one stops working the day a module is converted,
        // so the name is given back. Only where jvmTest exists: a module with another
        // target name keeps what it has instead of getting a task that tests nothing.
        if (tasks.names.contains("jvmTest") && !tasks.names.contains("test")) {
            tasks.register("test") {
                group = "verification"
                description = "Runs the JVM tests of a multiplatform module under the name every module has."
                dependsOn("jvmTest")
            }
        }

        // Kotlin's compilerOptions.jvmTarget defaults to JVM_1_8 if a
        // subproject's build script does not set it. A new module added
        // without explicit kotlin { jvmToolchain(25) } / compilerOptions {
        // jvmTarget = JVM_27 } would silently produce JVM 1.8 bytecode
        // while loading Java 25 classes from dependencies -- an at-runtime
        // LinkageError waiting to happen, invisible until a 9+-only API
        // gets touched. Force-set on every Kotlin/JVM compile task so the
        // bytecode floor always matches the Java target above.
        //
        // Warnings are errors, test sources included. A warning nobody has to act
        // on is one nobody reads: the build had grown eighty-odd of them, and a new
        // one that mattered would have scrolled past with the rest. A warning that
        // is right to keep is answered where it stands, with an opt-in or a
        // suppression that says why, rather than left for the next reader.
        //
        // The Android targets are the exception: they compile to the Java level the
        // game runtime ships at, and the module sets that itself.
        tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile>().configureEach {
            compilerOptions {
                if (!name.contains("Android") && !project.plugins.hasPlugin("com.android.application")) {
                    jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_25)
                }
                allWarningsAsErrors.set(true)
            }
        }
    }

    // ====================================================================
    // AGGRESSIVE BUILD OPTIMIZATIONS
    // ====================================================================
    tasks.withType<JavaCompile>().configureEach {
        options.apply {
            isFork = true
            isIncremental = true

            forkOptions.apply {
                memoryMaximumSize = "2g"
                jvmArgs = listOf(
                    "-XX:+UseParallelGC",
                    "-XX:CICompilerCount=2"
                )
            }

            compilerArgs.addAll(listOf(
                "-parameters"
            ))
        }
    }

    // Stable jar file names. project.version is a `git describe` string that
    // changes almost every commit, so the default `<module>-<version>.jar`
    // name makes build/libs accumulate a new jar per build and never drop the
    // old ones. A classpath that then resolves an older jar loads stale
    // classes: a type added in a later commit reads as NoClassDefFoundError
    // while its older package-mates load fine. Dropping the version from the
    // file name overwrites a single <module>.jar each build. The real version
    // still rides in project.version (Implementation-Version, BuildConfig).
    tasks.withType<Jar>().configureEach {
        archiveVersion.set("")
    }

    tasks.withType<Test>().configureEach {
        // CI wants maximum throughput (free runners, ephemeral); local
        // dev wants the laptop to stay usable while tests run. Detect via
        // the `CI` env var that GH Actions / most CI providers set.
        //
        // providers.environmentVariable() registers the env-var read with
        // the configuration cache, so a flipped CI value invalidates the
        // cache correctly. System.getenv() bypasses that wiring and silently
        // bakes the value into the cache forever on first config-resolve.
        //
        // Local cap of 2 forks x 512MB heap = ~1GB peak -- leaves modern
        // dev machines (8+ cores) plenty of headroom for IDE/browser/etc.
        val cores = Runtime.getRuntime().availableProcessors()
        val isCi = providers.environmentVariable("CI").map { it == "true" }.orElse(false).get()
        maxParallelForks = if (isCi) cores else minOf(2, cores)

        jvmArgs(
            if (isCi) "-Xmx1g" else "-Xmx512m",
            "-XX:+UseParallelGC",
            // skiko / skinema / lib* load native code through java.lang.System::load
            // (Panama downcalls). JDK 24+ warns on restricted native access and a
            // future JDK blocks it outright; grant it up front so test JVMs match
            // the packaged launcher (compose.desktop + packaging jvmArgs already set
            // this). A harmless no-op for the pure-JVM module tests.
            "--enable-native-access=ALL-UNNAMED"
        )

        // Where the launcher keeps its files is found on the class path, and without this a test that reaches it is
        // handed the folder of the person who runs the build.
        environment("NEXIRA_DATA_DIR", temporaryDir.resolve("data").path)

        // One test platform for every module, so a tag means the same in each. An Android application keeps its own.
        if (!plugins.hasPlugin("com.android.application")) useJUnitPlatform()

        // Which tests run: all of them, or one half, which is how CI asks for them. A test that draws through Skia or
        // starts a windowing system carries @Tag("integration"), and everything else is logic. The logic half is
        // given no Skia at all, so a test that draws without saying so fails there by name instead of passing
        // unnoticed in the wrong half. A module may have nothing for a half.
        val half = providers.gradleProperty("nexira.tests").orNull
        if (half != null) {
            require(half == "logic" || half == "integration") { "nexira.tests is 'logic' or 'integration', not '$half'" }
            useJUnitPlatform { if (half == "logic") excludeTags("integration") else includeTags("integration") }
            failOnNoDiscoveredTests.set(false)
            if (half == "logic") systemProperty("skiko.library.path", temporaryDir.resolve("no-skia").absolutePath)
            reports.html.outputLocation.set(layout.buildDirectory.dir("reports/tests/$name-$half"))
            reports.junitXml.outputLocation.set(layout.buildDirectory.dir("test-results/$name-$half"))
        }

        // Per-test bound, so a deadlock names the method instead of only the
        // module. SEPARATE_THREAD is the load-bearing half: the default mode
        // measures a test that already returned, which never fires on a hang.
        // Two minutes is an order of magnitude past the slowest suite here, so
        // reaching it means stuck, not slow.
        systemProperty("junit.jupiter.execution.timeout.default", "2m")
        systemProperty("junit.jupiter.execution.timeout.thread.mode.default", "SEPARATE_THREAD")

        // The themes module reads the system's colour scheme as it starts, which on a desktop asks the
        // session bus or the registry. A test asks nothing of the machine it runs on, and its dark flag
        // does not follow the desktop of whoever runs it: the scheme reads as not readable.
        systemProperty("nexira.systemScheme", "off")

        // Probe switches reach the test worker. Gradle does not forward -D to a
        // forked test JVM, so the invocation the probes document in their own
        // KDoc was true only through the environment-variable half of it, and a
        // probe asked for by system property quietly did not run.
        // systemPropertiesPrefixedBy registers the read with the configuration
        // cache, for the same reason the CI flag above goes through a provider.
        providers.systemPropertiesPrefixedBy("nexira.probe.").get().forEach { (key, value) ->
            systemProperty(key, value)
        }

        // A deadlocked test worker is worse than a failing one: GitHub withholds
        // a job's log until the job ends, so a hang yields no test report and no
        // stack -- just a job sitting on the 6-hour limit while the release
        // behind it waits. Failing here converts that silence into a report.
        // The slowest module stays under 8 minutes even on one starved core.
        timeout.set(Duration.ofMinutes(20))
    }
}

// The app loads the modules and the documents and does nothing else, so it compiles against the kernel and the window
// backend alone: never against a module, a module's API, a kit, or a library a module owns. The old launcher,
// :legacy-app, is not frozen but slowed: it takes no new feature, and it still takes tech debt, the window host and
// repairs to how it looks, at a lower priority than the new app. So its list is what it may depend on today, and a
// dependency is added to it deliberately, with the change that needs it, rather than by whatever a build happens to
// pull in. Nothing depends on either host but the assembly of a distribution, which puts the modules beside it.
// Checked as the build is
// configured, in every configuration, tests included, so no build runs while any of this does not hold.
val appMayDependOn = setOf(":kernel:widget-api", ":kernel:widget-model", ":kernel:services", ":kernel:widget-loader", ":kernel:widget-processor", ":host:client-window", ":ui:ui-layers")
val legacyFrozen = file("apps/legacy-app/frozen-dependencies.txt").readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.toSet()
val hosts = setOf(":app", ":apps:legacy-app")

// The host layer answers one contract each: the windowing system, the window, the surface drawn into, the toolkit, the
// input, the clipboard and the rest. A provider may depend on contracts and on third-party libraries, its own binding
// of SDL included, and never on another provider. That is the line between a module system and a set of directories:
// the launcher's last one had modules reach each other through a single id that handed over thirty-eight concrete
// classes, and nothing in the build said no. Listed by hand, as the other sets here are, so adding a provider is a
// deliberate line rather than whatever a name happens to match.
//
// A module that is NOT in this list may be depended on by any number of providers, and that is the sanctioned answer
// to a thing two of them need and neither owns: a third artifact both depend on. `:sdl-keys` is the first, one table
// of scancodes that the pump reads one way and the input provider the other. It answers no contract, so it is not a
// provider; a copy of it in each would be two tables drifting in silence, which is the failure this whole rule is
// about, one level down. `:host:cursor-compose` is the second, the cursor contract's shapes as the pointer type
// Compose carries, which the look's cursor axis answers with and the Compose toolkit reads back.
val hostProviders = setOf(
    ":host:platform-sdl",
    ":host:window-sdl",
    ":host:draw-target-gl",
    ":host:draw-target-software",
    ":host:toolkit-compose",
    ":host:input-sdl",
    ":host:text-input-sdl",
    ":host:clipboard-sdl",
    ":host:clipboard-android",
    ":host:file-dialog-sdl",
    ":host:cursor-sdl",
    ":host:opener-sdl",
    ":host:opener-android",
    ":host:main-dispatcher",
)
val assemblies = setOf(":apps:android-app", ":apps:andromeda-desktop", ":apps:mottie-desktop")
gradle.projectsEvaluated {
    val broken = sortedMapOf<String, MutableSet<String>>()
    // The root builds nothing: the dependency report only gathers every project into one of its configurations.
    rootProject.subprojects.forEach { from ->
        from.configurations.forEach { configuration ->
            configuration.dependencies.withType<ProjectDependency>().forEach { dependency ->
                val to = dependency.path
                val wrong = when {
                    from.path == ":app" -> to != ":app" && to !in appMayDependOn
                    from.path == ":apps:legacy-app" -> to != ":apps:legacy-app" && to !in legacyFrozen
                    // A provider's own code names contracts alone. Its TESTS may name another provider, because the
                    // only honest check of a window provider is opening a window against a real pump, and a window
                    // opened against a stand-in proves nothing about a window manager.
                    from.path in hostProviders ->
                        to != from.path && to in hostProviders && !configuration.name.contains("test", ignoreCase = true)
                    to in hosts -> from.path != to && from.path !in assemblies
                    else -> false
                }
                if (wrong) broken.getOrPut("${from.path} -> $to") { sortedSetOf() } += configuration.name
            }
        }
    }
    if (broken.isNotEmpty()) {
        throw GradleException(
            "The app depends on the kernel and the window backend alone, the slowed legacy app on what its list names, a " +
                "host provider on contracts and libraries but never on another provider, and only a distribution's " +
                "assembly depends on either host. ${broken.size} dependencies break that:\n" +
                broken.entries.joinToString("\n") { (edge, configurations) -> "  $edge  (${configurations.joinToString()})" },
        )
    }
}

// Every module's test suite, as one task.
//
// It exists so the list of what CI runs lives in the build rather than in YAML. It used to be about a hundred task
// names written out in the pull-request workflow AND again, byte for byte, in the release workflow, with only the
// first of the two guarded: a suite added to one and forgotten in the other was unguarded on the run that gates a tag,
// and that is exactly what happened to the toolkit modules. A list nobody can forget to extend has no such failure.
//
// It also drops a tax on the thing this project does most. Modules here are deliberately many and small, so a cut that
// produces four modules used to cost four lines in two files; now it costs nothing.
//
// The suite is `desktopTest` where a module has one and `test` otherwise: a multiplatform module runs its JVM target's
// tests under the first name, and asking for the wrong one fails the whole run rather than skipping quietly. A module
// with no tests contributes a task Gradle reports as NO-SOURCE, which costs nothing and keeps this free of a list of
// exceptions that would need maintaining for the same reason the task list did.
//
// An Android APPLICATION is left out, and by its plugin rather than by its name, so a second one is left out too. Its
// `test` is a lifecycle task over the debug and release variants, so asking for it builds the whole application:
// measured at 2481 tasks, and it needs an SDK the three-OS job deliberately does not install. Its unit tests run in
// the Android job, which has one. A multiplatform module with an Android target is NOT an application and stays here,
// reached through its `desktopTest`.
//
// A library for a phone alone is left out for the same reason. None has tests, and no job would run them: the first
// one written needs its `testDebugUnitTest` named in the Android job.
//
// buildSrc is not here and cannot be: it is a build of its own and the root build cannot name its tasks.
val moduleTests = tasks.register("moduleTests") {
    group = "verification"
    description = "Runs the JVM test suite of every module, which is what CI runs."
}
// What those suites run on and none of them run: CI builds it first and lets go of the compilers' memory before a test
// starts.
val moduleTestClasses = tasks.register("moduleTestClasses") {
    group = "verification"
    description = "Builds everything moduleTests runs, and runs nothing."
}
gradle.projectsEvaluated {
    val suites = rootProject.subprojects
        .filterNot { it.plugins.hasPlugin("com.android.application") || it.plugins.hasPlugin("com.android.library") }
        .mapNotNull { project -> project.tasks.findByName("desktopTest") ?: project.tasks.findByName("test") }
    moduleTests.configure { dependsOn(suites) }
    // In a multiplatform module the suite is a lifecycle task over the ones that run.
    val running = suites.flatMap { if (it is Test) listOf(it) else it.taskDependencies.getDependencies(it).filterIsInstance<Test>() }
    moduleTestClasses.configure { running.forEach { dependsOn(it.classpath, it.testClassesDirs) } }
}

// ========================================================================
// GRADLE DAEMON OPTIMIZATION
// ========================================================================
gradle.startParameter.apply {
    // Same CI-vs-local split as the per-subproject Test config above --
    // local builds shouldn't pin every CPU every time the daemon spins up.
    // 4 workers is enough to parallelise most subproject compiles without
    // thermal-throttling the laptop. See the Test block above for why
    // providers.environmentVariable beats System.getenv here (config cache
    // wiring).
    val cores = Runtime.getRuntime().availableProcessors()
    val isCi = providers.environmentVariable("CI").map { it == "true" }.orElse(false).get()
    maxWorkerCount = if (isCi) cores else minOf(4, cores)
}

// JNA pin removed alongside dorkbox/SystemTray (replaced by libtray, the
// pure-Panama tray library at github.com/Kitty-Hivens/libtray). The pin
// existed only to satisfy dorkbox's hardcoded JNA version check; libtray
// uses java.lang.foreign and never pulls in net.java.dev.jna. JNA still
// enters the graph transitively via filekit (only on Windows), pinned at
// 5.18.1 in app/build.gradle.kts; no root-level pin needed.
