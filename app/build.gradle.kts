import groovy.json.JsonOutput
import java.security.MessageDigest
import java.util.UUID

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.circadiano.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.circadiano.app"
        manifestPlaceholders["appLabel"] = "@string/app_name"
        minSdk = 26
        targetSdk = 36
        versionCode = 22
        versionName = "0.2.2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true
        buildConfigField("String", "WEATHER_BASE_URL", "\"https://api.open-meteo.com\"")
        buildConfigField("String", "MARINE_BASE_URL", "\"https://marine-api.open-meteo.com\"")
        buildConfigField("String", "AIR_QUALITY_BASE_URL", "\"https://air-quality-api.open-meteo.com\"")
    }

    flavorDimensions += "audience"
    productFlavors {
        create("public") {
            dimension = "audience"
            versionNameSuffix = "-public"
            buildConfigField("Boolean", "ALLOW_UNREVIEWED_PROTOCOL", "false")
        }
        create("internal") {
            dimension = "audience"
            applicationIdSuffix = ".internal"
            versionNameSuffix = "-internal"
            buildConfigField("Boolean", "ALLOW_UNREVIEWED_PROTOCOL", "true")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            if (providers.gradleProperty("isolatedQa").orNull == "true") {
                applicationIdSuffix = ".public.qa"
                versionNameSuffix = "-qa"
                manifestPlaceholders["appLabel"] = "Circadiano QA"
            }
            isMinifyEnabled = false
        }
        release {
            // Profile R8 output on a separate installation. Never sign production in Gradle.
            if (providers.gradleProperty("optimizedQa").orNull == "true") {
                applicationIdSuffix = ".public.qa"
                versionNameSuffix = "-qa"
                manifestPlaceholders["appLabel"] = "Circadiano QA"
                signingConfig = signingConfigs.getByName("debug")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

tasks.register("generateDependencyInventory") {
    group = "reporting"
    description = "Writes the resolved runtime/test inventory and a CycloneDX runtime SBOM."
    val inventoryFile = rootProject.file("docs/dependencies/resolved-inventory.txt")
    val sbomFile = rootProject.file("docs/dependencies/sbom.cdx.json")
    outputs.files(inventoryFile, sbomFile)
    outputs.upToDateWhen { false }
    doLast {
        val configurationNames = listOf(
            "publicReleaseRuntimeClasspath",
            "publicDebugUnitTestRuntimeClasspath",
            "publicDebugAndroidTestRuntimeClasspath",
        )
        val resolved = configurationNames.associateWith { name ->
            configurations.getByName(name).resolvedConfiguration.resolvedArtifacts
                .map { artifact ->
                    val id = artifact.moduleVersion.id
                    Triple(id.group, id.name, id.version) to artifact.file
                }
                .distinctBy { it.first }
                .sortedWith(compareBy({ it.first.first }, { it.first.second }, { it.first.third }))
        }
        inventoryFile.parentFile.mkdirs()
        inventoryFile.writeText(
            buildString {
                appendLine("Generated from resolved Gradle configurations. Regenerate with ./gradlew :app:generateDependencyInventory")
                resolved.forEach { (name, artifacts) ->
                    appendLine()
                    appendLine("[$name]")
                    artifacts.forEach { (coordinate) -> appendLine("${coordinate.first}:${coordinate.second}:${coordinate.third}") }
                }
            },
        )
        fun sha256(file: java.io.File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
        }
        val runtime = resolved.getValue("publicReleaseRuntimeClasspath")
        val components = runtime.filterNot { (coordinate) -> coordinate.third == "unspecified" }.map { (coordinate, file) ->
            linkedMapOf<String, Any>(
                "type" to "library",
                "group" to coordinate.first,
                "name" to coordinate.second,
                "version" to coordinate.third,
                "purl" to "pkg:maven/${coordinate.first}/${coordinate.second}@${coordinate.third}",
                "hashes" to listOf(mapOf("alg" to "SHA-256", "content" to sha256(file))),
            )
        }
        val runtimeIdentity = runtime.joinToString("\n") { (coordinate, _) ->
            "${coordinate.first}:${coordinate.second}:${coordinate.third}"
        }
        val serial = UUID.nameUUIDFromBytes(runtimeIdentity.toByteArray(Charsets.UTF_8))
        val bom = linkedMapOf<String, Any>(
            "bomFormat" to "CycloneDX",
            "specVersion" to "1.5",
            "serialNumber" to "urn:uuid:$serial",
            "version" to 1,
            "metadata" to mapOf("component" to mapOf("type" to "application", "name" to "Circadiano", "version" to android.defaultConfig.versionName)),
            "components" to components,
        )
        sbomFile.writeText(JsonOutput.prettyPrint(JsonOutput.toJson(bom)) + "\n")
    }
}

dependencies {
    implementation(project(":core"))

    val composeBom = platform("androidx.compose:compose-bom:2026.06.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.datastore:datastore-preferences:1.2.1")
    implementation("androidx.room:room-runtime:2.8.4")
    implementation("androidx.room:room-ktx:2.8.4")
    implementation("androidx.work:work-runtime-ktx:2.11.1")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.glance:glance-material3:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    ksp("androidx.room:room-compiler:2.8.4")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.room:room-testing:2.8.4")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

android {
    sourceSets {
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }
}
