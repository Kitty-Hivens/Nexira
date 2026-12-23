plugins {
    id("nexira.look")
}

// The rounded shape provider: it answers the shape axis of :look:shape-api with the soft corners the
// launcher had before nx became nearly square (roundedShapeAnswers). It has no settings and no keys, so
// it answers the same before the host is up and after. Compiled into the application, and brought in by
// the look manager when the person's choice names rounded for shape.
kotlin.sourceSets.named("jvmSharedMain") {
    dependencies {
        api(project(":kernel:module-api"))
        api(project(":kernel:module-model"))
        implementation(project(":look:shape-api"))
        implementation(libs.compose.runtime)
    }
}

kotlin.sourceSets.named("jvmTest") {
    dependencies {
        implementation(libs.kotlinx.coroutines.test)
    }
}
