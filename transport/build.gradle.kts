plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "app.obdmain.transport"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
    }

    lint {
        warningsAsErrors = true
        disable += "ObsoleteLintCustomCheck"
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    api(project(":core"))
    implementation(libs.core)
    implementation(libs.coroutines.core)
    implementation(libs.usb.serial)
}
