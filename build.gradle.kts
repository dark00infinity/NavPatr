buildscript {
    // AGP 9 ships an older Kotlin. Force the version pinned in the catalog (Build Spec §2.1).
    // AGP sits beside it so that both load in the same class loader.
    dependencies {
        classpath(libs.android.gradle)
        classpath(libs.kotlin.gradle)
    }
}

plugins {
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.licensee) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.spotless)
}

spotless {
    kotlin {
        // Explicit source roots: a "**" scan walks build folders while they change.
        target("app/src/**/*.kt", "core/*/src/**/*.kt", "mesh/*/src/**/*.kt", "build-logic/convention/src/**/*.kt")
        ktlint(libs.versions.ktlint.get())
            .editorConfigOverride(mapOf("ktlint_function_naming_ignore_when_annotated_with" to "Composable"))
    }
    kotlinGradle {
        target(
            "*.gradle.kts",
            "app/*.gradle.kts",
            "core/*/*.gradle.kts",
            "mesh/*/*.gradle.kts",
            "build-logic/*.gradle.kts",
            "build-logic/convention/*.gradle.kts",
        )
        ktlint(libs.versions.ktlint.get())
    }
}

// Locked versions make every build resolve the same dependency graph (Build Spec §0.2.7).
// The licence gate test adds a dependency on purpose, so it runs without the locks.
if (!providers.gradleProperty("licenceGateTest").isPresent) {
    allprojects {
        dependencyLocking { lockAllConfigurations() }
    }
}

// detekt over the shipped sources of every module.
subprojects {
    if (!file("build.gradle.kts").exists()) return@subprojects
    apply(plugin = "dev.detekt")
    extensions.configure<dev.detekt.gradle.extensions.DetektExtension> {
        // Alpha release: reports only until detekt 2.0 is stable (Build Spec §0.2.7).
        ignoreFailures = true
        buildUponDefaultConfig = true
        config.setFrom(rootProject.file("config/detekt.yml"))
        val sourceSets = file("src").listFiles().orEmpty().filterNot { it.name.contains("test", ignoreCase = true) }
        source.setFrom(sourceSets.map { it.resolve("kotlin") } + sourceSets.map { it.resolve("java") })
    }
}
