plugins {
    id("navpatr.kmp.lib")
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    applyDefaultHierarchyTemplate()
    sourceSets {
        commonMain.dependencies {
            api(project(":core:model"))
            api(project(":core:protocol"))
        }
        commonTest.dependencies { implementation(libs.kotlin.test) }
        val jvmShared = create("jvmShared") { dependsOn(commonMain.get()) }
        androidMain.get().dependsOn(jvmShared)
        jvmMain.get().dependsOn(jvmShared)
    }
}
