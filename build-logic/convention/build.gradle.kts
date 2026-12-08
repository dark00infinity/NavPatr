plugins {
    `kotlin-dsl`
}

kotlin { jvmToolchain(21) }

dependencies {
    implementation(libs.android.gradle)
    implementation(libs.kotlin.gradle)
    implementation(libs.compose.compiler.gradle)
}

gradlePlugin {
    plugins {
        register("androidApp") {
            id = "navpatr.android.app"
            implementationClass = "AndroidAppPlugin"
        }
        register("androidLib") {
            id = "navpatr.android.lib"
            implementationClass = "AndroidLibPlugin"
        }
        register("kmpLib") {
            id = "navpatr.kmp.lib"
            implementationClass = "KmpLibPlugin"
        }
        register("compose") {
            id = "navpatr.compose"
            implementationClass = "ComposePlugin"
        }
    }
}
