plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Release signing material is supplied by the build environment (for example
// a local shell or a protected CI secret store). Nothing is committed here and
// credentials are never logged. If none are provided, assembleRelease still
// builds an unsigned APK for verification.
val releaseSigningKeys = listOf(
    "INTENT_LAUNCHER_RELEASE_STORE_FILE",
    "INTENT_LAUNCHER_RELEASE_STORE_PASSWORD",
    "INTENT_LAUNCHER_RELEASE_KEY_ALIAS",
    "INTENT_LAUNCHER_RELEASE_KEY_PASSWORD",
)
val releaseSigningValues: Map<String, String?> = releaseSigningKeys.associateWith { key ->
    providers.environmentVariable(key).orNull?.takeIf { it.isNotBlank() }
}
val suppliedSigningKeys = releaseSigningValues.filterValues { it != null }.keys
val releaseStoreFile: File? = releaseSigningValues["INTENT_LAUNCHER_RELEASE_STORE_FILE"]
    ?.let { file(it) }

if (suppliedSigningKeys.isNotEmpty()) {
    val missing = releaseSigningKeys.filterNot { it in suppliedSigningKeys }
    if (missing.isNotEmpty()) {
        throw GradleException(
            "Incomplete release signing configuration; missing environment variables: " +
                missing.joinToString(", "),
        )
    }
    if (releaseStoreFile == null || !releaseStoreFile.isFile) {
        throw GradleException(
            "INTENT_LAUNCHER_RELEASE_STORE_FILE does not point to a readable keystore file.",
        )
    }
}

android {
    namespace = "com.intentlauncher.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.intentlauncher.app"
        minSdk = 29
        targetSdk = 35
        versionCode = 8
        versionName = "3.3"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (suppliedSigningKeys.isNotEmpty()) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseSigningValues.getValue("INTENT_LAUNCHER_RELEASE_STORE_PASSWORD")
                keyAlias = releaseSigningValues.getValue("INTENT_LAUNCHER_RELEASE_KEY_ALIAS")
                keyPassword = releaseSigningValues.getValue("INTENT_LAUNCHER_RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (suppliedSigningKeys.isNotEmpty()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.19.1")
    implementation("net.java.dev.jna:jna:5.18.1@aar")
    implementation("com.alphacephei:vosk-android:0.3.75@aar")
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.datastore.preferences)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}
