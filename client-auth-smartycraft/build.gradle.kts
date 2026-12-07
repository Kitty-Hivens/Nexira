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
        namespace = "dev.hivens.auth.smartycraft"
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
                // MimicVersion, the one wire value of this protocol that is not kept here. See its own note.
                implementation(project(":client-config"))
                // The dashboard's servers and news, which the dashboard response carries and the packs read.
                implementation(project(":client-core"))
                // AuthProvider SPI, AbstractCachingAuthProvider, SessionData, and the skin upload contract.
                api(project(":client-auth"))
                // The account's file manifest, which a login response carries.
                api(project(":file-manifest"))
                // Where a request goes out on, which follows a certificate the person let through.
                implementation(project(":http"))
                // The launcher-hash cache writes whole or not at all, and the config is read as strict UTF-8.
                implementation(project(":files"))
                // MD5 over the official jar's bytes, with the digests everything else here is checked by.
                implementation(project(":transfers"))

                implementation(libs.slf4j.api)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.ktor.client.core)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
                implementation(libs.mockk)
                implementation(libs.slf4j.simple)
                // The hash cache's own tests answer its downloads without a server.
                implementation(libs.ktor.client.mock)
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
