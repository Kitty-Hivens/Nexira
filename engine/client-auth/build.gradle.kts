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
        namespace = "dev.hivens.auth"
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
                // SessionData, AuthStatus, AuthException/TwoFactorRequiredException and
                // IServerProtocol with its protocol models stay in core. This module sits above
                // core and stays SmartyCraft-agnostic: the retry it carries classifies network
                // shapes rather than any one provider's answers, and the keyring contract says
                // what a secret store does rather than whose secret it keeps.
                // Where an upload stands, which is data the accounts API already carries.
                api(project(":modules:account-provider-api"))
                // What a module brings a provider by, and what the provider is opened with.
                api(project(":kernel:module-api"))
                api(project(":kernel:services"))
                implementation(project(":artifacts:files"))
                // The store says once that it will not write itself back, which the shell reads.
                implementation(project(":artifacts:read-only-stores"))

                implementation(libs.slf4j.api)
                implementation(libs.kotlinx.coroutines.core)
                // credentials.json (the non-secret account list) is a @Serializable envelope.
                implementation(libs.kotlinx.serialization.json)
                // api (not implementation): SecretVault sits in CredentialsManager's public
                // constructor, so the assembler constructing it needs the type.
                api(libs.libvault.core)

                // ktor-io's ClosedByteChannelException is one of the transient-network
                // failures the agnostic retry classifier recognises.
                implementation(libs.ktor.client.core)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
                implementation(libs.mockk)
                implementation(libs.slf4j.simple)
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
