plugins {
    id("nexira.look")
}

// The look manager, compiled into the application.
// It knows no axis: the axes, their providers and the packs arrive as contributions, and it
// answers :look:manager-api's keys with the providers the person's choice names.
kotlin.sourceSets.named("jvmSharedMain") {
    dependencies {
        api(project(":look:manager-api"))
        api(project(":kernel:module-api"))
        api(project(":kernel:module-model"))
        api(project(":kernel:scope"))
        api(project(":kernel:services"))
        implementation(libs.compose.runtime)
        // The density everything in a window is measured by, which the size of the interface is.
        implementation(libs.compose.ui)
        implementation(libs.kotlinx.coroutines.core)
        implementation(libs.slf4j.api)
    }
}

kotlin.sourceSets.named("jvmTest") {
    dependencies {
        implementation(libs.kotlinx.coroutines.test)
    }
}
