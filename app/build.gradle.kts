import groovy.json.JsonSlurper
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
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

val splitFaults = tasks.register<SplitFaults>("splitFaults") {
    catalog = layout.projectDirectory.file("src/data/faults.jsonl")
}

androidComponents {
    onVariants { variant -> variant.sources.assets?.addGeneratedSourceDirectory(splitFaults, SplitFaults::output) }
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

/**
 * Splits the fault catalog so the app never reads all of it: `faults/titles.tsv` holds every code and title for
 * search, and `faults/<first three characters>.jsonl` the full entries. Must match `FaultCatalog` in `core`.
 */
@CacheableTask
abstract class SplitFaults : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val catalog: RegularFileProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun split() {
        val root = output.get().asFile.resolve("faults")
        root.deleteRecursively()
        root.mkdirs()
        val shards = sortedMapOf<String, StringBuilder>()
        val titles = StringBuilder()
        val parser = JsonSlurper()
        catalog.get().asFile.forEachLine { line ->
            if (line.isBlank()) return@forEachLine
            val entry = parser.parseText(line) as Map<*, *>
            val code = entry["code"] as String
            check(CODE.matches(code)) { "Unexpected fault code: $code" }
            val title = (entry["title"] as String).replace(SPACE, " ")
            titles.append(code).append('\t').append(title).append('\n')
            shards.getOrPut(code.take(SHARD)) { StringBuilder() }.append(line).append('\n')
        }
        root.resolve("titles.tsv").writeText(titles.toString())
        shards.forEach { (prefix, lines) -> root.resolve("$prefix.jsonl").writeText(lines.toString()) }
    }

    private companion object {
        const val SHARD = 3
        val CODE = Regex("[A-Z0-9]{5}")
        val SPACE = Regex("\\s")
    }
}
