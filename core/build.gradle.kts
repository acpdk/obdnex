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

// The nightly fuzz run widens HostileAdapterTest's seeds with -Pobdnex.fuzz.from and -Pobdnex.fuzz.cases.
tasks.test {
    listOf("obdnex.fuzz.from", "obdnex.fuzz.cases").forEach { name ->
        providers.gradleProperty(name).orNull?.let { systemProperty(name, it) }
    }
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
