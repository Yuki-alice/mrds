plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
}

kotlin {
    android {
        withHostTest {}
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.ksoup)
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

val snapshots = rootProject.layout.projectDirectory.dir("未命名文件夹/test/fixtures")
tasks.withType<Test>().configureEach {
    if (name == "jvmTest" && snapshots.asFile.isDirectory) {
        inputs.dir(snapshots)
        systemProperty("mrds.snapshots", snapshots.asFile.absolutePath)
    } else if (name == "jvmTest") {
        filter.excludeTestsMatching("*WebsiteSnapshotTest*")
    }
}
