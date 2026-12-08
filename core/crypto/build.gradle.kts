import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget

plugins {
    id("navpatr.kmp.lib")
    alias(libs.plugins.licensee)
}

// The app does not use this module yet, so it runs the licence gate itself.
licensee {
    allow("Apache-2.0")
    allow("MIT")
}

kotlin {
    // Tests that need a phone or emulator, for the parts only the Android Keystore can prove.
    (this as ExtensionAware).extensions.configure<KotlinMultiplatformAndroidLibraryTarget> {
        withDeviceTest { instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner" }
    }
    // Declared first so that the extra source set below can be added to it.
    applyDefaultHierarchyTemplate()
    sourceSets {
        getByName("androidDeviceTest").dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.androidx.test.runner)
            // The runner asks for a beta of this; use the stable release.
            implementation(libs.androidx.annotation)
        }
        commonMain.dependencies {
            api(project(":core:common"))
            api(project(":core:codec"))
        }
        commonTest.dependencies { implementation(libs.kotlin.test) }
        // Android and JVM share the Tink and JCA code; only key storage differs.
        val jvmShared = create("jvmShared") { dependsOn(commonMain.get()) }
        jvmShared.dependencies { implementation(libs.tink.android) }
        androidMain.get().dependsOn(jvmShared)
        jvmMain.get().dependsOn(jvmShared)
    }
}
