plugins {
    id("navpatr.kmp.lib")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(project(":core:common"))
            api(project(":core:model"))
        }
        commonTest.dependencies { implementation(libs.kotlin.test) }
    }
}
