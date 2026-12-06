import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// An answer kept for a while, so the same question does not go out twice.
//
// One read per key however many callers ask at once, an entry served while it is refreshed behind them, and
// a hard age past which the old answer is not served at all. Where the answer survives a restart is the
// caller's: it hands in a store, and the engine debounces the writes to it so a burst of stores costs one.
// What a staleness means differs per namespace, which is why the policy is handed in rather than decided here:
// a download count read once is wrong to serve stale, a watched one is not.
//
// It owns no subject. The news, the mirror, the catalogue and the pack listings all keep answers, and none of
// them owns keeping them, so it is an artifact they depend on rather than anybody's API. It came out of
// `client-core`, where a source that wanted one upstream call instead of five had to depend on the engine.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips them; set it here so
    // org.gradle.jvm.version matches the JDK 27 modules.
    jvmToolchain(27)
    jvm()
    android {
        namespace = "dev.hivens.cache"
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
                // api (not implementation): an entry's age is measured against the clock the caller hands in.
                api(project(":clock"))
                // api as well: the reactive view is a Flow, and the caller sees the type on it.
                api(libs.kotlinx.coroutines.core)
                // A refresh that failed behind a served entry is logged rather than thrown, since the caller
                // already has an answer.
                implementation(libs.slf4j.api)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
                implementation(libs.slf4j.simple)
                // The wound clock the staleness cases are written against.
                implementation(project(":client-core-testing"))
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
