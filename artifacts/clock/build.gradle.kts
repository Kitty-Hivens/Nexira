import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// What time it is, asked through a seam instead of off the wall clock.
//
// Anything that expires reads time: a cache entry goes stale, a folder size is remembered for a while, a
// clan role is good until tomorrow. A test of any of those has to make time pass, and the only way to make
// the system clock pass is to wait. So the reader is handed a clock, and a test hands it one it winds itself.
//
// It owns no subject and is two declarations, which is why it is an artifact rather than anybody's API. It
// came out of `client-core`, where a page that wanted to be testable about expiry had to depend on the
// engine to say what time it is.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips them; set it here so
    // org.gradle.jvm.version matches the JDK 27 modules.
    jvmToolchain(27)
    jvm()
    android {
        namespace = "dev.hivens.clock"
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

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
