import groovy.json.JsonSlurper
import java.util.Properties
import java.util.zip.GZIPOutputStream

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.monmmdic.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.monmmdic.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        // The app's labels are English only, so the libraries' translations are never needed
        resourceConfigurations += "en"

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    val keystorePropertiesFile = rootProject.file("keystore.properties")
    val keystoreProperties = Properties().apply {
        if (keystorePropertiesFile.isFile) {
            keystorePropertiesFile.inputStream().use(::load)
        }
    }
    val hasReleaseKeystore = keystorePropertiesFile.isFile &&
        keystoreProperties.getProperty("storeFile")?.let { file(it).isFile } == true

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // Uses private keystore.properties when present; falls back to debug for CI/contributors
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    androidResources {
        noCompress += "tsvz" // Already compressed
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            // Only for Kotlin reflection and the coroutine debugger
            excludes += "/kotlin/**"
            excludes += "/DebugProbesKt.bin"
        }
    }
}

/**
 * Packs the dictionary JSON into the compact asset the app reads: gzipped lines, one per entry, of
 * tab-separated fields (see `DictionaryRepository.parsePackedLine`). Nothing is lost: the left
 * out `normalizedKey` is computed again when reading, and a unit test compares every entry.
 */
abstract class PackDictionaryTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val json: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun pack() {
        val entries = JsonSlurper().parse(json.get().asFile, "UTF-8") as List<*>
        val lines = entries.joinToString("\n") { entry ->
            val fields = entry as Map<*, *>
            fun text(name: String): String {
                val value = (fields[name] as String?).orEmpty().trim()
                require('\t' !in value && '\r' !in value && LINE_BREAK !in value) { "Control character in $fields" }
                return value.replace('\n', LINE_BREAK)
            }
            listOf(
                text("id"),
                text("monWord"),
                text("burmeseMeaning"),
                text("partOfSpeech"),
                text("exampleMon"),
                text("exampleBurmese"),
                text("category"),
                text("letter"),
                text("notes"),
                if (fields["verified"] == true) "1" else ""
            ).joinToString("\t")
        }
        val output = outputDir.get().file(ASSET_NAME).asFile
        object : GZIPOutputStream(output.outputStream()) {
            init {
                def.setLevel(9)
            }
        }.use { it.write(lines.toByteArray(Charsets.UTF_8)) }
    }

    companion object {
        const val ASSET_NAME = "mon_burmese_dictionary.tsvz"
        private const val LINE_BREAK = '\u001F'
    }
}

androidComponents {
    onVariants { variant ->
        val name = variant.name.replaceFirstChar { it.uppercase() }
        val packDictionary = tasks.register<PackDictionaryTask>("pack${name}Dictionary") {
            json = layout.projectDirectory.file("src/main/dictionary/mon_burmese_dictionary.json")
        }
        variant.sources.assets?.addGeneratedSourceDirectory(packDictionary, PackDictionaryTask::outputDir)

        tasks.withType<Test>().matching { it.name == "test${name}UnitTest" }.configureEach {
            val asset = packDictionary.flatMap { it.outputDir.file(PackDictionaryTask.ASSET_NAME) }
            inputs.file(asset)
            doFirst { systemProperty("packedDictionary", asset.get().asFile.path) }
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-text")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
