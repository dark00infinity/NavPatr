plugins {
    id("navpatr.android.app")
    id("navpatr.compose")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.licensee)
}

android {
    namespace = "com.navpatr.app"
    defaultConfig {
        applicationId = "com.navpatr.app"
        versionCode = 1
        versionName = "0.1.0"
    }
    androidResources { localeFilters += listOf("en", "b+hi+Latn") }

    flavorDimensions += "env"
    productFlavors {
        // Fakes for everything that needs an account or server. Never shipped to the public.
        create("dev") {
            dimension = "env"
            applicationIdSuffix = ".dev"
        }
        // Real phones exchanging real posts over Bluetooth, without accounts. For invited testers only.
        create("peer") {
            dimension = "env"
            applicationIdSuffix = ".peer"
            versionNameSuffix = "-peer"
        }
        create("prod") { dimension = "env" }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }
}

// Fails on any licence not listed here, which excludes GPL, AGPL, LGPL, SSPL, BUSL and FSL.
licensee {
    allow("Apache-2.0")
    allow("MIT")
}

dependencies {
    implementation(project(":core:designsystem"))
    implementation(project(":core:model"))
    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.nav3.runtime)
    implementation(libs.nav3.ui)
    implementation(libs.serialization.core)
    implementation(libs.coroutines.android)
    if (providers.gradleProperty("licenceGateTest").isPresent) {
        implementation("test.fixture:gpl-only:1.0")
    }
    "peerImplementation"(project(":core:data"))
    "peerImplementation"(project(":mesh:ble"))
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
}
