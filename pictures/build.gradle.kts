import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// Where a picture off the network lives between the places that draw it.
//
// It owns the loader every drawn picture goes through: the copies on disk in the launcher's own data, the
// decoded ones in memory, the question a kept picture's server is asked behind the drawing, and what the log
// says when one does not arrive. A picture decoded for a list is handed to the page that opens on the same
// thing, which is the whole reason the decoded ones are kept in one place rather than per surface.
//
// It owns no subject: the packs, the catalogue, the news, the skins and the wallpapers all draw pictures and
// none of them owns drawing one. So it is an artifact the parts that draw depend on rather than anybody's API.
// It came out of the host, which built the loader and therefore owned the question of who keeps a picture.
//
// What it does NOT do is draw. The component is the kit's (`nx-ui`, `Picture`), and the decoders a platform
// adds on top of the common ones are handed in by whoever builds the loader, since an SVG renderer is a
// platform's business and not this part's.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips them; set it here so
    // org.gradle.jvm.version matches the JDK 27 modules.
    jvmToolchain(27)
    jvm()
    android {
        namespace = "dev.hivens.pictures"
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
                val coilCoord = "io.coil-kt.coil3"
                val coilV     = libs.versions.coil.get()
                // api: the loader IS a coil loader, and what it is handed and what it answers are coil's types.
                api("$coilCoord:coil-core:$coilV") { exclude(group = "org.jetbrains.skiko") }
                // api as well: the call factory a picture goes out on is handed in, and this is where
                // the caller's okhttp comes from.
                api("$coilCoord:coil-network-okhttp:$coilV") { exclude(group = "org.jetbrains.skiko") }
                implementation("$coilCoord:coil-network-cache-control:$coilV") { exclude(group = "org.jetbrains.skiko") }
                api(libs.kotlinx.coroutines.core)
                // A picture that did not arrive is logged rather than thrown: whatever asked for it is drawing.
                implementation(libs.slf4j.api)
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
