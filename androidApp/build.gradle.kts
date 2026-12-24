import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}
dependencies {
    implementation(project(":shared"))

    implementation(libs.androidx.activity.compose)

    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)
}

android {
    namespace = "com.app.mrds"
    compileSdk {
        version = release(libs.versions.android.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "com.app.mrds"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    if (providers.gradleProperty("verifyAndroidPlayback").isPresent) {
        sourceSets.getByName("debug").manifest.srcFile("src/androidPlaybackCheck/AndroidManifest.xml")
        buildTypes.getByName("debug").applicationIdSuffix = ".playbackcheck"
    }
    if (providers.gradleProperty("verifyAndroidDownload").isPresent) {
        sourceSets.getByName("debug").manifest.srcFile("src/androidDownloadCheck/AndroidManifest.xml")
        buildTypes.getByName("debug").applicationIdSuffix = ".downloadcheck"
    }
    if (providers.gradleProperty("verifyAndroidStageA").isPresent) {
        sourceSets.getByName("debug").manifest.srcFile("src/androidStageACheck/AndroidManifest.xml")
        buildTypes.getByName("debug").applicationIdSuffix = ".stageacheck"
    }
    if (providers.gradleProperty("verifyAndroidP0").isPresent) {
        sourceSets.getByName("debug").manifest.srcFile("src/androidP0Check/AndroidManifest.xml")
        buildTypes.getByName("debug").applicationIdSuffix = ".p0check"
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}
