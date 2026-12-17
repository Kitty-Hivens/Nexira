import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin
    // skips them; set it here so org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)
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
                // The dashboard's servers and news, which the dashboard response carries and the packs read.
                implementation(project(":engine:client-core"))
                // AuthProvider SPI, AbstractCachingAuthProvider and SessionData.
                api(project(":engine:client-auth"))
                // The two things an account service does for a module: an upload and a player's standing.
                api(project(":modules:accounts-api"))
                // What only this provider's accounts have, which it answers as a module of its own.
                api(project(":modules:smartycraft-api"))
                api(project(":kernel:module-api"))
                api(project(":kernel:module-model"))
                api(project(":kernel:scope"))
                api(project(":kernel:services"))
                // The account's file manifest, which a login response carries.
                api(project(":artifacts:file-manifest"))
                // Where a request goes out on, which follows a certificate the person let through.
                implementation(project(":artifacts:http"))
                // The launcher-hash cache writes whole or not at all, and the config is read as strict UTF-8.
                implementation(project(":artifacts:files"))
                // What a page of the news is kept in between reads.
                implementation(project(":artifacts:cache"))
                // What a standing's age is measured against.
                implementation(project(":artifacts:clock"))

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
