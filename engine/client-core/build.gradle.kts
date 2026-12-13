import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin
    // skips them; set it here so org.gradle.jvm.version matches the JDK 27 modules.
    jvmToolchain(27)
    jvm()
    android {
        namespace = "dev.hivens.core"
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
                // api, not implementation: a pack record carries the baseline an install laid down, so a caller sees the type.
                api(project(":artifacts:file-manifest"))
                // api, not implementation: what is left of the engine passes the pack record about, and the
                // record is published by the packs API, since a source module's work is written against it.
                api(project(":modules:packs-api"))
                implementation(project(":artifacts:files"))
                implementation(project(":artifacts:clock"))
                implementation(project(":artifacts:redaction"))
                implementation(project(":artifacts:machine"))

                // Logging
                implementation(libs.slf4j.api)

                // Ktor Client & Serialization
                implementation(libs.ktor.client.core)
                implementation(libs.ktor.client.okhttp)
                implementation(libs.ktor.client.content.negotiation)
                implementation(libs.ktor.serialization.json)

                // JSON
                implementation(libs.kotlinx.serialization.json)

                // Coroutines (the Mutex and the StateFlows the engine's own state is published as).
                // Was previously only transitive via ktor; depend on it explicitly.
                implementation(libs.kotlinx.coroutines.core)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.ktor.client.mock)
                implementation(libs.kotlinx.coroutines.test)
                implementation(libs.mockk)
                implementation(libs.slf4j.simple)
                implementation(project(":engine:client-core-testing"))
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // ReleaseSetScriptTest runs the release build's script against the launcher's own reader of what it writes.
    val releaseScript = rootProject.layout.projectDirectory.file("scripts/make-release-set.py")
    inputs.file(releaseScript).withPropertyName("releaseSetScript").withPathSensitivity(PathSensitivity.NONE)
    systemProperty("nexira.test.releaseSetScript", releaseScript.asFile.absolutePath)
}
