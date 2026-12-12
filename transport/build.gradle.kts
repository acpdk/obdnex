plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.acpdk.obdnex.transport"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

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
    testImplementation(libs.kotlin.test)
}
