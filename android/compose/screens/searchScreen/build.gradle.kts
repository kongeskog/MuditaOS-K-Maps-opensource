plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("com.google.dagger.hilt.android")
    id("kotlin-parcelize")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

apply(from = rootProject.file("test-common.gradle"))

android {
    namespace = "com.mudita.search"
    compileSdk = libs.versions.androidCompileSdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.androidMinSdk.get().toInt()

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
        debug {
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
    buildFeatures {
        compose = true
    }
    repositories {
        flatDir {
            dirs("libs")
        }
    }
}

dependencies {
    implementation(project(":searchHistoryScreen"))
    implementation(project(":pagination"))
    implementation(project(":data"))
    implementation(project(":common"))
    implementation(project(":MapApi"))
    implementation(libs.hiltAndroid)
    ksp(libs.hiltCompiler)

    testImplementation(libs.mockitoInline)
    testImplementation(libs.mockitoKotlin)
}
