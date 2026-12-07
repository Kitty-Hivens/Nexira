import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// Which of the launcher's stores are open read-only for this session, and why.
//
// A store makes that call on its own: the file it loaded carries a schema this build has no faithful
// reading of, and writing it back would discard whatever it cannot represent. Refusing the write is
// right. Doing it silently is not, so the four stores record here at load and the shell reads it once to
// say so.
//
// It owns no subject: the pack library, the interface document, the accounts and the settings each write
// their own file, and none of them owns the fact that another is read-only. So it is an artifact they
// depend on rather than anybody's API, the shape the rule sanctions for a thing several parts need and
// none owns. It came out of `client-core`, where the accounts store had to depend on the whole engine to
// say it would not write itself back.
//
// Depends on nothing of the launcher.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips them; set it here so
    // org.gradle.jvm.version matches the JDK 27 modules.
    jvmToolchain(27)
    jvm()
    android {
        namespace = "dev.hivens.stores"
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
