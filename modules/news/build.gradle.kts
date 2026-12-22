plugins {
    alias(libs.plugins.kotlin.jvm)
}

// The news channels every module brings, with what is loaded of each. It answers the news API and knows no channel itself,
// nor how one is drawn.
kotlin {
    jvmToolchain(25)
}

dependencies {
    api(project(":modules:news-api"))
    api(project(":kernel:module-api"))
    api(project(":kernel:module-model"))
    api(project(":kernel:scope"))
    api(project(":kernel:services"))
    api(project(":artifacts:clock"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(project(":engine:client-core-testing"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
