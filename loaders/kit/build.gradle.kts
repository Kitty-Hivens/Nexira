import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// What more than one mod loader needs to read its own upstream, and no loader owns.
//
// Two things so far: the tweak classes a launchwrapper-era profile carries, which Forge up to 1.12.2 and Cleanroom
// both pull out of the same field, and the releases of a GitHub repository as versions to pick from, which the two
// loaders published only on a release page both read. A copy of either in each would be the same parsing drifting
// in silence.
//
// It carries no loader and no subject of its own, so it is no module: it answers no id, and the loaders that need
// it depend on it through the build.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.loader.kit"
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
                // api, not implementation: a release listing is answered in the contract's own version option.
                api(project(":engine:launch-api"))
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
