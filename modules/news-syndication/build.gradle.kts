plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

// A news channel read from an RSS or Atom address the person names, which it keeps in a settings domain of its own.
kotlin {
    jvmToolchain(25)
}

dependencies {
    api(project(":modules:news-api"))
    api(project(":kernel:module-api"))
    api(project(":kernel:module-model"))
    api(project(":kernel:scope"))
    api(project(":kernel:services"))
    implementation(project(":artifacts:http"))
    // The timeout every read of somebody's metadata has.
    implementation(project(":artifacts:transfers"))
    // jsoup's XML parser resolves no DTD and no external entity, which a document off an address a person typed asks for.
    implementation(libs.jsoup)
    implementation(libs.ktor.client.core)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.ktor.client.mock)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
