import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

// The export of a CurseForge pack as a format a pack is imported from. It brings a PackFormatContribution and nothing
// compiles against it, so it has no API artifact of its own.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.format.curseforge"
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
                implementation(project(":artifacts:files"))
                implementation(project(":modules:packs-api"))
                implementation(project(":kernel:module-api"))
                implementation(project(":kernel:module-model"))
                implementation(project(":kernel:services"))
                implementation(project(":engine:launch"))
                implementation(project(":modules:app-files-api"))
                implementation(project(":engine:client-launcher"))
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.slf4j.api)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(project(":artifacts:machine"))
                implementation(project(":artifacts:http"))
                implementation(libs.kotlinx.coroutines.test)
                implementation(libs.ktor.client.core)
                implementation(libs.ktor.client.mock)
                implementation(libs.mockk)
                implementation(project(":engine:client-core-testing"))
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
