plugins {
    id("navpatr.kmp.lib")
}

kotlin {
    sourceSets {
        commonTest.dependencies { implementation(libs.kotlin.test) }
    }
}
