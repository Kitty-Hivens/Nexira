plugins {
    id("nexira.look")
}

// The nx motion provider: it answers the motion axis of :look:motion-api with nx's durations and
// curves (nxMotionAnswers). It has no settings and no keys, so it answers the same before the host is
// up and after. Compiled into the application, and brought in by the look manager when the person's
// choice names nx for motion.
kotlin.sourceSets.named("jvmSharedMain") {
    dependencies {
        api(project(":kernel:module-api"))
        api(project(":kernel:module-model"))
        api(project(":kernel:widget-model"))
        implementation(project(":look:motion-api"))
        implementation(libs.compose.runtime)
    }
}

kotlin.sourceSets.named("jvmTest") {
    dependencies {
        implementation(libs.kotlinx.coroutines.test)
    }
}
