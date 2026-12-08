plugins {
    id("navpatr.kmp.lib")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(project(":core:common"))
            api(project(":core:model"))
            api(project(":core:codec"))
            api(project(":core:crypto"))
        }
        commonTest.dependencies { implementation(libs.kotlin.test) }
    }
}
