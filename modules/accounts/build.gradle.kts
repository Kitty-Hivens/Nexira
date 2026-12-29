import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

// The accounts and sign-in module: keeps the accounts, and answers the keys :accounts-api
// names over them and the providers other modules brought. It brings them through the
// widget kernel's key contribution, the way a module jar does, so a document that does
// not name it has none of them. Compiled into the application and handed to the host as a
// CompiledModule.
//
// It knows the provider contract, the settings (client-core), the state of the launch (launch-api)
// and the kernel, and never an application, client-launcher or a concrete provider: providers are found in the registry
// by key and by what they can do. What failed is said through the notices, and what the
// secrets are kept in is the host's SecretVault.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.accounts"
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
                api(project(":modules:accounts-api"))
                api(project(":kernel:module-api"))
                api(project(":kernel:module-model"))
                api(project(":kernel:scope"))
                api(project(":kernel:services"))
                implementation(project(":artifacts:action-ring"))
                api(project(":engine:client-core"))
                // The two contracts it answers beside its own: what a module brings accounts by, and who a game is played as.
                api(project(":modules:account-provider-api"))
                api(project(":modules:account-sessions-api"))
                // Where what went wrong with the session is said, and the language it is said in.
                implementation(project(":modules:notices-api"))
                implementation(project(":modules:i18n-api"))
                // Whether a game is up, while which nobody is asked about its session.
                api(project(":engine:launch-api"))
                // The list of the accounts is written whole or not at all, for its owner alone, and one a newer build
                // wrote is said once to be left as it is.
                implementation(project(":artifacts:files"))
                implementation(project(":artifacts:read-only-stores"))
                // What the secrets are kept in, which the host opens and the store is made over.
                api(libs.libvault.core)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.slf4j.api)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
                implementation(libs.mockk)
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
