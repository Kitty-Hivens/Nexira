plugins {
    alias(libs.plugins.kotlin.jvm)
}

// The address of a Minecraft server as the game reads one, and the record a domain may keep of where its server stands.
// It opens no connection to a server and knows no part of the launcher.
kotlin {
    jvmToolchain(25)
}

dependencies {
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
