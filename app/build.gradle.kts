import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// Ogma's own key lives outside of the repository. Without it the release build is simply left unsigned.
val signing = providers.fileContents(layout.projectDirectory.file("${System.getProperty("user.home")}/ogma-signing/signing.properties"))
    .asText.orNull?.let { text -> Properties().apply { load(text.reader()) } }

android {
    namespace = "app.ogma"
    compileSdk { version = release(37) }
    defaultConfig {
        applicationId = "app.ogma"
        minSdk = 33
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
    }
    signingConfigs {
        if (signing != null) create("release") {
            storeFile = file(signing.getProperty("storeFile"))
            keyAlias = signing.getProperty("keyAlias")
            storePassword = signing.getProperty("password")
            keyPassword = signing.getProperty("password")
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    // The speech model travels inside the app when it is there. Uncompressed, so Whisper can read it in place.
    sourceSets["main"].assets.directories += rootProject.file("speech-model").path
    androidResources { noCompress += "bin" }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":core:audio"))
    implementation(project(":core:data"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:transcription"))
    implementation(project(":feature:record"))
    implementation(project(":feature:ideas"))
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.compose)
    implementation(libs.androidx.lifecycle.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.hilt.viewmodel.compose)
    implementation(libs.serialization.core)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
}
