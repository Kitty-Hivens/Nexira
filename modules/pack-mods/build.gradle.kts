import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// What stands in a pack beside its build: a project of a source put in with what it cannot run without, and which packs
// one could go into. It answers :modules:pack-mods-api and draws nothing.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.pack.mods"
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
                api(project(":modules:pack-mods-api"))
                implementation(project(":modules:packs-api"))
                implementation(project(":modules:app-files-api"))
                implementation(project(":kernel:module-api"))
                implementation(project(":kernel:scope"))
                implementation(project(":kernel:services"))
                implementation(project(":artifacts:transfers"))
                implementation(project(":artifacts:file-manifest"))
                implementation(project(":artifacts:files"))
                implementation(project(":artifacts:action-ring"))
                implementation(project(":engine:launch"))
                implementation(project(":engine:launch-api"))
                implementation(project(":engine:pack-content"))
                implementation(project(":engine:pack-scan"))
                // The digests of files, and the download beside a folder the updates of a pack's files share.
                implementation(project(":engine:client-launcher"))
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
