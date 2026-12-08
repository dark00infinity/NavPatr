plugins {
    id("navpatr.android.lib")
}

android { namespace = "com.navpatr.mesh.ble" }

dependencies {
    api(project(":core:codec"))
}
