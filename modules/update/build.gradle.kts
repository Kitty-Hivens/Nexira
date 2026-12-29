import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

// The launcher's own update: finds the newest release for the person's channel, makes its set
// beside the running one from the layers that changed, keeps every state of that as the keys
// :update-api names, and keeps what the person chose about it. Over the sets of :update-sets and
// the downloader every module is offered, and over nothing of the engine or the host.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.update.module"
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
                implementation(project(":artifacts:transfers"))
                implementation(project(":artifacts:files"))
                api(project(":modules:update-api"))
                implementation(project(":modules:update-sets"))
                implementation(project(":modules:app-information-api"))
                implementation(project(":modules:i18n-api"))
                implementation(project(":modules:system-api"))
                implementation(project(":modules:notices-api"))
                api(project(":kernel:module-api"))
                api(project(":kernel:module-model"))
                api(project(":kernel:scope"))
                api(project(":kernel:services"))
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.slf4j.api)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                // The strings of the notice, read in each language.
                implementation(project(":modules:i18n"))
                implementation(libs.kotlinx.coroutines.test)
                implementation(project(":artifacts:http"))
                implementation(libs.ktor.client.mock)
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
