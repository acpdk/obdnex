import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "com.acpdk.obdnex"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.acpdk.obdnex"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField("String", "CONTACT", "\"${providers.gradleProperty("obdnex.contact").getOrElse("")}\"")
        buildConfigField("String", "SPONSORS", "\"${providers.gradleProperty("obdnex.sponsors").getOrElse("")}\"")
        buildConfigField("String", "PRIVACY", "\"${providers.gradleProperty("obdnex.privacy").getOrElse("")}\"")
        check(providers.gradleProperty("obdnex.server").getOrElse("").isBlank() || providers.gradleProperty("obdnex.contact").getOrElse("").isNotBlank()) {
            "Set obdnex.contact, who answers for the shared data, when obdnex.server is set"
        }
    }

    val keys = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { file -> Properties().apply { file.inputStream().use(::load) } }

    signingConfigs {
        keys?.let { props ->
            create("release") {
                storeFile = rootProject.file(props.getProperty("storeFile"))
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            buildConfigField("String", "SERVER", "\"${providers.gradleProperty("obdnex.server").getOrElse("http://10.0.2.2:8080")}\"")
        }
        release {
            buildConfigField("String", "SERVER", "\"${providers.gradleProperty("obdnex.server").getOrElse("")}\"")
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
        generateLocaleConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { it.systemProperty("roborazzi.test.record", "true") }
        }
    }

    lint {
        error += "HardcodedText"
        disable += "ObsoleteLintCustomCheck"
        warningsAsErrors = true
        abortOnError = true
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":transport"))
    implementation(project(":data"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.icons)
    implementation(libs.core)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.navigation3)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation(libs.coroutines.core)
    implementation(libs.serialization.json)
    implementation(libs.work)
    // Compose brings it too; named here so sideloaded APKs install the Baseline Profile whatever Compose pulls in.
    implementation(libs.profileinstaller)
    baselineProfile(project(":baselineprofile"))
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.rule)
    testImplementation(libs.junit)
}
