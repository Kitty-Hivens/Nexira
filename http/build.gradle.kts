import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// Which HTTP client a request goes out on.
//
// The launcher keeps two, one for the SmartyCraft channel that honours the person's SSL-bypass choice and
// one strict for everything else, and the choice is made per request rather than once at construction, so
// turning the bypass on takes effect on the next call instead of at the next start. That is the whole
// subject, and it is sixteen lines.
//
// It is here because everybody who speaks HTTP needs it: the transfers, the sources, the news, the
// sign-in, the wardrobe. It lived in `client-core`, so each of them reached into the engine to get a
// client, and anything taken out of the engine would have had to keep reaching back.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips them.
    jvmToolchain(27)
    jvm()
    android {
        namespace = "dev.hivens.http"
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
                // api (not implementation): the client it hands out is on its one public member.
                api(libs.ktor.client.core)
            }
        }
    }
}
