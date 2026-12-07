import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

val localProperties = Properties().apply {
    val localPropsFile = rootProject.file("local.properties")
    if (localPropsFile.exists()) {
        localPropsFile.inputStream().use { load(it) }
    }
}
val aiApiKey: String = (
    localProperties.getProperty("AI_API_KEY")
        ?: localProperties.getProperty("GEMINI_API_KEY")
        ?: ""
    )
    .trim()
    .removeSurrounding("\"")
    .replace("\\", "\\\\")
    .replace("\"", "\\\"")

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropsFile.exists()) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}
val releaseStorePath: String = keystoreProperties.getProperty("storeFile")?.trim().orEmpty()
val releaseStorePassword: String = keystoreProperties.getProperty("storePassword")?.trim().orEmpty()
val releaseKeyAlias: String = keystoreProperties.getProperty("keyAlias")?.trim().orEmpty()
val releaseKeyPassword: String = keystoreProperties.getProperty("keyPassword")?.trim().orEmpty()
val releaseStoreFile = releaseStorePath.takeIf { it.isNotEmpty() }?.let { rootProject.file(it) }
val hasValidReleaseKeystore = keystorePropsFile.exists() &&
    releaseStoreFile?.exists() == true &&
    releaseStorePassword.isNotEmpty() &&
    releaseKeyAlias.isNotEmpty() &&
    releaseKeyPassword.isNotEmpty()

val releaseSigningErrorMessage =
    "Missing original release signing keystore! Both 'keystore.properties' and the referenced " +
        "'release-keystore.jks' (with storeFile, storePassword, keyAlias, keyPassword) are strictly " +
        "required to build a Release APK so updates install in-place without wiping user data. " +
        "Do NOT fall back to the debug key and do NOT regenerate a new keystore."

val isReleaseBuildRequested = gradle.startParameter.taskNames.any { taskName ->
    val lower = taskName.lowercase()
    lower.contains("release") &&
        (lower.contains("assemble") || lower.contains("bundle") || lower.contains("package") || lower.contains("publish"))
}
if (isReleaseBuildRequested && !hasValidReleaseKeystore) {
    throw GradleException(releaseSigningErrorMessage)
}

gradle.taskGraph.whenReady {
    val executingReleasePackaging = allTasks.any { task ->
        task.project == project && (
            task.name.equals("assembleRelease", ignoreCase = true) ||
                task.name.equals("bundleRelease", ignoreCase = true) ||
                task.name.equals("packageRelease", ignoreCase = true) ||
                task.name.equals("signReleaseBundle", ignoreCase = true)
            )
    }
    if (executingReleasePackaging && !hasValidReleaseKeystore) {
        throw GradleException(releaseSigningErrorMessage)
    }
}

val appVersionName = "1.3.5"

base {
    archivesName.set("ItalianoSRS-v$appVersionName")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

android {
    namespace = "com.example.italianlearningapp"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.italianlearningapp"
        minSdk = 24
        targetSdk = 37
        // IMPORTANT: Increment versionCode by +1 before building EVERY new Release APK
        // so Android installs in-place and invalidates launcher/app caches cleanly.
        versionCode = 14
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "AI_API_KEY", "\"$aiApiKey\"")
    }

    signingConfigs {
        if (hasValidReleaseKeystore) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            buildConfigField("String", "AI_API_KEY", "\"\"")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Strictly require the original release keystore; NEVER fall back to debug signing.
            if (hasValidReleaseKeystore) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
    lint {
        abortOnError = true
        warningsAsErrors = false
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
