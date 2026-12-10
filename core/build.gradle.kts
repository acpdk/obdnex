plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kover)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.coroutines.core)
    implementation(libs.serialization.json)
    testImplementation(kotlin("test"))
}

// Line coverage of the core logic. Raise the bound as tests are added; never lower it to get green.
kover {
    reports {
        verify {
            rule {
                minBound(85)
            }
        }
    }
}
