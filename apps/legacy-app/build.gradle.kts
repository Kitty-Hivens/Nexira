import dev.hivens.android.launcherApi
import dev.hivens.packaging.PackagingExtension
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile
import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.buildconfig)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.android.kmp.library)
    // nexira.packaging: convention plugin from buildSrc/ that owns the
    // jlink + jpackage tasks for distribution builds. Currently registers
    // `:legacy-app:customRuntime` only -- the jpackage path lands in a
    // follow-up commit. Source of truth for jlink flags lives in the
    // `packaging { jlink { ... } }` block below; AppImage shell script
    // consumes the same values via a generated profile fragment (also
    // follow-up).
    id("nexira.packaging")
}

group = "hivens"

// Repositories live in settings.gradle.kts (dependencyResolutionManagement
// with FAIL_ON_PROJECT_REPOS). Adding a `repositories { ... }` block here
// is a build-time error by design -- changes go in one place only.

/**
 * Whether the host links musl rather than glibc, which decides half of the
 * skinema-natives classifier below.
 *
 * The mappings of the running process, not the filesystem: a host can carry
 * both C libraries (Alpine with gcompat, a glibc JVM unpacked onto a musl
 * system), and what matters is the one the JVM that dlopens these libraries
 * actually uses. A glibc marker settles it outright, because under gcompat a
 * glibc process maps musl's loader too (gcompat's ld-linux shim is itself a
 * musl program), so a musl marker on its own would misread exactly the host
 * that motivates reading the mappings.
 *
 * Read directly rather than through providers.fileContents: /proc/self/maps
 * reports a length of zero, which is not the shape a file-contents provider is
 * built to read. The answer is a property of the machine, so a configuration
 * cache entry reused on that machine still holds. ISO-8859-1 because one
 * non-UTF-8 byte in a mapped file name would otherwise fail the decode of the
 * whole file and silently answer glibc.
 */
fun hostIsMusl(): Boolean {
    val maps = runCatching { File("/proc/self/maps").readText(Charsets.ISO_8859_1) }.getOrNull() ?: return false
    var musl = false
    for (line in maps.lineSequence()) {
        // The path is the sixth field and runs to the end of the line: the kernel
        // pads to the column with spaces, does not escape spaces inside the path,
        // and appends " (deleted)" once the file is unlinked.
        val path = line.split(' ', limit = 6).getOrNull(5)?.trimStart()?.removeSuffix(" (deleted)")
        if (path.isNullOrEmpty() || path.startsWith('[')) continue
        val name = path.substringAfterLast('/')
        if (name.startsWith("libgcompat.") || name.startsWith("libc.so.6") || name.startsWith("ld-linux-")) return false
        if (name.startsWith("ld-musl-") || name.startsWith("libc.musl-")) musl = true
    }
    return musl
}

kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin
    // (java-plugin modules only) skips them; set it here so org.gradle.jvm.version
    // matches the JDK 25 leaf modules instead of falling back to the daemon JVM.
    jvmToolchain(25)

    // The host wires the scope tree and the registries, which the widget kernel fences
    // off from modules behind its host marker.
    compilerOptions {
        optIn.add("dev.hivens.services.HostApi")
    }

    jvm("desktop") {
        // Every other module already runs on the platform; this one was still on
        // JUnit 4 purely by KMP default, which left it out of the build-wide
        // per-test timeout (a JUnit 5 configuration parameter). The tests use
        // kotlin.test only, so kotlin("test") just resolves to the junit5 variant.
        testRuns["test"].executionTask.configure { useJUnitPlatform() }
    }
    android {
        namespace = "dev.hivens.ui"
        compileSdk { launcherApi(providers) }
        minSdk = 31
        // Compose resources travel as assets of the Android library, which are only packaged when the library takes part in resource processing.
        androidResources {
            enable = true
        }
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_25)
        }
    }

    sourceSets {
        // What both hosts compile: the screens and the code under them. Anything that
        // names a desktop window, AWT, Skia or a desktop-only library stays in
        // desktopMain, and the Android host supplies its own.
        val jvmSharedMain = create("jvmSharedMain") {
            dependsOn(getByName("commonMain"))
        }
        getByName("desktopMain").dependsOn(jvmSharedMain)
        getByName("androidMain").dependsOn(jvmSharedMain)

        getByName("commonMain") {
            dependencies {
                implementation(libs.compose.runtime)
                implementation(libs.compose.foundation)
                implementation(libs.compose.material3)
                implementation(libs.compose.ui)
                implementation(libs.compose.components.resources)
                implementation(libs.multiplatform.markdown.m3)

                // Coil pulls `org.jetbrains.skiko` transitively at its own
                // version, which can ABI-mismatch with the Skiko that
                // Compose-MP brings in. The exclude removes Coil's copy so
                // Compose-MP stays the single source of truth.
                //
                // Catalog-accessor + configuration-action overload was
                // re-tested 2026-05-17 against Gradle 9.4 + Kotlin
                // Multiplatform 2.3.21 and the DSL still rejects it
                // ("implementation(provider) { ... }" -> "function
                // 'implementation' cannot be applied to these arguments").
                // String coordinates remain the workable shape; the val
                // pair below at least keeps the version pinned through the
                // catalog so a bump in libs.versions.toml propagates here.
                val coilCoord = "io.coil-kt.coil3"
                val coilV     = libs.versions.coil.get()
                implementation("$coilCoord:coil-compose:$coilV")        { exclude(group = "org.jetbrains.skiko") }
                implementation("$coilCoord:coil-network-okhttp:$coilV") { exclude(group = "org.jetbrains.skiko") }
                implementation("$coilCoord:coil-network-cache-control:$coilV") { exclude(group = "org.jetbrains.skiko") }
                implementation(libs.ktor.serialization.json)
            }
        }

        getByName("jvmSharedMain") {
            dependencies {
                // The clipboard is a contract a provider answers, so the shared code names the contract and never SDL.
                api(project(":host:clipboard-api"))
                // Who this application is: the contract every part reads it through, and the module that
                // answers it, which this assembly brings and lists among the modules it is made of.
                implementation(project(":modules:app-information-api"))
                implementation(project(":modules:app-information"))
                implementation(project(":artifacts:transfers"))
                implementation(project(":artifacts:http"))
                implementation(project(":artifacts:pictures"))
                implementation(project(":artifacts:files"))
                implementation(project(":artifacts:read-only-stores"))
                implementation(project(":artifacts:settings-files"))
                implementation(project(":artifacts:clock"))
                implementation(project(":artifacts:redaction"))
                implementation(project(":engine:launch"))
                implementation(project(":artifacts:machine"))
                implementation(project(":engine:client-playback"))
                implementation(project(":engine:client-core"))
                implementation(project(":engine:client-auth"))
                implementation(project(":engine:client-launcher"))
                implementation(project(":kernel:widget-api"))
                implementation(project(":pages:pages-api"))
                implementation(project(":pages:history-api"))
                // The history module, compiled in and brought in by a document that names it.
                implementation(project(":pages:history"))
                // The pages module, the same way: the pages host and the screens it shows.
                implementation(project(":pages:pages"))
                // The editor module, the same way: the resident that arranges a composition.
                implementation(project(":modules:editor"))
                // The launcher's own update, the same way: its API for the widgets that draw it.
                implementation(project(":modules:update-api"))
                implementation(project(":modules:update"))
                implementation(project(":modules:update-sets"))
                // The boot screen, the same way: the API the boot reads it through, and the launcher's own.
                implementation(project(":modules:boot-api"))
                implementation(project(":modules:boot-screen"))
                // Recovery, the same way: the API the launcher reads the surface through, and its own surface.
                implementation(project(":modules:recovery-api"))
                implementation(project(":modules:recovery"))
                // The system's API, which the host answers in part, and the machine's facts as a module.
                implementation(project(":modules:system-api"))
                implementation(project(":modules:system-info"))
                // The console's API, which the host answers, and the running games as a module over the packs.
                implementation(project(":modules:console-api"))
                implementation(project(":modules:console"))
                implementation(project(":modules:sessions-api"))
                // The console view, its window's widget and what a pack's page shows its game's output in.
                implementation(project(":pages:console-page"))
                // The notices drawn with the kit: the stack over the window and the history.
                implementation(project(":modules:notices-nx"))
                // The music players and the small control, over the player the host answers.
                implementation(project(":modules:players"))
                // The news feed for a rail, over the news the host answers.
                implementation(project(":modules:news-feed"))
                // The media module, which plays a video in place and over the window.
                implementation(project(":modules:media"))
                // The screens' page APIs, which the launcher's screens module answers while the pages live here.
                implementation(project(":pages:home-page-api"))
                implementation(project(":pages:library-page-api"))
                implementation(project(":pages:browse-page-api"))
                implementation(project(":pages:profile-page-api"))
                // The player's profile with the sign-in form and its dialogs, which answers its page API. The host's launch code prompt draws its code dialog.
                implementation(project(":pages:profile-page"))
                implementation(project(":engine:client-auth-smartycraft"))
                implementation(project(":modules:smartycraft-api"))
                implementation(project(":modules:wardrobe-api"))
                implementation(project(":modules:wardrobe"))
                implementation(project(":pages:wardrobe-page-api"))
                // The wardrobe of skins with the skins themselves, which answers its page API and shows the profile the player's skin.
                implementation(project(":pages:wardrobe-page"))
                implementation(project(":pages:settings-page-api"))
                // The launcher's settings with their sections, which answers its page API.
                implementation(project(":pages:settings-page"))
                implementation(project(":pages:theme-picker-page-api"))
                // The theme picker's page, the frame its screen is drawn in, which answers its page API.
                implementation(project(":pages:theme-picker-page"))
                // The parts the pages of packs share, which the home widgets and the catalogue draw with too.
                implementation(project(":pages:pack-ui-kit"))
                // The home page with the widgets it is made of, which answers its page API.
                implementation(project(":pages:home-page"))
                // The library of the player's packs, which answers its page API.
                implementation(project(":pages:library-page"))
                // The builds of a pack, which answer their page API.
                implementation(project(":pages:pack-versions-page"))
                // A pack's page, which answers its page API. The launcher draws it in its screen, with the window's video and selection.
                implementation(project(":pages:pack-page"))
                // The rich text a description is written in, which the catalogue draws its pages' bodies with.
                implementation(project(":ui:markup-compose"))
                // The parts the pages of content share: a loader's mark, an age, a gallery, a picture loaded ahead.
                implementation(project(":pages:content-kit"))
                // The parts the catalogue's pages share, and the blocks the right rail describes a project with.
                implementation(project(":pages:catalogue-kit"))
                // The catalogue's browse, which answers its page API.
                implementation(project(":pages:browse-page"))
                // A catalogue pack's page, which answers its page API. The launcher draws it in its screen, with the window's video.
                implementation(project(":pages:catalogue-pack-page"))
                // A project's page, which answers its page API.
                implementation(project(":pages:project-page"))
                // One build of a project as a page, which answers its page API.
                implementation(project(":pages:project-build-page"))
                implementation(project(":pages:about-page-api"))
                // The page about the launcher, its frame and the cards that read only public keys, which answers its page API.
                implementation(project(":pages:about-page"))
                implementation(project(":pages:background-page-api"))
                // The appearance page, its islands and the wallpaper's controls, which answers its page API.
                implementation(project(":pages:background-page"))
                implementation(project(":pages:pack-page-api"))
                implementation(project(":pages:pack-versions-page-api"))
                implementation(project(":pages:catalogue-pack-page-api"))
                implementation(project(":pages:project-page-api"))
                implementation(project(":pages:project-build-page-api"))
                implementation(project(":modules:sessions"))
                // The containers a document lays its widgets out with.
                implementation(project(":modules:layout-containers"))
                // The decor a person places, the particle field.
                implementation(project(":modules:decor"))
                // What the document binds the person's keys, buttons and the system's back to.
                implementation(project(":modules:input-bindings"))
                // The running games' strip a title bar carries.
                implementation(project(":modules:sessions-strip"))
                // The network's and the news' APIs, which the host answers.
                implementation(project(":modules:net-api"))
                implementation(project(":modules:news-api"))
                // The wallpaper's API, which the host answers.
                implementation(project(":modules:background-api"))
                // Reached by reflection, never named in code, and on the class path only when the build asks for
                // it: kotlinx-coroutines-debug instruments every coroutine in the process. See StallProbe.
                if (providers.gradleProperty("coroutineProbe").isPresent) {
                    implementation(libs.kotlinx.coroutines.debug)
                }
                // The backgrounds that take the modules' background sources.
                implementation(project(":modules:backgrounds"))
                // The new interface: the places a navigation leads to and the sky that leads to them.
                implementation(project(":modules:places"))
                implementation(project(":modules:sky"))
                implementation(project(":modules:packs-place"))
                // The notices' and the activity's APIs, which the host answers.
                implementation(project(":modules:notices-api"))
                implementation(project(":modules:activity-api"))
                // The packs module: its API is what the built-in widgets read, and the
                // module itself is compiled in and handed to the host as a CompiledModule.
                implementation(project(":modules:packs-api"))
                implementation(project(":modules:packs"))
                // The accounts module, the same way: its API for the built-in widgets, the
                // module compiled in.
                implementation(project(":modules:accounts-api"))
                implementation(project(":modules:accounts"))
                // The catalogue module, the same way.
                implementation(project(":modules:catalogue-api"))
                implementation(project(":modules:catalogue"))
                // The catalogue's two sources, compiled in. Nothing compiles against them:
                // the catalogue takes their contributions.
                implementation(project(":modules:source-mirror"))
                implementation(project(":modules:source-modrinth"))
                // The mod loaders, compiled in the same way: the launch takes their contributions.
                implementation(project(":loaders:forge"))
                implementation(project(":loaders:fabric"))
                implementation(project(":loaders:cleanroom"))
                implementation(project(":loaders:lwjgl3ify"))
                implementation(project(":loaders:liteloader"))
                // The language module and the themes module, the same way: their APIs for the
                // shell and the built-in widgets, the modules compiled in. The window the
                // launcher boots in asks them for its words and its theme before the host is up,
                // through what every module compiled in may answer then, and the host names
                // nothing of either but their CompiledModule.
                implementation(project(":modules:i18n-api"))
                implementation(project(":modules:i18n"))
                implementation(project(":look:colour-nx-api"))
                implementation(project(":look:colour-nx"))
                // The look manager, the same way: its API for the one key the shell reads the
                // look through, the module compiled in.
                implementation(project(":look:manager-api"))
                implementation(project(":look:manager"))
                // The axes of the look and the packs that ship, compiled in for the manager to
                // take whether a document names them or not. The shell compiles against none of
                // them beyond listing their CompiledModule.
                implementation(project(":look:colour-api"))
                implementation(project(":look:colour"))
                implementation(project(":look:motion-api"))
                implementation(project(":look:motion"))
                implementation(project(":look:shape-api"))
                implementation(project(":look:shape"))
                implementation(project(":look:stroke-api"))
                implementation(project(":look:stroke"))
                implementation(project(":look:surface-api"))
                implementation(project(":look:surface"))
                implementation(project(":look:timing-api"))
                implementation(project(":look:timing"))
                implementation(project(":look:feedback-api"))
                implementation(project(":look:feedback"))
                implementation(project(":look:type-api"))
                implementation(project(":look:type"))
                implementation(project(":look:icon-api"))
                implementation(project(":look:icon"))
                implementation(project(":look:cursor-api"))
                implementation(project(":look:cursor"))
                implementation(project(":look:packs"))
                // The nx motion, shape, stroke, surface, timing, feedback and type providers, compiled in like the
                // colour one.
                implementation(project(":look:motion-nx"))
                implementation(project(":look:shape-nx"))
                implementation(project(":look:stroke-nx"))
                implementation(project(":look:surface-nx"))
                implementation(project(":look:timing-nx"))
                implementation(project(":look:feedback-nx"))
                implementation(project(":look:type-nx"))
                // The Google icon provider, compiled in the same way.
                implementation(project(":look:icon-google-rounded"))
                implementation(project(":look:cursor-system"))
                implementation(project(":look:cursor-nx"))
                // The sound axis, and its pixel provider for a look that names it. The default pack names none.
                implementation(project(":look:sound-api"))
                implementation(project(":look:sound"))
                implementation(project(":look:sound-pixel"))
                // The nx providers' controls, compiled in like the providers: the shell names
                // nothing of them beyond their CompiledModule, and draws their widgets by kind.
                implementation(project(":look:colour-nx-controls"))
                implementation(project(":look:motion-nx-controls"))
                implementation(project(":ui:nx-ui"))
                implementation(project(":ui:ui-layers"))
                implementation(project(":engine:client-i18n"))
                implementation(project(":engine:client-render3d"))

                implementation(libs.filekit.core)
                implementation(libs.filekit.dialogs.compose)
                implementation(libs.ktor.client.core)
                // Material You colour science -- wallpaper-seeded palette engine.
                implementation(libs.material.color.utilities)
            }
        }

        getByName("androidMain") {
            dependencies {
                implementation(libs.androidx.activity.compose)
                implementation(libs.skinema.compose)
            }
            // A SmartyCraft-bound pack joins through the authlib-redirect agent on a phone too, see the agent block below
            resources.srcDir(layout.buildDirectory.dir("generated/authlibAgent"))
        }

        val desktopMain = getByName("desktopMain") {
            dependencies {
                implementation(compose.desktop.currentOs)

                implementation(project(":engine:client-tray"))
                implementation(project(":modules:app-instance"))
                implementation(project(":host:client-window"))

                // The host, named the way an assembly names it: every provider this launcher wants, and nothing
                // naming it back. The launcher draws through its own window on every desktop now, so the toolkit's
                // windows, its event thread and the XWayland path under them are gone.
                implementation(project(":host:app-windows"))
                implementation(project(":host:platform-sdl"))
                implementation(project(":host:window-sdl"))
                implementation(project(":host:draw-target-gl"))
                implementation(project(":host:draw-target-software"))
                implementation(project(":host:toolkit-compose"))
                implementation(project(":host:text-input-sdl"))
                // What is held down as the launcher starts, for the gesture that boots into recovery.
                implementation(project(":host:input-api"))
                implementation(project(":host:input-sdl"))
                implementation(project(":host:file-dialog-sdl"))
                implementation(project(":host:cursor-sdl"))
                implementation(project(":host:clipboard-sdl"))
                implementation(project(":host:opener-api"))
                implementation(project(":host:opener-sdl"))

                // SVG for pack descriptions, which are full of shields.io badges. The contract and the
                // renderer that answers it: the launcher names neither a renderer nor a drawing library here,
                // and an assembly that leaves the provider out simply draws no vector pictures.
                //
                // Deliberately NOT coil-svg, and deliberately not Skia's own SVG module either: that one draws
                // shapes and no text, because skiko hands it no font manager, which is measured and written on
                // the vector API. Animation is elsewhere again: coil-gif is Android-only and does not resolve
                // here, so moving images go through skinema below.
                implementation(project(":modules:vector-api"))
                runtimeOnly(project(":modules:vector-resvg"))
                implementation(libs.kotlinx.coroutines.swing)
                implementation(libs.logback.classic)
                // libtray now enters transitively via :client-tray; only
                // libnotify (SystemNotifier) is consumed directly here.
                implementation(libs.libnotify)
                // The media session the desktop sees: media keys, and the panel widget
                // that shows what is playing. D-Bus only, so it neither opens a device
                // nor argues with skinema over one. Ships no natives: it binds the
                // libdbus already on the machine, and says so and stands down where
                // there is none.
                implementation(libs.libsound.core)
                implementation(libs.libsound.session)
                // Where decoded sound leaves, as a contract the host reads like any
                // other module's and a provider the assembly names. The host owns
                // neither: it used to declare both, which is why a module could not
                // reach the output and video fell back to a JavaSound line.
                implementation(project(":host:audio-api"))
                implementation(project(":host:audio-libsound"))
                // Where the files are, and the desktop's answer to it.
                implementation(project(":modules:app-files-api"))
                implementation(project(":modules:app-files"))
                // Video / animated-image backgrounds (dev.hivens.ui.background): FFmpeg via
                // Panama. skinema-compose brings -core + -skiko; the decode natives are
                // per-platform classifier jars, unpacked to a per-user cache on first use.
                // Each distributable is packaged on its own-OS runner (jpackage and
                // packageReleaseUberJarForCurrentOS are host-only), so ship ONLY the host
                // classifier -- bundling every classifier put ~35 MB of other-platform natives
                // into every package (the Linux AppImage was carrying the Windows + both macOS
                // libraries). providers.systemProperty keeps the read config-cache-correct.
                //
                // The `decode` tier, not `core`: GPU decode (HwAccel.AUTO, what a 4K wallpaper
                // rides on) and the h264_vaapi encoder BackgroundOptimizer transcodes with are
                // both absent from core, and `full` adds only the GPL software encoders. One
                // tier per platform on the classpath: the natives resource tree is keyed by
                // platform alone, so two tiers of one platform is undefined.
                implementation(libs.skinema.compose)
                implementation(libs.skinema.skiko)
                val hostOs = providers.systemProperty("os.name").get().lowercase()
                val hostArch = providers.systemProperty("os.arch").get().lowercase()
                val hostArm64 = hostArch == "aarch64" || hostArch == "arm64"
                // Null where there is no bundle to ship, which from 0.10.0 is the Intel mac:
                // macos-x64 is no longer built or published, because it cross-compiled on an
                // arm mac and an arm JVM cannot load x86_64 dylibs, so it was the one bundle
                // nobody could load to check it. Such a host takes the route of any machine
                // with no bundle on the classpath, which is the system's own FFmpeg through
                // the loader's last fallback, and Homebrew on Intel installs into
                // /usr/local/lib where dyld already looks. Naming the classifier anyway
                // would fail resolution rather than fall back.
                val skinemaNativeClassifier: String? = when {
                    // Linux splits by C library as well as by architecture, so the key is the
                    // one skinema's own loader computes (dev.hivens.skinema.libav
                    // .nativesPlatform) rather than os.name + os.arch. Handing a musl host the
                    // glibc bundle is not a load error: the loader looks for a linux-musl tree,
                    // finds none, and falls through to the system libraries as though no natives
                    // had been shipped at all.
                    hostOs.contains("linux")   -> {
                        val libc = if (hostIsMusl()) "linux-musl" else "linux"
                        if (hostArm64) "decode-$libc-arm64" else "decode-$libc-x64"
                    }
                    hostOs.contains("windows") -> if (hostArm64) "decode-windows-arm64" else "decode-windows-x64"
                    hostOs.contains("mac") || hostOs.contains("darwin") ->
                        if (hostArm64) "decode-macos-arm64" else null
                    else -> error("skinema-natives: no decode classifier for host OS '$hostOs' (arch '$hostArch')")
                }
                if (skinemaNativeClassifier != null) {
                    runtimeOnly("dev.hivens:skinema-natives:${libs.versions.skinemaNatives.get()}:$skinemaNativeClassifier")
                }
            }
        }

        // The agent jars ship as OPAQUE resources under /runtime/, NOT compile
        // dependencies: an agent jar carries its own Premain-Class manifest and must
        // stay a self-contained jar, not be merged into the app classpath.
        // AgentExtractor reads /runtime/profiler-agent.jar (heap sampling) and
        // /runtime/authlib-agent.jar
        // (SC-bound auth redirect) at runtime. The bundle* tasks (below) fill these
        // generated dirs; every *ProcessResources task depends on them.
        desktopMain.resources.srcDir(layout.buildDirectory.dir("generated/profilerAgent"))
        desktopMain.resources.srcDir(layout.buildDirectory.dir("generated/authlibAgent"))

        // First UI-side test source set. Compose-MP auto-creates the
        // task `desktopTest`; explicit source-set wiring lets the
        // module declare kotlin-test + coroutines-test deps and pull
        // in fakes from sibling modules.
        getByName("desktopTest") {
            dependencies {
                implementation(project(":engine:client-auth-offline"))
                // What the tests draw with where no look is around.
                implementation(project(":ui:nx-ui-testing"))
                // The root applies this to every `java` module; a KMP module has
                // no such plugin, so it pins the same JUnit here -- otherwise the
                // one kotlin("test") brings along wins and this module drifts off
                // the version the rest of the build declares.
                implementation(project.dependencies.platform(libs.junit.bom))
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
                // On trial for relative placement: the density test runs before it reaches the product.
                implementation(libs.constraintlayout.compose.multiplatform)
                // The teardown that stops a test's coroutines before its folder is deleted.
                implementation(project(":engine:client-core-testing"))
            }
        }
    }
}

// KSP must be wired against the per-target source set on a Kotlin
// Multiplatform project; `ksp(project(...))` alone (the JVM shape) is
// silently ignored. The "kspDesktop" configuration is created by the
// KSP plugin once the jvm("desktop") target above is configured -- one
// configuration per target compilation, not per source set.
dependencies {
    add("kspDesktop", project(":kernel:widget-processor"))
    // The same processor on the Android target: each target gets the registry of the
    // widgets it compiles, so a widget that only exists on the desktop is simply absent.
    add("kspAndroid", project(":kernel:widget-processor"))
    // Widget modules arrive from the user's widgets directory at boot, not from
    // this build. The loader is what finds them.
    add("desktopMainImplementation", project(":kernel:widget-loader"))
}

// When the last commit was made, in Unix epoch millis (`git log -1 --format=%ct
// HEAD * 1000`). System.currentTimeMillis() would freeze in Gradle config
// cache; the git timestamp invalidates only when the commit graph changes,
// which is the right invalidation shape.
val gitCommitTimeMillis: Long = runCatching {
    providers.exec {
        commandLine("git", "log", "-1", "--format=%ct", "HEAD")
    }.standardOutput.asText.get().trim().toLong() * 1000L
}.getOrElse { System.currentTimeMillis() }

buildConfig {
    packageName("dev.hivens.ui")
    buildConfigField("String", "COMPOSE_VERSION", "\"${libs.versions.compose.get()}\"")
    buildConfigField("String", "KTOR_VERSION",    "\"${libs.versions.ktor.get()}\"")
    buildConfigField("String", "COIL_VERSION",    "\"${libs.versions.coil.get()}\"")
    buildConfigField("String", "SKIKO_VERSION",   "\"${libs.versions.skiko.get()}\"")
    // Taken from the catalogue and not from KotlinVersion.CURRENT, which the launcher used to show. That constant
    // carries a major, a minor and a patch and nothing else, so every release candidate reported itself as the
    // final release: the page said 2.5.0 while the build was on 2.5.0-RC2.
    buildConfigField("String", "KOTLIN_VERSION",  "\"${libs.versions.kotlin.get()}\"")
}

// As a file and not as a constant in a class: it is another one after every commit, and as a constant it had this whole
// project compiled again for one line of the about page.
abstract class StampCommitTime : DefaultTask() {
    @get:Input
    abstract val millis: Property<Long>

    @get:OutputDirectory
    abstract val into: DirectoryProperty

    @TaskAction
    fun stamp() = into.file("dev/hivens/ui/commit-time.txt").get().asFile.run { parentFile.mkdirs(); writeText(millis.get().toString()) }
}

val stampCommitTime = tasks.register<StampCommitTime>("stampCommitTime") {
    millis = gitCommitTimeMillis
    into = layout.buildDirectory.dir("generated/commit-time")
}
kotlin.sourceSets.named("jvmSharedMain") { resources.srcDir(stampCommitTime) }

// ── The launcher's JVM launch profile ───────────────────────────────────────
// One list for every way the launcher is started: the dev run (compose block
// below), the jpackage launchers on Windows and macOS (packaging.jvmArgs) and the
// Linux AppImage's AppRun (packaging.appImageJvmArgs, read by
// scripts/build-appimage.sh through the generated profile). It was typed out in
// all three and the AppImage copy had already lost four flags. What differs by
// platform is a named delta below, with its reason, and nothing else.
val launcherJvmBase = listOf(
    // Xodus (the registry + disk caches) reflects into
    // sun.nio.ch.FileChannelImpl.setUninterruptible() to keep its DB file channels
    // from being closed when a thread doing store IO is interrupted (a cancelled
    // coroutine). Without this it falls back to interruptible channels, where an
    // interrupt mid-write can corrupt the environment.
    "--add-opens=java.base/sun.nio.ch=ALL-UNNAMED",
    // libtray's Panama bindings, the macOS keyring and Linux libsecret.
    "--enable-native-access=ALL-UNNAMED",

    // The launcher has no AWT window and asks AWT for nothing with a screen behind it. Left to itself it starts all
    // the same, the first time Compose puts something on its event thread: an X11 connection and a thread of its own
    // on Linux, and on macOS a second owner of the one thread SDL has to have, where the window then never draws.
    "-Djava.awt.headless=true",

    "-XX:+UseG1GC",
    "-XX:+UseStringDeduplication",
    "-XX:+OptimizeStringConcat",
    "-XX:+UseCompressedOops",
    // No JIT-level lock: launcher sessions are long-running (downloads, a game
    // launch, the tray), so C2 pays for itself and a C1-only cap is not here.

    // Committed heap follows the live set down after a real GC: G1 does not
    // uncommit below the floor, so the floor stays low.
    "-XX:MinHeapFreeRatio=10",
    "-XX:MaxMetaspaceSize=256m",
    "-XX:ReservedCodeCacheSize=128m",
)

// macOS alone, and the launcher does not start there without it. The system lets only the thread the process started
// on touch a window, and the java launcher runs main on another unless it is told not to: SDL then finds no video
// device at all.
val macFirstThread: List<String> =
    if (System.getProperty("os.name").orEmpty().startsWith("Mac", ignoreCase = true)) listOf("-XstartOnFirstThread") else emptyList()

// Windows, macOS and the dev run: a capped heap. A boot measured a 44 MB live set
// after a full GC with 133 MB committed when Xms was the floor, so the floor is low
// and the ceiling is the cap. No periodic idle GC here: the only form that
// uncommitted on an idle launcher in that measurement was a stop-the-world one, and
// its pause froze the audio-feed thread every interval.
val cappedHeap = listOf(
    "-Xms64m",
    "-Xmx512m",
    "-XX:MaxHeapFreeRatio=30",
)

// The Linux AppImage: no cap, and the idle give-back set instead. The default
// ceiling (a quarter of RAM) suits a GUI that spikes on skins, 3D and backgrounds
// better than a hard 512m. A G1 collection every 5 s without one plus a 25%
// free-space target hands committed heap back: measured on an idle 2.4.0 session,
// committed heap went from 260 MB to 65 MB and RSS from 611 MB to 375 MB with time
// to first frame unchanged. InvokesConcurrent is passed rather than assumed: it
// defaulted to false when periodic collection was introduced, and the difference is
// a 2 ms young pause against a full stop of the world every interval. Measured
// beside the other platforms' note above, the two disagree about the periodic
// collection; this is the one place both are written down. TrimNativeHeapInterval
// hands what the JVM freed through malloc back every ten seconds (RSS 370 to 344 MB
// on an idle home screen).
//
// Every 5 s and not every 15: G1 gives heap back only at the end of a marking, and of
// the periodic collections one in three starts a marking. The heap takes 80 to 110 MB
// more than it needs while the launcher starts, and kept it for up to a minute.
val appImageHeap = listOf(
    "-XX:MaxHeapFreeRatio=25",
    "-XX:G1PeriodicGCInterval=5000",
    "-XX:+G1PeriodicGCInvokesConcurrent",
    "-XX:TrimNativeHeapInterval=10000",
)

// The version as a package may carry it: digits and dots alone. macOS refuses one that begins with zero, which is
// what a build without a tag has, so there it goes out as 1.0.0. The launcher itself still says what it was built from.
val packageNumber: String = run {
    val onMac = System.getProperty("os.name").orEmpty().startsWith("Mac", ignoreCase = true)
    val number = project.version.toString().removePrefix("v").substringBefore("-")
    if (number.matches(Regex(if (onMac) "[1-9]\\d*\\.\\d+.*" else "\\d+\\.\\d+.*"))) number else "1.0.0"
}

compose.desktop {
    application {
        mainClass = "dev.hivens.ui.MainKt"

        nativeDistributions {
            targetFormats(
                // Windows: distributable dir is fed into Inno Setup (setup.iss).
                // MSI removed — replaced by Inno Setup EXE (issue #51).
                TargetFormat.Exe,

                // Linux: AppImage assembled manually in CI to embed a bundled JRE
                // and inject .desktop / AppStream metainfo (issue #53).
                // DEB and RPM removed.

                // macOS: unchanged.
                TargetFormat.Dmg
            )

            // No shrinker. ProGuard is gone: its reflection tax was a string of
            // release-only crashes (JMX MBeans, ServiceLoader providers, Panama
            // upcall stubs), each bought off with a per-lib keep rule, for ~4 MB
            // off the final AppImage -- measured. We do not obfuscate (GPL, and
            // readable stack traces beat hidden names), so shrinking bought only
            // size, and that size is better spent by storing the uber jar
            // uncompressed for the outer compressor (see the post-process below).
            buildTypes.release.proguard {
                isEnabled.set(false)
            }

            packageName = "Nexira"

            // jpackage expects a strictly numeric VersionInfoVersion: MAJOR.MINOR
            // [.BUILD[.REVISION]], digits only, no pre-release suffix. Our git
            // tags follow `v<semver>[-<suffix>]` convention (e.g. `v2.4.0-rc1`,
            // `v2.4.0`), so:
            //   1. Strip the leading "v" if present (tag invocation forces it,
            //      manual -PappVersion overrides may or may not).
            //   2. Drop everything from the first "-" (rc / beta / dirty suffix).
            //   3. Sanity check what is left actually matches digits-and-dots; if
            //      not, fall back to "1.0.0" so packaging doesn't fail loud on a
            //      cosmetically broken version override.
            // The same normalization runs in setup.iss for Windows installer
            // VersionInfoVersion -- both must agree, otherwise upgrade detection
            // breaks.
            packageVersion = packageNumber
            description = "Nexira v${project.version} (unofficial)"
            copyright = "© 2026 Hivens"
            vendor = "Hivens"

            // ====================================================================
            // CUSTOM MINIMAL JRE
            // ====================================================================
            // Modules verified used via bytecode scan over the uber jar
            // (every `java/sql/`, `java/net/http/`, `javax/naming/` reference
            // counted across all 31k bundled classes). The three modules
            // removed in this trim:
            //   - java.sql      0 references in the bundle
            //   - java.naming   only ch.qos.logback.* code paths (SMTP
            //                   appender, <insertFromJNDI>, servlet
            //                   container integration) -- none of which our
            //                   logback.xml exercises
            //   - java.net.http 0 references (Ktor is configured with the
            //                   OkHttp engine; java HttpClient unused)
            // java.prefs stays even though we don't use it directly, because
            // java.desktop already requires it transitively -- listing it
            // explicitly is redundant but documents intent.
            modules(
                "java.base",
                "java.desktop",
                "java.logging",
                "java.management",
                // jdk.management carries com.sun.management.OperatingSystemMXBean, which
                // SystemMemory reflects into for host RAM (Automatic heap sizing). Without it
                // the bean lacks getTotalMemorySize/getTotalPhysicalMemorySize and RAM silently
                // falls back to a wrong 16 GB -- unlike the loud NoClassDefFound a missing
                // jdk.security.auth throws. Keep both module lists in sync.
                "jdk.management",
                "java.prefs",
                "jdk.crypto.ec",
                // jdk.security.auth: provides com.sun.security.auth.module.UnixSystem,
                // which FileKit's Linux dialog backend dlopens for user/group lookup
                // when resolving xdg-desktop-portal session context. Without it the
                // first FilePicker call on Linux crashes with NoClassDefFoundError
                // for UnixSystem -- reported on 2.3.2 via the AdvancedSection
                // openDirectoryPicker after the silent-swallow fix in PR 231 made
                // the underlying exception visible. Module is small (~30 KB);
                // adding it is cheaper than hand-wrapping the Linux backend.
                "jdk.security.auth",
                "jdk.unsupported",
                "jdk.zipfs",
                // Extended charsets (Shift_JIS, GBK, and the rest) for the tag
                // mojibake repair in TrackInfo: legacy ID3 tags are often a CJK
                // encoding mislabelled as Latin-1, and re-decoding needs these tables.
                "jdk.charsets"
            )

            windows {
                upgradeUuid = "30571060-3129-4503-b09e-716912389146"
                menuGroup = "Nexira"
                shortcut = true
                dirChooser = true
                iconFile.set(rootProject.file("resources/icons/icon.ico"))

                // perUserInstall removed — Inno Setup handles privilege escalation
                // via PrivilegesRequired=lowest in setup.iss
                console = false
            }

            // No `linux { ... }` block: DEB/RPM are not shipped, and AppImage is
            // assembled in CI from `resources/icons/`. The Compose Linux package
            // task is not invoked, so its iconFile is dead weight.

            macOS {
                // Reverse-DNS of the hivens.dev apex (was com.hivens.* by
                // accident in earlier versions -- domain is hivens.dev, so
                // the leftmost component must be `dev`).
                bundleID = "dev.hivens.nexira"
                dockName = "Nexira"
                // Without iconFile, jpackage falls back to the default
                // Compose/Kotlin "K + folder" placeholder. Regenerate via
                // `png2icns` (libicns package) from the same source PNGs
                // we use for Linux/Windows — see scripts/regenerate-icons.sh.
                iconFile.set(rootProject.file("resources/icons/icon.icns"))
            }
        }

        // The launch profile, from the shared list above; see launcherJvmBase.
        jvmArgs(
            *(launcherJvmBase + macFirstThread + cappedHeap).toTypedArray(),

            // Boot-threshold dev knob: `-PnexiraBootSlowMs=N` stretches each
            // boot phase by N ms (dev.hivens.ui.Main) so the threshold screen can
            // be inspected on a warm machine where real boot is sub-second.
            *(providers.gradleProperty("nexiraBootSlowMs").orNull
                ?.let { arrayOf("-Dnexira.boot.slowMs=$it") }
                ?: emptyArray()),

            // Which standard document a run starts from where the data directory has no document of its own:
            // `-PnexiraInterface=sky` for the new interface over the village while it is being built.
            *(providers.gradleProperty("nexiraInterface").orNull
                ?.let { arrayOf("-Dnexira.interface=$it") }
                ?: emptyArray()),

            // A flight recording of the run, for a stall that only happens in the real launcher:
            // `-PnexiraRecord` writes build/nexira.jfr, `-PnexiraRecord=<path>` writes where it is
            // told. It records from the first frame, so the first of anything in a session is in
            // it, and it is written as the launcher closes rather than after a guessed window.
            // Read it with `jfr summary` and `jfr print --events jdk.ExecutionSample`.
            *(providers.gradleProperty("nexiraRecord").orNull
                ?.let {
                    val file = it.ifBlank { rootProject.layout.buildDirectory.file("nexira.jfr").get().asFile.path }
                    arrayOf(
                        "-XX:StartFlightRecording=settings=profile,filename=$file,dumponexit=true",
                        "-XX:FlightRecorderOptions=stackdepth=192",
                    )
                }
                ?: emptyArray())
        )
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "dev.hivens.ui.generated.resources"
    generateResClass = always
}

// Nexira's distribution-build profile. The gradle `customRuntime` and
// `customJpackageImage` tasks consume it directly, and scripts/build-appimage.sh
// reads it through the profile `emitAppImageProfile` writes.
packaging {
    appName.set("Nexira")
    mainClass.set("dev.hivens.ui.MainKt")

    // jpackage's `--app-version` is strict-digits (MAJOR.MINOR[.BUILD[.REVISION]],
    // no pre-release suffix). The compose block above takes the same number, so
    // the two paths agree on what version string lands in the produced binary.
    appVersion.set(packageNumber)

    modules.set(listOf(
        "java.base",
        "java.desktop",
        "java.logging",
        "java.management",
        // jdk.management: see the matching note in the compose block above. SystemMemory's
        // RAM read needs com.sun.management's OperatingSystemMXBean; its absence is a silent
        // 16 GB fallback (mis-sizing the Automatic heap), not a crash. verifyRuntimeModules guards it.
        "jdk.management",
        "java.prefs",
        "jdk.crypto.ec",
        // See the matching note in the compose.desktop.application block
        // above for why jdk.security.auth is required (FileKit Linux
        // dialog backend dlopens UnixSystem; absence -> NoClassDefFound
        // on first FilePicker call). This is the authoritative list
        // since the customJpackageImage migration; keep it in sync with
        // the legacy compose block until that block goes away.
        "jdk.security.auth",
        "jdk.unsupported",
        "jdk.zipfs",
        // Extended charsets for the tag mojibake repair (see the compose block).
        "jdk.charsets",
        "jdk.localedata",
        // jdk.jfr: Flight Recorder. Without it the packaged build refuses to
        // start under -XX:StartFlightRecording ("Module jdk.jfr not found"),
        // so the one profiler that ships with the JDK cannot be pointed at the
        // artifact users actually run -- a performance report against a
        // distributable had to be reconstructed from jcmd stack sampling. The
        // module is inert unless a recording is asked for.
        "jdk.jfr",
    ))

    // The jpackage launchers (Windows, macOS): the shared profile with a capped
    // heap. See launcherJvmBase. Its module-system entries (--add-opens /
    // --enable-native-access) are read a second time by the packaging plugin,
    // which dumps the base CDS archive under exactly them.
    jvmArgs.set(buildList {
        addAll(launcherJvmBase + macFirstThread + cappedHeap)
        // Windows: the class-data archive lives next to the app. The Inno installer
        // is per-user (PrivilegesRequired=lowest, {localappdata}\Nexira\Programs), so
        // $APPDIR -- expanded by the jpackage launcher at run time -- is writable.
        // The JVM writes the archive on the first clean exit, so nothing ships in the
        // installer and CI gains no training step. It does not, however, rewrite an
        // archive that a new jar made stale -- setup.iss deletes the old one on
        // install for that. The Linux equivalent lives in scripts/build-appimage.sh.
        //
        // macOS is deliberately excluded: a bundle in /Applications is not
        // user-writable, so it needs a launcher that can point the archive at the
        // per-user data dir. Elevating a Windows install to Program Files lands in
        // the same spot -- the JVM then just warns and runs without sharing.
        //
        // Host-OS conditional is sound because CI builds each platform on its own
        // native runner (no cross-building).
        if (System.getProperty("os.name").orEmpty().startsWith("Windows", ignoreCase = true)) {
            add("-XX:+AutoCreateSharedArchive")
            add($$"-XX:SharedArchiveFile=$APPDIR/app.jsa")
        }
    })

    // The Linux AppImage's AppRun: the shared profile with the measured idle
    // give-back set in place of the cap. Its class-data archive lives in the user
    // data dir and is named by scripts/build-appimage.sh, since the image is
    // mounted read-only.
    appImageJvmArgs.set(launcherJvmBase + appImageHeap)

    // A set an update installed in the data dir: the profile the platform's own
    // package starts with, and the class-data archive beside the set's files,
    // which the user can write on every platform. The archive is the set's own,
    // so a new set starts a new one and an old one goes with its set.
    setJvmArgs.set(buildList {
        addAll(launcherJvmBase + macFirstThread)
        addAll(if (System.getProperty("os.name").orEmpty().startsWith("Linux", ignoreCase = true)) appImageHeap else cappedHeap)
        add("-XX:+AutoCreateSharedArchive")
        add($$"-XX:SharedArchiveFile=$SETDIR/../app.jsa")
    })

    windowsIcon.set(rootProject.file("resources/icons/icon.ico"))
    macosIcon.set(rootProject.file("resources/icons/icon.icns"))
    macosPackageIdentifier.set("dev.hivens.nexira")

    jlink {
        // compress unset: inner zip-9 leaves outer compressors less to work
        // with. Measured locally on a 2.2.16 customJpackageImage: dropping
        // zip-9 cut squashfs-zstd-22 output by 8 MB (AppImage path) and
        // xz -9e output by 13 MB (Inno Setup LZMA2/ultra64 proxy).
        vmKind.set("server")
        includeLocales.set("en,ru,de,ja")
        // stripDebug / noHeaderFiles / noManPages default to true via
        // PackagingPlugin's conventions -- omitted intentionally.
    }
}

// Guard the one jlink module whose omission fails SILENTLY. SystemMemory reads host
// RAM via com.sun.management's OperatingSystemMXBean (the jdk.management module); drop
// it from the runtime image and the read falls back to a wrong 16 GB, mis-sizing the
// Automatic heap with no crash to flag it. A missing jdk.security.auth / jdk.crypto.ec
// throws NoClassDefFound (loud), so those need no guard. This reads the configured list
// only -- no jlink or release build -- and is wired into `check`.
// the<PackagingExtension>() is resolved at Project scope; inside the task lambda `the`
// would resolve against the Task's own extensions. The config-time .get() snapshot keeps
// doLast configuration-cache safe -- it closes over a plain List, not the build script.
val packagingExtension = the<PackagingExtension>()
val verifyRuntimeModules = tasks.register("verifyRuntimeModules") {
    group = "verification"
    description = "Fails if packaging.modules omits a module the runtime read needs (jdk.management)."
    val modules = packagingExtension.modules.get()
    doLast {
        require("jdk.management" in modules) {
            "packaging.modules is missing \"jdk.management\": SystemMemory.totalPhysicalMb() will " +
                "silently fall back to 16 GB on the packaged build, mis-sizing the Automatic heap."
        }
    }
}

tasks.named("check") { dependsOn(verifyRuntimeModules) }

// `check` alone left the guard unreached: no workflow runs it for this module, and
// the release path invokes the packaging tasks directly. Both producers that read
// `packaging.modules` -- the jlink task and the profile the AppImage script sources
// -- now run the guard first, so no path can build a runtime image from a module
// list the guard would reject. customJpackageImage inherits it through customRuntime.
tasks.matching { it.name == "customRuntime" || it.name == "emitAppImageProfile" }
    .configureEach { dependsOn(verifyRuntimeModules) }

// Kotlin compiler options for every JVM compile task in app.
// freeCompilerArgs split into "always on" and "opt-in" groups.
//
// Flags explicitly NOT set (worth recording so they don't creep back in):
//
//   * `-Xinline-classes` -- deprecated since value classes stabilized
//     (Kotlin 1.5+). Today the compiler treats it as no-op-or-warning.
//
//   * `-Xno-param-assertions / -Xno-call-assertions / -Xno-receiver-assertions`
//     -- strip Kotlin's generated nullability runtime checks. Trades
//     a handful of microseconds per call for a deep-stack NPE whenever
//     a non-null contract is violated, instead of an
//     IllegalArgumentException pointing at the boundary. Launcher
//     workloads aren't hot enough for the microseconds to matter and
//     contract-violation triage suffers a lot from the masked failure
//     mode; throw-on-boundary wins.
//
// Compose-compiler metrics + reports are opt-in via
// `-PnexiraComposeMetrics=true`. They write per-compile files into
// `build/compose_metrics` and `build/compose_reports`, useful for
// recomposition audits but wasted IO on every regular compile.
tasks.withType<KotlinJvmCompile>().matching { !it.name.contains("Android") }.configureEach {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_25)

        val composeMetricsEnabled = providers.gradleProperty("nexiraComposeMetrics")
            .map { it == "true" }.orElse(false).get()
        val buildDirAbsolute = layout.buildDirectory.get().asFile.absolutePath

        freeCompilerArgs.addAll(
            // Bytecode: emit default methods directly (legal on jvmTarget=27).
            // Smaller class files, removes the DefaultImpls indirection.
            "-jvm-default=no-compatibility",

            // Bytecode: invokedynamic-based lambdas instead of synthetic
            // anonymous classes. Smaller jar, slightly slower first invoke
            // per lambda site.
            "-Xlambdas=indy",

            // Compose compiler: disable live literals (hot-reload-style swap
            // of constant values at runtime). Production never observes a
            // live-literal swap; flag pays only at recompose cost.
            "-P", "plugin:androidx.compose.compiler.plugins.kotlin:liveLiterals=false",
        )

        if (composeMetricsEnabled) {
            freeCompilerArgs.addAll(
                "-P", "plugin:androidx.compose.compiler.plugins.kotlin:metricsDestination=$buildDirAbsolute/compose_metrics",
                "-P", "plugin:androidx.compose.compiler.plugins.kotlin:reportsDestination=$buildDirAbsolute/compose_reports",
            )
        }
    }
}

// Jar packaging.
//
// We do NOT exclude `**/*.kotlin_metadata` / `**/*.kotlin_builtins` --
// stripping those breaks reflection on our own classes: kotlin-reflect
// (3 MB on the runtime classpath), sealed-class enumeration,
// `KClass.members`, and kotlinx.serialization runtime fallback paths
// all read `.kotlin_metadata` for type information. Saves kilobytes
// per jar at the cost of silent runtime reflection breakage in
// production -- not a trade worth making.
tasks.withType<Jar>().configureEach {
    // Signed-JAR manifest metadata: not relevant; we ship unsigned and
    // jpackage / Inno Setup handle authenticode on their own envelope.
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA")
    // kotlinx.coroutines debug-mode instrumentation. Only consulted when
    // launched with -Dkotlinx.coroutines.debug=on; production never does.
    exclude("DebugProbesKt.bin")
    // ProGuard config shipped inside third-party jars (so consumers who shrink
    // can apply recommended keep rules). We do not shrink; never loaded at runtime.
    exclude("META-INF/proguard/**")
    // Android tooling artifacts (lint baselines, mocked-resources hints).
    // JVM-only desktop; never loaded.
    exclude("META-INF/com.android.tools/**")

    // Reproducibility / deterministic packaging
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true

    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

// Post-process the release uber jar (fed to the Linux AppImage). Two passes in one
// rewrite:
//
//   1. Drop stale JAR signatures. bcprov-jdk18on (transitive via dev.hivens:libvault)
//      ships signed by BouncyCastle. Merged into the uber jar under a different
//      manifest, its META-INF/*.SF/*.RSA no longer verify and the JVM aborts at load
//      with "Invalid signature file digest", before main. (Windows / macOS ship the
//      distribution's separate jars, where bcprov stays its own valid signed jar, so
//      only the merged uber jar needs this.) The `tasks.withType<Jar>` exclude above
//      does not reach the Compose uber-jar task's own output.
//
//   2. Store every entry uncompressed. A DEFLATE'd jar is opaque to the outer AppImage
//      squashfs pass -- it cannot re-compress already-compressed bytes -- so the ~100 MB
//      of class data rides at DEFLATE ratio. Stored, the single squashfs-zstd pass
//      compresses the classes and dedups thousands of near-identical Compose classes:
//      ~22 MB off the AppImage, measured. Same reasoning as the jlink `compress unset`
//      note above, applied to the app jar.
//
// We ship unsigned; jpackage / Inno Setup own the outer envelope.
tasks.matching { it.name == "packageReleaseUberJarForCurrentOS" }.configureEach {
    // Resolve to a plain File at config time so the doLast captures only Files (locals),
    // not the Project or the build script object -- either breaks configuration-cache
    // serialization.
    val jarsDir = layout.buildDirectory.dir("compose/jars").get().asFile
    doLast {
        if (!jarsDir.isDirectory) return@doLast
        val sig = Regex("META-INF/[^/]+\\.(SF|RSA|DSA|EC)", RegexOption.IGNORE_CASE)
        jarsDir.listFiles { f -> f.extension == "jar" }?.forEach { jar ->
            val tmp = File(jar.parentFile, "${jar.name}.stored")
            ZipFile(jar).use { z ->
                ZipOutputStream(tmp.outputStream().buffered()).use { out ->
                    out.setMethod(ZipOutputStream.STORED)
                    val en = z.entries()
                    while (en.hasMoreElements()) {
                        val e = en.nextElement()
                        if (sig.matches(e.name)) continue
                        val data = if (e.isDirectory) ByteArray(0) else z.getInputStream(e).use { it.readBytes() }
                        val checksum = CRC32().apply { update(data) }.value
                        out.putNextEntry(ZipEntry(e.name).apply {
                            method = ZipEntry.STORED
                            size = data.size.toLong()
                            compressedSize = data.size.toLong()
                            crc = checksum
                        })
                        out.write(data)
                        out.closeEntry()
                    }
                }
            }
            jar.delete()
            tmp.renameTo(jar)
            println("uber-jar post-process: stored + unsigned ${jar.name}")
        }
    }
}

// ========================================================================
// BUILD PERFORMANCE
// ========================================================================
tasks.configureEach {
    if (name.contains("checkRuntime")) {
        dependsOn(
            ":engine:client-core:processResources",
            ":engine:client-launcher:processResources"
        )
    }
}

// Stage the :profiler-agent jar (renamed to a stable name) into the generated
// resources dir registered above, so it ships inside the uber jar as
// /runtime/profiler-agent.jar. `from(task)` wires the dependency on
// :profiler-agent:jar; the explicit *ProcessResources dependency guarantees the
// file exists before resources are processed (the srcDir is a plain dir, so
// Gradle does not infer the task edge on its own).
val bundleProfilerAgent = tasks.register<Copy>("bundleProfilerAgent") {
    from(project(":apps:profiler-agent").tasks.named("jar")) { rename { "profiler-agent.jar" } }
    into(layout.buildDirectory.dir("generated/profilerAgent/runtime"))
}

// Same staging for the authlib-redirect agent (separate generated dir / stable
// name so AgentExtractor.AUTHLIB_RESOURCE resolves it).
val bundleAuthlibAgent = tasks.register<Copy>("bundleAuthlibAgent") {
    from(project(":apps:authlib-agent").tasks.named("jar")) { rename { "authlib-agent.jar" } }
    into(layout.buildDirectory.dir("generated/authlibAgent/runtime"))
}
tasks.matching { it.name.endsWith("ProcessResources") }.configureEach {
    dependsOn(bundleProfilerAgent, bundleAuthlibAgent)
}
// The Android library collects its Java resources in tasks of its own (mergeAndroidMainJavaResource,
// compressAndroidMainJavaRes), which the name match above does not reach.
tasks.matching { it.name.contains("AndroidMainJavaRes") }.configureEach {
    dependsOn(bundleAuthlibAgent)
}

// Portable ZIP packaging lives in the build_release workflow's
// PowerShell step, not in a Gradle task. The previous local-dev task
// here still pointed at the pre-B-3 Compose Desktop output path
// (compose/binaries/main-release/app) which is no longer produced
// since the customJpackageImage migration, so the task produced an
// empty / broken zip. Having two sources of truth for the same
// artifact (Gradle task + CI step) is the worst-of-both: divergence
// goes unnoticed locally until CI's version reaches a user. CI is
// the single source of truth; reproduce the steps from
// build_release.yml directly if you need a local portable.

// Cap glibc's per-thread malloc arenas (Linux/glibc only). The native video
// pipeline -- FFmpeg via Panama plus Skia across many allocating threads --
// otherwise lets glibc grow an arena per thread and holds ~2.6 GB RSS at
// steady state; capping to 2 arenas brings it to ~1.5 GB with no measured cost.
// It is read by glibc at process start, so it cannot ride jvmArgs (a -D/-XX
// flag) -- it goes on the run task's environment here, and the AppImage AppRun
// in CI for the shipped Linux build. A no-op on Windows/macOS allocators.
tasks.withType<JavaExec>().configureEach {
    environment("MALLOC_ARENA_MAX", "2")

    // `-PnexiraDataDir=...` puts the run on a data directory of its own
    // (dev.hivens.launcher.platform.PlatformPaths reads NEXIRA_DATA_DIR first).
    // Set here rather than exported by the caller: a JavaExec inherits the
    // Gradle daemon's environment, and the daemon outlives -- and predates --
    // the shell that exports the variable.
    providers.gradleProperty("nexiraDataDir").orNull?.let { environment("NEXIRA_DATA_DIR", it) }
}

// The widget module tests load a real module jar, built by :widget-loader the way a
// third party would build one, and kept off this test classpath for the reason it
// is kept off that module's: a fixture the tests could already see would resolve
// through the parent loader and prove nothing about loading.
tasks.named<Test>("desktopTest") {
    // FilePickerCallSitesTest reads the Android sources as text. Nothing else makes
    // them an input of this task, so without this a change there was restored from the
    // build cache as a pass the test never gave.
    inputs.dir("src/androidMain/kotlin").withPropertyName("androidMainSources").withPathSensitivity(PathSensitivity.RELATIVE)
    // HostBoundaryTest reads every main source as text, and an import the compiler drops
    // changes nothing it builds, so the sources are inputs of their own as well.
    listOf("commonMain", "jvmSharedMain", "desktopMain").forEach { set ->
        inputs.files(fileTree("src/$set/kotlin")).withPropertyName("${set}Sources").withPathSensitivity(PathSensitivity.RELATIVE)
    }
    dependsOn(":kernel:widget-loader:fixtureModuleJar")
    systemProperty(
        "nexira.test.fixtureModuleJar",
        rootProject.layout.projectDirectory.file("kernel/widget-loader/build/fixtures/fixture-module.jar").asFile.absolutePath,
    )
    // A module built on the packs API, for the tests that switch a jar on and see its
    // keys come in. Off the test classpath for the same reason as the fixture.
    dependsOn(":examples:packs-consumer:jar")
    systemProperty(
        "nexira.test.packsConsumerJar",
        rootProject.layout.projectDirectory.file("examples/packs-consumer/build/libs/packs-consumer.jar").asFile.absolutePath,
    )
    // The other example modules, for the tests that open each the way the launcher does
    // and check that every class it names is there for it. Off the test classpath too.
    mapOf(
        "accountsConsumer" to "accounts-consumer",
        "catalogueConsumer" to "catalogue-consumer",
        "pixelPlayer" to "widget-pixelplayer",
        "screenFx" to "widget-screenfx",
        "looks" to "widget-looks",
    ).forEach { (property, module) ->
        dependsOn(":examples:$module:jar")
        systemProperty(
            "nexira.test.${property}Jar",
            rootProject.layout.projectDirectory.file("examples/$module/build/libs/$module.jar").asFile.absolutePath,
        )
    }
}
