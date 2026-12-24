plugins {
    alias(libs.plugins.kotlin.jvm)
}

// A skinema player as a playback of the playback API. Here and not in the engine, so what plays through skinema for reasons
// of its own, a wallpaper, brings no engine with it: a phone has another one.
kotlin {
    jvmToolchain(25)
}

dependencies {
    api(project(":modules:playback-api"))
    api(libs.skinema.core)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
