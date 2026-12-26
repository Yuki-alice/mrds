import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

// Local integration checks need FFmpeg and FFplay. Keep the regular JVM suite portable.
val verifyMedia = providers.gradleProperty("verifyMedia").isPresent
val verifyWebsite = providers.gradleProperty("verifyWebsite").isPresent
val verifyArticle = providers.gradleProperty("verifyArticle").isPresent
val verifyAndroidPlayback = providers.gradleProperty("verifyAndroidPlayback").isPresent
val verifyAndroidDownload = providers.gradleProperty("verifyAndroidDownload").isPresent
val verifyAndroidStageA = providers.gradleProperty("verifyAndroidStageA").isPresent
val verifyAndroidP0 = providers.gradleProperty("verifyAndroidP0").isPresent
val verifyIosP0 = providers.gradleProperty("verifyIosP0").isPresent ||
    providers.environmentVariable("MRDS_VERIFY_IOS_P0").isPresent
val verifyPlayback = providers.gradleProperty("verifyPlayback").isPresent
require(listOf(verifyAndroidPlayback, verifyAndroidDownload, verifyAndroidStageA, verifyAndroidP0).count { it } <= 1) {
    "Enable only one Android verification mode at a time"
}
tasks.withType<Test>().configureEach {
    if (name == "jvmTest") {
        if (verifyAndroidPlayback) {
            systemProperty("mrds.androidFixture", layout.buildDirectory.dir("android-playback").get().asFile.absolutePath)
            outputs.upToDateWhen { false }
        } else {
            filter.excludeTestsMatching("*AndroidPlaybackFixtureTest*")
        }
        if (verifyAndroidDownload) {
            systemProperty("mrds.androidDownloadFixture", layout.buildDirectory.dir("android-download").get().asFile.absolutePath)
            outputs.upToDateWhen { false }
        } else {
            filter.excludeTestsMatching("*AndroidDownloadFixtureTest*")
        }
        if (verifyPlayback) {
            systemProperty("mrds.playbackDir", layout.buildDirectory.dir("playback-check").get().asFile.absolutePath)
            outputs.upToDateWhen { false }
        } else {
            filter.excludeTestsMatching("*LivePlaybackTest*")
        }
        if (verifyArticle) {
            systemProperty("mrds.articleDir", layout.buildDirectory.dir("article-check").get().asFile.absolutePath)
            outputs.upToDateWhen { false }
        } else {
            filter.excludeTestsMatching("*LiveArticleTest*")
        }
        if (verifyWebsite) {
            outputs.upToDateWhen { false }
        } else {
            filter.excludeTestsMatching("*LiveWebsiteTest*")
        }
        if (verifyMedia) {
            systemProperty("mrds.mediaDir", layout.buildDirectory.dir("media-check").get().asFile.absolutePath)
            outputs.upToDateWhen { false }
        } else {
            filter.excludeTestsMatching("*MediaPipelineTest*")
        }
    }
}

kotlin {
    android {
        // Package Compose resources (including the icon font) in the Android app.
        androidResources.enable = true
        withHostTest {}
    }

    targets.withType<KotlinNativeTarget>().configureEach {
        binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":core:database"))
            implementation(project(":core:parser"))

            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.material.color.utilities)
            implementation(libs.compose.ui)
            implementation(libs.compose.resources)
            implementation(libs.mediamp.all)
            implementation(libs.coil.compose.core)
            implementation(libs.coil.network.ktor3)
            implementation(libs.zoomimage.coil.get().toString()) {
                // Use the single Skiko runtime supplied by CMP 1.13, including for ZoomImage.
                exclude(group = "org.jetbrains.skiko", module = "skiko")
            }
            implementation(libs.cryptography.core)
            implementation(libs.cryptography.provider)
            implementation(libs.ktor.client.core)
            implementation(libs.connectivity.core)
            implementation(libs.filekit.core)
            implementation(libs.kotlinx.serialization.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
            implementation(libs.navigation3.ui)
            implementation(libs.navigationevent.compose)
            implementation(libs.material3.adaptive)
            implementation(libs.lifecycle.runtime.compose)
            implementation(libs.lifecycle.viewmodel.navigation3)
        }
        if (verifyAndroidPlayback) {
            androidMain.get().kotlin.srcDir("src/androidPlaybackCheck/kotlin")
        }
        if (verifyAndroidDownload) {
            androidMain.get().kotlin.srcDir("src/androidDownloadCheck/kotlin")
        }
        if (verifyAndroidStageA) {
            androidMain.get().kotlin.srcDir("src/androidStageACheck/kotlin")
        }
        if (verifyAndroidP0) {
            androidMain.get().kotlin.srcDir("src/androidP0Check/kotlin")
            androidMain.get().kotlin.srcDir("src/p0Scenario/kotlin")
        }
        if (verifyIosP0) {
            iosMain.get().kotlin.srcDir("src/iosP0Check/kotlin")
            iosMain.get().kotlin.srcDir("src/p0Scenario/kotlin")
            iosMain.get().kotlin.exclude("**/MainViewController.kt")
        }
        jvmTest.get().kotlin.srcDir("src/p0Scenario/kotlin")
        androidMain.dependencies {
            if (verifyAndroidPlayback || verifyAndroidDownload || verifyAndroidStageA || verifyAndroidP0) {
                implementation(libs.androidx.activity.compose)
            }
            implementation(libs.ktor.client.okhttp)
            implementation(libs.connectivity.device)
            implementation(libs.media3.hls)
            implementation(libs.media3.okhttp)
            implementation(libs.compose.uiToolingPreview)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
            implementation(libs.connectivity.device)
        }
        jvmMain.dependencies {
            implementation(libs.ktor.client.cio)
            implementation(libs.connectivity.http)
            // mediamp-all constrains the native artifacts but does not bring them in.
            val os = when {
                System.getProperty("os.name").startsWith("Windows") -> "windows"
                System.getProperty("os.name").startsWith("Mac") -> "macos"
                else -> "linux"
            }
            val arch = when (System.getProperty("os.arch")) {
                "amd64", "x86_64" -> "x64"
                "aarch64", "arm64" -> "arm64"
                else -> error("Unsupported desktop architecture for MediaMP")
            }
            runtimeOnly("org.openani.mediamp:mediamp-mpv-runtime-$os-$arch:${libs.versions.mediamp.get()}")
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
        jvmTest.dependencies {
            implementation(libs.koin.test)
        }
    }
}
