plugins {
    id("navpatr.kmp.lib")
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(libs.coroutines.core)
            api(project(":core:common"))
            api(libs.serialization.cbor)
        }
        commonTest.dependencies { implementation(libs.kotlin.test) }
    }
}
