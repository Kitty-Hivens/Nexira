import dev.hivens.media.skinemaNatives

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
}

// Answers the video API with skinema, on the desktop and on a phone.
kotlin {
    jvmToolchain(25)
}

dependencies {
    implementation(libs.compose.runtime)
    api(project(":modules:video-api"))
    api(project(":kernel:module-api"))
    implementation(project(":host:audio-api"))
    implementation(project(":host:audio-skinema"))
    implementation(project(":host:skinema-playback"))
    implementation(project(":host:skinema-picture"))
    implementation(libs.compose.foundation)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(compose.desktop.currentOs)
    skinemaNatives(providers, libs.versions.skinemaNatives.get())?.let { testRuntimeOnly(it) }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
