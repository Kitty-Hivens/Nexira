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
                // The contract it answers.
                api(project(":modules:account-provider-api"))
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
                // The client a request goes out on.
                implementation(project(":artifacts:http"))
                // The launcher-hash cache writes whole or not at all, and the config is read as strict UTF-8.
                implementation(project(":artifacts:files"))
                // The channel its news are.
                api(project(":modules:news-api"))
                // Where what the person can adjust of it stands among the launcher's settings.
                implementation(project(":pages:settings-page-api"))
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

// What a game joins a server of the service with, carried whole: an agent has a manifest of its own and is loaded into the
// game and never here, so it is a resource and no dependency.
evaluationDependsOn(":modules:accounts-smartycraft-agent")
val bundleAgent = tasks.register<Copy>("bundleAgent") {
    from(project(":modules:accounts-smartycraft-agent").tasks.named("jar")) { rename { "authlib-agent.jar" } }
    into(layout.buildDirectory.dir("generated/agent/dev/hivens/auth/smartycraft"))
}
kotlin.sourceSets.named("jvmSharedMain") { resources.srcDir(files(layout.buildDirectory.dir("generated/agent")).builtBy(bundleAgent)) }

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
