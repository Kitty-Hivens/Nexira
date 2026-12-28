import dev.hivens.media.skinemaNatives

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
}

// The picture of a skinema player as something Compose draws, for a wallpaper and for a video, on the desktop and on a phone.
kotlin {
    jvmToolchain(25)
}

dependencies {
    implementation(libs.compose.runtime)
    api(libs.compose.ui)
    api(libs.skinema.core)
    api(libs.skinema.compose)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
    testImplementation(compose.desktop.currentOs)
    skinemaNatives(providers, libs.versions.skinemaNatives.get())?.let { testRuntimeOnly(it) }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
