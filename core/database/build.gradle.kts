plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

kotlin {
    android {}

    sourceSets.jvmTest.dependencies {
        implementation(libs.kotlin.test)
    }

    sourceSets.commonMain.dependencies {
        // MrdsDatabase and its platform builders expose RoomDatabase types.
        api(libs.room.runtime)
        implementation(libs.sqlite.bundled)
    }
}

room3 {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    add("kspAndroid", libs.room.compiler)
    add("kspJvm", libs.room.compiler)
    add("kspIosArm64", libs.room.compiler)
    add("kspIosSimulatorArm64", libs.room.compiler)
}
