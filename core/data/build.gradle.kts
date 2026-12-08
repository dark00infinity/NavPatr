plugins {
    id("navpatr.kmp.lib")
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(project(":core:model"))
            api(project(":core:protocol"))
        }
        commonTest.dependencies { implementation(libs.kotlin.test) }
    }
}
