import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

plugins {
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidMultiplatformLibrary) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.kotlinJvm) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
}

val androidCompileSdk = libs.versions.android.compileSdk.get().toInt()
val androidCompileSdkMinor = libs.versions.android.compileSdkMinor.get().toInt()
val androidMinSdk = libs.versions.android.minSdk.get().toInt()

subprojects {
    pluginManager.withPlugin("com.android.kotlin.multiplatform.library") {
        extensions.configure<KotlinMultiplatformExtension> {
            jvm()
            iosArm64()
            iosSimulatorArm64()

            targets.withType<KotlinMultiplatformAndroidLibraryTarget>().configureEach {
                namespace = "com.app.mrds." + project.path.removePrefix(":").replace(':', '.').lowercase()
                compileSdk {
                    version = release(androidCompileSdk) {
                        minorApiLevel = androidCompileSdkMinor
                    }
                }
                minSdk = androidMinSdk
                compilerOptions {
                    jvmTarget = JvmTarget.JVM_11
                }
            }
        }
    }
}
