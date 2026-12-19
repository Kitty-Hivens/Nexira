import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// What a log line may not carry out of the machine.
//
// Two layers, because neither alone holds. Patterns catch the shapes a leak is known to take, and they are
// the only layer that works on a file an earlier run wrote, which the console re-reads and a report copies.
// A registered value masks one exact secret wherever it turns up, which is what covers the wording nobody
// predicted: the game's own authlib echoes a token it failed to parse, and no pattern was written for that.
//
// It owns no subject. The logging pipeline, the console, the crash report, the diagnostic bundle and the
// notice bodies all pass text through it, and none of them owns what a secret looks like. It came out of
// `client-core`, where the console had to depend on the engine to keep a token out of a screenshot.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips them; set it here so
    // org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)
    jvm()
    android {
        namespace = "dev.hivens.redaction"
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
        getByName("jvmMain") {
            dependsOn(jvmSharedMain)
            dependencies {
                // The words a logback.xml names. Whoever has such a file has logback, and nobody else is given it.
                compileOnly(libs.logback.classic)
            }
        }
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
