plugins {
    id("com.android.library")
    id("com.google.dagger.hilt.android")
    id("com.google.devtools.ksp")
    kotlin("android")
    alias(libs.plugins.room)
}

android {
    namespace = "com.mudita.maps.data"
    compileSdk = libs.versions.androidCompileSdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.androidMinSdk.get().toInt()
        targetSdk = libs.versions.androidTargetSdk.get().toInt()

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        javaCompileOptions {
            annotationProcessorOptions {
                arguments += mapOf("room.schemaLocation" to "${projectDir.absolutePath}/schemas")
            }
        }
    }

    buildTypes {
        release {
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
    room {
        schemaDirectory("$projectDir/schemas")
    }
}

dependencies {
    implementation(project(":MapJava"))
    api(libs.coreKtx)
    api(libs.hiltAndroid)
    implementation (libs.roomKtx)
    implementation(libs.retrofit)
    implementation(libs.retrofitGsonConverter)
    implementation(libs.okhttp)

    ksp(libs.roomCompiler)
    ksp(libs.hiltCompiler)
}
