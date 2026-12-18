import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.buildconfig)
}

// The page about the launcher: its frame of two slots, the screen widget screen.about the pages draw it with, and the
// cards that read only public keys, the machine's facts and the links. It answers the about page's API and contributes
// the screen. Over the pages, the system and the update APIs, drawn with the kit.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.about.page"
        compileSdk { launcherApi(providers) }
        minSdk = 31
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_25)
        }
        // Compose resources travel as assets of the Android library, which are only packaged when the
        // library takes part in resource processing.
        androidResources {
            enable = true
        }
    }

    sourceSets {
        val jvmSharedMain = create("jvmSharedMain") {
            dependsOn(getByName("commonMain"))
        }
        getByName("jvmMain").dependsOn(jvmSharedMain)
        getByName("androidMain").dependsOn(jvmSharedMain)

        getByName("commonMain") {
            dependencies {
                implementation(libs.compose.runtime)
                // The feather and the faces the page writes by hand in.
                implementation(libs.compose.components.resources)
            }
        }

        getByName("jvmSharedMain") {
            dependencies {
                api(project(":pages:about-page-api"))
                api(project(":kernel:widget-api"))
                implementation(project(":pages:pages-api"))
                implementation(project(":pages:history-api"))
                implementation(project(":modules:system-api"))
                implementation(project(":modules:update-api"))
                implementation(project(":modules:i18n-api"))
                // What the assembly ships from others, as its build wrote it.
                implementation(libs.kotlinx.serialization.json)
                // The launcher's name and when its build's commit was made.
                implementation(project(":modules:app-information-api"))
                implementation(project(":ui:nx-ui"))
                implementation(libs.compose.foundation)
                // The kit's buttons still name Material's types in their parameters.
                implementation(libs.compose.material3)
                // The pictures of the people the page thanks, drawn by the image loader the host sets up.
                implementation("io.coil-kt.coil3:coil-compose:${libs.versions.coil.get()}") { exclude(group = "org.jetbrains.skiko") }
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                // The feather and the faces drawn off screen, which needs Skia for this machine.
                implementation(compose.desktop.currentOs)
            }
        }
    }
}

compose.resources {
    packageOfResClass = "dev.hivens.about.page.generated.resources"
    generateResClass = always
}

// What the page lists the launcher as built with. Taken from the catalogue and not from KotlinVersion.CURRENT, which
// carries a major, a minor and a patch and nothing else, so a release candidate reported itself as the final release.
buildConfig {
    packageName("dev.hivens.about.page")
    className("BuiltWith")
    buildConfigField("String", "KOTLIN_VERSION",  "\"${libs.versions.kotlin.get()}\"")
    buildConfigField("String", "COMPOSE_VERSION", "\"${libs.versions.compose.get()}\"")
    buildConfigField("String", "KTOR_VERSION",    "\"${libs.versions.ktor.get()}\"")
    buildConfigField("String", "COIL_VERSION",    "\"${libs.versions.coil.get()}\"")
    buildConfigField("String", "SKIKO_VERSION",   "\"${libs.versions.skiko.get()}\"")
}

// The launcher's licence as the repository holds it, so the page of licences shows the one text there is rather than a
// copy kept beside the page that could drift from it.
val copyLicence = tasks.register<Copy>("copyLicence") {
    from(rootProject.file("LICENSE")) { rename { "LICENSE.txt" } }
    into(layout.buildDirectory.dir("generated/licence/dev/hivens/about/page"))
}
val licenceRoot = layout.buildDirectory.dir("generated/licence")
kotlin.sourceSets.named("jvmSharedMain") { resources.srcDir(files(licenceRoot).builtBy(copyLicence)) }

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

// The host's registry, one per target, under a name of this module's own: two modules emitting
// the processor's default object would collide on the classpath and one would lose its widgets.
dependencies {
    add("kspJvm", project(":kernel:widget-processor"))
    add("kspAndroid", project(":kernel:widget-processor"))
}

ksp {
    arg("widgetRegistryPackage", "dev.hivens.about.page.generated")
    arg("widgetRegistryName", "AboutPageWidgetRegistry")
}
