plugins {
    id("nexira.look")
}

// The timing axis's module: it brings the axis :look:timing-api defines to the look manager, under the API's id, with
// the axis's name in its own words. Compiled into the application, and read by the manager whether a document names
// it or not.
kotlin.sourceSets.named("jvmSharedMain") {
    dependencies {
        api(project(":kernel:module-api"))
        api(project(":kernel:module-model"))
        api(project(":look:timing-api"))
        implementation(project(":look:manager-api"))
    }
}
