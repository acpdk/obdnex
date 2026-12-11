plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.acpdk.obdnex.data"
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

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    api(project(":core"))
    api(libs.room.runtime)
    implementation(libs.core)
    implementation(libs.coroutines.core)
    implementation(libs.serialization.json)
    ksp(libs.room.compiler)
}
