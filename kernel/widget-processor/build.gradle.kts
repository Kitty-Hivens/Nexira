plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    implementation(project(":kernel:widget-model"))
    implementation(libs.ksp.api)

    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}
