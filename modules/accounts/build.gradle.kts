import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// The accounts and sign-in module: answers the keys :accounts-api names, over the
// launcher's credential store and its sign-in providers. It brings them through the
// widget kernel's key contribution, the way a module jar does, so a document that does
// not name it has none of them. Compiled into the application for now and handed to
// the host as a CompiledModule.
//
// It knows the engine's credential store and provider contract (client-core,
// client-auth) and the kernel, and never app, client-launcher or a concrete
// provider: providers are found in the registry by key and by what they can do. What
// it needs from the application around it, a place to say what failed and the writer for
// the person's choices, comes in through AccountsHost, which the host implements.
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
                // The session with its tokens is what the host and the modules that use this
                // module's API are handed, so the types it is made of are part of its face.
                implementation(project(":artifacts:action-ring"))
                api(project(":engine:client-core"))
                // The two contracts it answers beside its own: what a module brings accounts by, and who a game is played as.
                api(project(":modules:account-provider-api"))
                api(project(":modules:account-sessions-api"))
                implementation(project(":engine:client-auth"))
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
